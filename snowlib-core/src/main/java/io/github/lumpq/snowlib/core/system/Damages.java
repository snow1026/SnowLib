package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/** 바닐라 공격과 효과의 피해를 같은 단계로 계산함. 단계를 정하지 않으면 바닐라 피해를 건드리지 않음 */
final class Damages implements Listener {
    record Type(String name, List<String> tags, Set<String> causes, boolean ignoreArmor, String indicator, String critical) {}

    /** yml 단계 */
    record Stage(int order, Set<String> types, Set<String> tags, String condition, Formula chance, Formula amount, String tag, boolean cancel, boolean vanilla, Effect effects, Effect attacker) {}

    private record Coded(int order, DamageStage stage) {}

    /** 계산을 마친 피해와, 준 뒤에 실행할 단계 */
    private static final class Pending {
        final Damage damage;
        final List<String> after = new ArrayList<>();
        final boolean scripted;

        Pending(Damage damage, boolean scripted) {
            this.damage = damage;
            this.scripted = scripted;
        }
    }

    private final Systems systems;
    final Store<Type> types = new Store<>((name, section) -> type(section));
    final Store<Stage> stages = new Store<>((name, section) -> stage(section));
    final Extensions<Coded> coded = new Extensions<>("피해 단계");
    private final ThreadLocal<Pending> current = new ThreadLocal<>(); // deal()이 주는 중인 피해
    private final Map<EntityDamageEvent, Pending> running = Collections.synchronizedMap(new IdentityHashMap<>());

    Damages(Systems systems) {
        this.systems = systems;
        systems.bind(DamageType.class, "damage_types", types, Handle::new);
    }

    private static Type type(ConfigurationSection s) {
        Set<String> causes = new HashSet<>();
        for (String cause : Yaml.lines(s, "causes")) {
            String name = cause.toUpperCase(Locale.ROOT);
            if (Arrays.stream(EntityDamageEvent.DamageCause.values()).noneMatch(value -> value.name().equals(name))) throw new IllegalArgumentException("알 수 없는 피해 원인: " + cause);
            causes.add(name);
        }
        return new Type(s.getString("name"), List.copyOf(Yaml.lines(s, "tags")), causes, s.getBoolean("ignore-armor"), s.getString("indicator"), s.getString("critical-indicator"));
    }

    private Stage stage(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        return new Stage(s.getInt("order", 100), Set.copyOf(Yaml.lines(s, "types")), Set.copyOf(Yaml.lines(s, "tags")), s.getString("if"), s.contains("chance") ? settings.number("chance", "100") : null,
                s.contains("amount") ? settings.number("amount", "damage") : null, s.getString("tag"), s.getBoolean("cancel"), s.getBoolean("vanilla", true),
                settings.effects("effects"), settings.effects("attacker-effects"));
    }

    void stage(Plugin owner, String name, int order, DamageStage stage) { coded.put(owner, name.contains(":") ? name : owner.getName().toLowerCase(Locale.ROOT) + ":" + name, new Coded(order, stage)); }

    /** 지금 이 스레드에서 효과의 피해를 주는 중인지. 손에 든 무기의 타격으로 세지 않기 위함 */
    boolean busy() { return current.get() != null; }

    // ---- 계산 ----
    /** @param order 작은 순서부터; 같은 이름의 코드 단계는 yml 단계를 대신함 */
    private void calculate(Pending pending) {
        Damage damage = pending.damage;
        record Step(int order, String id, Runnable run) {}
        List<Step> steps = new ArrayList<>();
        stages.forEach((id, stage) -> {
            if (coded.get(id) == null) steps.add(new Step(stage.order(), id, () -> run(id, stage, pending)));
        });
        coded.forEach((id, stage) -> steps.add(new Step(stage.order(), id, () -> stage.stage().apply(damage))));
        steps.sort(Comparator.comparingInt(Step::order).thenComparing(Step::id));
        for (Step step : steps) {
            try {
                step.run().run();
            } catch (RuntimeException e) {
                systems.plugin().getLogger().log(Level.SEVERE, "피해 단계 '" + step.id() + "' 오류", e);
            }
            if (damage.cancelled()) return;
        }
        Systems.call(new SnowDamageEvent(damage));
    }

    private void run(String id, Stage stage, Pending pending) {
        Damage damage = pending.damage;
        if (!stage.vanilla() && !pending.scripted) return;
        if (!stage.types().isEmpty() && stage.types().stream().noneMatch(type -> matches(type, damage))) return;
        if (!stage.tags().stream().allMatch(damage::has)) return;
        LivingEntity base = damage.attacker() != null ? damage.attacker() : damage.victim();
        Map<String, Double> values = values(damage);
        if (stage.chance() != null && ThreadLocalRandom.current().nextDouble(100) >= stage.chance().eval(base, damage.victim(), values)) return;
        Plugin owner = stages.owner(id);
        if (stage.condition() != null && !Conditions.test(stage.condition(), new ActionContext(damage.attacker() instanceof Player player ? player : damage.victim() instanceof Player player ? player : null,
                owner, null, damage.attacker() instanceof Player ? damage.victim() : damage.attacker()))) return;
        if (stage.amount() != null) damage.amount(stage.amount().eval(base, damage.victim(), values));
        if (stage.tag() != null) damage.tag(stage.tag());
        if (stage.cancel()) damage.cancel();
        if (stage.effects() != EffectTypes.NOTHING || stage.attacker() != EffectTypes.NOTHING) pending.after.add(id);
    }

    /** 종류의 ID나 태그. 종류를 정하지 않은 피해는 none */
    private boolean matches(String wanted, Damage damage) {
        if (damage.type() == null) return wanted.equals("none");
        if (damage.type().equals(Systems.id(types, wanted))) return true;
        Type type = types.get(damage.type());
        return type != null && type.tags().contains(wanted);
    }

    private static Map<String, Double> values(Damage damage) {
        Map<String, Double> values = new HashMap<>(damage.values());
        values.put("damage", damage.amount());
        values.put("base", damage.base());
        values.put("has_attacker", damage.attacker() == null ? 0.0 : 1.0);
        values.put("critical", damage.has("critical") ? 1.0 : 0.0);
        return values;
    }

    double deal(Damage damage) {
        LivingEntity victim = Objects.requireNonNull(damage.victim(), "피해를 받을 엔티티가 필요합니다.");
        double amount = damage.amount(); // 단계를 계산하기 전에 Damage의 메서드로 바꾼 값
        if (victim.isDead() || !victim.isValid() || amount <= 0) return 0;
        Pending before = current.get();
        Pending pending = new Pending(damage, true);
        current.set(pending);
        Vector velocity = victim.getVelocity();
        int immune = victim.getNoDamageTicks();
        victim.setNoDamageTicks(0);
        try {
            SnowImpl.get().adapter().strike(victim, amount, damage.attacker());
        } finally {
            if (before == null) current.remove();
            else current.set(before);
        }
        victim.setNoDamageTicks(immune); // 효과의 피해가 일반 공격을 막지 않게 함
        if (!damage.knockback()) victim.setVelocity(velocity);
        return damage.cancelled() ? 0 : damage.amount();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim) || victim instanceof ArmorStand) return;
        Pending pending = current.get();
        if (pending == null || pending.damage.victim() != victim || running.containsValue(pending)) {
            LivingEntity attacker = attacker(event);
            String type = typeOf(event, attacker);
            if (types.isEmpty() && stages.isEmpty() && coded.isEmpty()) {
                pending = new Pending(Damage.of(event.getDamage()).attacker(attacker).victim(victim), false); // 피해는 바꾸지 않고 패시브와 활동만 알림
                running.put(event, pending);
                return;
            }
            pending = new Pending(Damage.of(event.getDamage()).attacker(attacker).victim(victim).type(type), false);
            pending.damage.tag(event.getCause().name().toLowerCase(Locale.ROOT));
        }
        calculate(pending);
        if (pending.damage.cancelled()) {
            event.setCancelled(true);
            return;
        }
        Type type = pending.damage.type() == null ? null : types.get(pending.damage.type());
        event.setDamage(pending.damage.amount());
        if (type != null && type.ignoreArmor()) plain(event); // setDamage가 방어를 다시 계산하므로 그 뒤에
        running.put(event, pending);
    }

    /** 갑옷, 저항, 방패의 계산을 0으로 만듦 */
    @SuppressWarnings("deprecation")
    private static void plain(EntityDamageEvent event) {
        for (DamageModifier modifier : List.of(DamageModifier.ARMOR, DamageModifier.MAGIC, DamageModifier.RESISTANCE, DamageModifier.BLOCKING)) {
            if (event.isApplicable(modifier)) event.setDamage(modifier, 0);
        }
    }

    static LivingEntity attacker(EntityDamageEvent event) {
        if (!(event instanceof EntityDamageByEntityEvent hit)) return null;
        Entity source = hit.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : hit.getDamager();
        return source instanceof LivingEntity living ? living : null;
    }

    /** 손에 든 무기, 몹의 정의, 피해 원인 순서로 정함 */
    private String typeOf(EntityDamageEvent event, LivingEntity attacker) {
        if (attacker instanceof Player player && event.getCause() != EntityDamageEvent.DamageCause.THORNS) {
            String type = systems.traits().damageType(player.getInventory().getItemInMainHand());
            if (type != null) return type;
        }
        if (attacker != null && CustomMob.of(attacker) != null) {
            String type = systems.content().mobDamageType(attacker);
            if (type != null) return type;
        }
        for (String id : types.ids()) if (types.get(id).causes().contains(event.getCause().name())) return id;
        return null;
    }

    /** 실제로 피해를 준 뒤 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDone(EntityDamageEvent event) {
        Pending pending = running.remove(event);
        if (pending == null) return;
        Damage damage = pending.damage;
        if (event.isCancelled()) {
            damage.cancel();
            return;
        }
        damage.amount(event.getFinalDamage());
        LivingEntity victim = damage.victim();
        LivingEntity attacker = damage.attacker();
        Map<String, Double> values = Map.copyOf(values(damage));
        for (String id : pending.after) {
            Stage stage = stages.get(id);
            if (stage == null) continue;
            Plugin owner = stages.owner(id);
            stage.effects().apply(new Cast(attacker, victim, victim.getLocation(), owner, values));
            if (attacker != null) stage.attacker().apply(new Cast(attacker, attacker, attacker.getLocation(), owner, values));
        }
        indicate(damage);
        if (attacker != null && attacker != victim) {
            systems.abilities().trigger(attacker, "hit", victim, values);
            systems.abilities().interrupt(victim, "damage");
        }
        systems.abilities().trigger(victim, "hurt", attacker, values);
        if (attacker instanceof Player player) systems.objectives().report(player, "damage", ids(victim), damage.amount());
        if (victim instanceof Player player) systems.objectives().report(player, "damaged", attacker == null ? List.of(event.getCause().name().toLowerCase(Locale.ROOT)) : ids(attacker), damage.amount());
    }

    /** 바닐라 종류와 커스텀 몹의 ID */
    static List<String> ids(LivingEntity entity) {
        List<String> result = new ArrayList<>();
        CustomMob custom = CustomMob.of(entity);
        if (custom != null) result.add(custom.id());
        result.add(entity.getType().getKey().toString());
        return result;
    }

    // ---- 피해 숫자 ----
    private void indicate(Damage damage) {
        Type type = damage.type() == null ? null : types.get(damage.type());
        String text = type == null ? null : damage.has("critical") && type.critical() != null ? type.critical() : type.indicator();
        if (text == null || damage.amount() < 0.05) return;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location at = damage.victim().getLocation().add(random.nextDouble(-0.4, 0.4), damage.victim().getHeight() * 0.8 + random.nextDouble(0.3), random.nextDouble(-0.4, 0.4));
        String number = Stats.number(damage.amount(), damage.amount() < 10 && damage.amount() != Math.rint(damage.amount()) ? 1 : 0);
        floating(at, text.replace("<damage>", number), null, 18);
    }

    /** 위로 떠올랐다 사라지는 글 */
    void floating(Location at, String text, Player viewer, long life) {
        SnowScheduler.of(systems.plugin()).runOwned(at, () -> {
            TextDisplay display = Objects.requireNonNull(at.getWorld()).spawn(at, TextDisplay.class, entity -> {
                entity.setPersistent(false);
                entity.setBillboard(Display.Billboard.CENTER);
                entity.setBackgroundColor(Color.fromARGB(0));
                entity.setShadowed(true);
                entity.setTeleportDuration((int) Math.min(59, life));
                Systems.snow().textAdapter().display(entity, SnowText.of(text).build(viewer));
            });
            SnowScheduler scheduler = SnowScheduler.of(systems.plugin());
            scheduler.entity(display).runLater(2, () -> scheduler.teleport(display, at.clone().add(0, 0.8, 0)));
            scheduler.entity(display).runLater(Math.max(3, life), display::remove);
        });
    }

    private final class Handle extends BaseEntry implements DamageType {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return types.get(id()) != null; }

        @Override
        String name() { return exists() ? types.get(id()).name() : null; }

        @Override
        public List<String> tags() { return Systems.need(types, id()).tags(); }
    }
}
