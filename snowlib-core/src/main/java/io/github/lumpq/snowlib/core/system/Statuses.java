package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.pack.engine.HudPainter;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.time.Duration;
import java.util.*;

/** 시간이 지나면 사라지는 상태 */
final class Statuses implements Listener {
    enum Stacking { REFRESH, EXTEND, KEEP }

    private static final Set<String> PREVENT = Set.of("move", "attack", "interact", "cast");

    record Definition(String name, String icon, List<String> tags, Formula duration, int maxStacks, Stacking stacking, Grants grants, Set<String> prevent, int every, Effect start, Effect tick,
                      Effect end, Map<PotionEffectType, Integer> potions, boolean save, boolean keepOnDeath) {}

    /** 걸려 있는 상태 하나 */
    static final class Active {
        final String id;
        LivingEntity source;
        int stacks;
        long until; // 밀리초. 계속이면 Long.MAX_VALUE
        long next; // 다음 tick이 실행될 틱

        Active(String id) {
            this.id = id;
        }
    }

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));

    Statuses(Systems systems) {
        this.systems = systems;
        systems.bind(Status.class, "statuses", store, Handle::new);
        systems.giver((body, collector) -> body.statuses.values().forEach(active -> {
            Definition status = store.get(active.id);
            if (status == null) return;
            Map<String, Double> values = Map.of("stacks", (double) active.stacks);
            for (int i = 0; i < active.stacks; i++) collector.grant("status:" + active.id, status.grants(), body.entity, values);
        }));
    }

    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        Set<String> prevent = new HashSet<>();
        for (String name : Yaml.lines(s, "prevent")) {
            if (!PREVENT.contains(name)) throw new IllegalArgumentException("prevent에는 move, attack, interact, cast만 쓸 수 있습니다: " + name);
            prevent.add(name);
        }
        Map<PotionEffectType, Integer> potions = new HashMap<>();
        for (String line : Yaml.lines(s, "potions")) { // slowness 2
            String[] part = line.trim().split("\\s+");
            NamespacedKey key = NamespacedKey.fromString(part[0].toLowerCase(Locale.ROOT));
            PotionEffectType type = key == null ? null : PotionEffectType.getByKey(key);
            if (type == null) throw new IllegalArgumentException("알 수 없는 포션 효과: " + part[0]);
            potions.put(type, part.length > 1 ? Integer.parseInt(part[1]) - 1 : 0);
        }
        String duration = s.getString("duration", "5");
        return new Definition(s.getString("name"), s.getString("icon", ""), List.copyOf(Yaml.lines(s, "tags")), duration.equalsIgnoreCase("forever") ? null : settings.seconds("duration", "5"),
                settings.whole("max-stacks", 1, 1), Yaml.choose(s, "stacking", Stacking.class, Stacking.REFRESH), Grants.of(systems, s), Set.copyOf(prevent), Math.max(2, Yaml.ticks(s, "every", 20)),
                settings.effects("start"), settings.effects("tick"), settings.effects("end"), Map.copyOf(potions), s.getBoolean("save"), s.getBoolean("keep-on-death"));
    }

    // ---- 걸고 풀기 ----
    private boolean apply(String id, LivingEntity target, LivingEntity source, Duration duration, int stacks) {
        Definition status = Systems.need(store, id);
        if (target.isDead() || stacks < 1) return false;
        Map<String, Double> values = Map.of("stacks", (double) stacks);
        long ticks = duration != null ? duration.toMillis() / 50 : status.duration() == null ? Long.MAX_VALUE : (long) (status.duration().eval(source != null ? source : target, target, values) * 20);
        StatusApplyEvent event = Systems.call(new StatusApplyEvent(target, new Handle(id), source, ticks, stacks));
        if (event.isCancelled() || event.getTicks() <= 0 || event.getStacks() < 1) return false;
        Systems.Body body = systems.body(target);
        boolean fresh = !body.statuses.containsKey(id);
        Active active = body.statuses.computeIfAbsent(id, Active::new);
        active.source = source;
        active.stacks = Math.min(status.maxStacks(), active.stacks + event.getStacks());
        long now = SnowTime.now();
        long life = event.getTicks() > Long.MAX_VALUE / 100 ? Long.MAX_VALUE : event.getTicks() * 50;
        if (life == Long.MAX_VALUE) active.until = life;
        else if (fresh || status.stacking() == Stacking.REFRESH) active.until = Math.max(active.until, now + life);
        else if (status.stacking() == Stacking.EXTEND) active.until += life;
        if (fresh) active.next = body.tick + status.every();
        body.collectedAt = 0;
        potions(target, status, active);
        if (fresh) {
            hold(target, status);
            run(status.start(), id, target, active);
        }
        return true;
    }

    private void run(Effect effect, String id, LivingEntity target, Active active) {
        var owner = store.owner(id);
        if (effect == EffectTypes.NOTHING || owner == null) return;
        LivingEntity source = active.source != null && active.source.isValid() ? active.source : null;
        effect.apply(new Cast(source, target, target.getLocation(), owner, Map.of("stacks", (double) active.stacks)));
    }

    private static void potions(LivingEntity target, Definition status, Active active) {
        long left = active.until == Long.MAX_VALUE ? PotionEffect.INFINITE_DURATION : (active.until - SnowTime.now()) / 50 + 1;
        status.potions().forEach((type, level) -> target.addPotionEffect(new PotionEffect(type, (int) left, level, false, false, true)));
    }

    /** 몹은 이동 이벤트가 없어서 생각을 멈춤 */
    private void hold(LivingEntity target, Definition status) {
        if (target instanceof Mob mob && status.prevent().contains("move")) SnowImpl.get().adapter().freeze(mob);
    }

    private boolean remove(LivingEntity target, String id, boolean expired) {
        Systems.Body body = systems.peek(target);
        Active active = body == null ? null : body.statuses.remove(id);
        if (active == null) return false;
        body.collectedAt = 0;
        Definition status = store.get(id);
        if (status == null) return true;
        status.potions().keySet().forEach(target::removePotionEffect);
        if (target instanceof Mob mob && status.prevent().contains("move") && !prevented(target, "move")) mob.setAware(true);
        run(status.end(), id, target, active);
        Systems.call(new StatusEndEvent(target, new Handle(id), expired));
        return true;
    }

    void tick(Systems.Body body) {
        if (body.statuses.isEmpty()) return;
        long now = SnowTime.now();
        for (Active active : List.copyOf(body.statuses.values())) {
            Definition status = store.get(active.id);
            if (status == null || active.until <= now) {
                remove(body.entity, active.id, true);
                continue;
            }
            if (status.tick() == EffectTypes.NOTHING || body.tick < active.next || body.entity.isDead()) continue;
            active.next = body.tick + status.every();
            run(status.tick(), active.id, body.entity, active);
        }
    }

    boolean prevented(LivingEntity entity, String action) { return holds(entity, action) || Systems.snow().combat().prevented(entity, action); }

    /** 정의한 상태가 막는지. Combat으로 건 효과는 보지 않음 */
    boolean holds(LivingEntity entity, String action) {
        Systems.Body body = systems.peek(entity);
        if (body == null) return false;
        for (String id : body.statuses.keySet()) {
            Definition status = store.get(id);
            if (status != null && status.prevent().contains(action)) return true;
        }
        return false;
    }

    /** 치환자용: 걸린 상태의 표시를 이어 붙임 */
    String icons(LivingEntity entity) {
        Systems.Body body = systems.peek(entity);
        if (body == null) return "";
        StringBuilder text = new StringBuilder();
        body.statuses.values().stream().sorted(Comparator.comparing(active -> active.id)).forEach(active -> {
            Definition status = store.get(active.id);
            if (status == null || status.icon().isEmpty()) return;
            if (!text.isEmpty()) text.append(' ');
            text.append(status.icon().replace("<stacks>", String.valueOf(active.stacks))
                    .replace("<time>", active.until == Long.MAX_VALUE ? "∞" : String.valueOf((active.until - SnowTime.now() + 999) / 1000)));
        });
        return text.toString();
    }

    List<HudPainter.Active> shown(LivingEntity entity) {
        Systems.Body body = systems.peek(entity);
        if (body == null || body.statuses.isEmpty()) return List.of();
        List<HudPainter.Active> result = new ArrayList<>();
        for (Active active : body.statuses.values()) {
            Definition status = store.get(active.id);
            if (status == null) continue;
            String path = active.id.substring(active.id.indexOf(':') + 1);
            result.add(new HudPainter.Active(List.of(active.id, path, path.substring(path.lastIndexOf('/') + 1)), status.tags().contains("buff") ? 0 : status.tags().contains("debuff") ? 1 : 2,
                    active.stacks, active.until == Long.MAX_VALUE ? Double.POSITIVE_INFINITY : Math.max(0, active.until - SnowTime.now()) / 1000.0));
        }
        return result;
    }

    // ---- 저장 ----
    /** 나갈 때 남은 시간을 적어 둠 */
    void keep(Systems.Body body) {
        List<EntityState.SavedStatus> saved = new ArrayList<>();
        body.statuses.values().forEach(active -> {
            Definition status = store.get(active.id);
            if (status == null) return;
            if (!status.save()) {
                status.potions().keySet().forEach(body.entity::removePotionEffect);
                return;
            }
            EntityState.SavedStatus entry = new EntityState.SavedStatus();
            entry.id = active.id;
            entry.stacks = active.stacks;
            entry.left = active.until == Long.MAX_VALUE ? Long.MAX_VALUE : active.until - SnowTime.now();
            saved.add(entry);
        });
        body.statuses.clear();
        body.state.statuses = saved;
        body.state.modifiers.values().removeIf(modifier -> modifier.temporary);
    }

    void restore(Systems.Body body) {
        List<EntityState.SavedStatus> saved = body.state.statuses;
        body.state.statuses = new ArrayList<>();
        body.state.modifiers.values().removeIf(modifier -> modifier.temporary); // 서버가 비정상 종료된 경우
        for (EntityState.SavedStatus entry : saved) {
            Definition status = store.get(entry.id);
            if (status == null || entry.left <= 0) continue;
            Active active = new Active(entry.id);
            active.stacks = entry.stacks;
            active.until = entry.left == Long.MAX_VALUE ? Long.MAX_VALUE : SnowTime.now() + entry.left;
            active.next = body.tick + status.every();
            body.statuses.put(entry.id, active);
            potions(body.entity, status, active);
        }
    }

    // ---- 행동 막기 ----
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        Location from = event.getFrom();
        if (to == null || to.getX() == from.getX() && to.getZ() == from.getZ() && to.getY() <= from.getY() || !prevented(event.getPlayer(), "move")) return;
        // 고개는 돌릴 수 있고 떨어지는 것은 막지 않음
        Location stay = from.clone();
        stay.setYaw(to.getYaw());
        stay.setPitch(to.getPitch());
        stay.setY(Math.min(from.getY(), to.getY()));
        event.setTo(stay);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        Entity source = event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : event.getDamager();
        if (source instanceof LivingEntity attacker && !systems.damages().busy() && prevented(attacker, "attack")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (prevented(event.getEntity(), "attack")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) { interact(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteractEntity(PlayerInteractEntityEvent event) { interact(event.getPlayer(), event); }

    private void interact(Player player, Cancellable event) {
        if (prevented(player, "interact")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        Systems.Body body = systems.peek(event.getEntity());
        if (body == null) return;
        for (String id : List.copyOf(body.statuses.keySet())) {
            Definition status = store.get(id);
            if (status == null || !status.keepOnDeath()) {
                body.statuses.remove(id);
                Systems.call(new StatusEndEvent(event.getEntity(), new Handle(id), false));
            }
        }
        body.collectedAt = 0;
    }

    /** 기절한 채 청크와 함께 저장되면 다시 불러왔을 때 풀어 줄 수 없으므로 미리 풀어 둠 */
    @EventHandler
    public void onUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (!(entity instanceof Mob mob) || !prevented(mob, "move")) continue;
            Objects.requireNonNull(systems.peek(mob)).statuses.clear();
            mob.setAware(true);
        }
    }

    // ---- API ----
    private final class Handle extends BaseEntry implements Status {
        Handle(String id) { super(id); }

        private Active active(LivingEntity target) {
            Systems.Body body = systems.peek(target);
            return body == null ? null : body.statuses.get(id());
        }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public List<String> tags() { return Systems.need(store, id()).tags(); }

        @Override
        public boolean apply(LivingEntity target, LivingEntity source, Duration duration, int stacks) { return Statuses.this.apply(id(), target, source, duration, stacks); }

        @Override
        public boolean remove(LivingEntity target) { return Statuses.this.remove(target, id(), false); }

        @Override
        public int stacks(LivingEntity target) {
            Active active = active(target);
            return active == null ? 0 : active.stacks;
        }

        @Override
        public Duration remaining(LivingEntity target) {
            Active active = active(target);
            return active == null ? Duration.ZERO : Duration.ofMillis(Math.max(0, active.until == Long.MAX_VALUE ? Long.MAX_VALUE : active.until - SnowTime.now()));
        }
    }
}
