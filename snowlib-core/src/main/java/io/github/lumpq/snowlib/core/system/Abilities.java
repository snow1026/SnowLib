package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.hook.Protection;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 조건, 대가, 대기시간, 시전을 처리하고 효과를 실행함 */
final class Abilities implements Listener {
    private static final Set<String> TRIGGERS = Set.of("hit", "hurt", "kill", "cast", "sneak", "timer");
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    record Definition(String name, List<String> lore, String icon, int maxLevel, List<String> tags, String condition, Map<String, Formula> cost, Formula cooldown, String group, Formula charges,
                      Formula castTime, Set<String> interrupt, String after, long within, Targeter target, boolean requireTarget, Effect start, Effect run, Effect effects,
                      Set<String> when, int every, Formula chance) {}

    /** 시전 중인 기술 하나 */
    static final class Casting {
        final String id;
        final int level;
        final LivingEntity target;
        final Location from;
        final long begin;
        final long end;

        Casting(String id, int level, LivingEntity target, Location from, long begin, long end) {
            this.id = id;
            this.level = level;
            this.target = target;
            this.from = from;
            this.begin = begin;
            this.end = end;
        }
    }

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));
    final Bar bar = new Bar();
    private final Map<UUID, Integer> active = new ConcurrentHashMap<>(); // 기술 칸을 켠 플레이어가 원래 들고 있던 칸

    Abilities(Systems systems) {
        this.systems = systems;
        systems.bind(Ability.class, "abilities", store, Handle::new);
        systems.giver((body, collector) -> body.state.abilities.forEach(collector::ability));
    }

    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        Map<String, Formula> cost = new LinkedHashMap<>();
        ConfigurationSection costs = s.getConfigurationSection("cost");
        if (costs != null) for (String key : costs.getKeys(false)) cost.put(key, systems.formula(String.valueOf(costs.get(key))));
        Set<String> when = new HashSet<>();
        for (String trigger : Yaml.lines(s, "when")) {
            if (!TRIGGERS.contains(trigger)) throw new IllegalArgumentException("when에는 " + String.join(", ", new TreeSet<>(TRIGGERS)) + "만 쓸 수 있습니다: " + trigger);
            when.add(trigger);
        }
        Set<String> interrupt = new HashSet<>();
        for (String by : Yaml.lines(s, "interrupt")) {
            if (!by.equals("move") && !by.equals("damage")) throw new IllegalArgumentException("interrupt에는 move, damage만 쓸 수 있습니다: " + by);
            interrupt.add(by);
        }
        Targeter self = systems.targeting().compile("self");
        return new Definition(s.getString("name"), Yaml.lines(s, "lore"), s.getString("icon", "blaze_powder"), settings.whole("max-level", 1, 1), Yaml.lines(s, "tags"), s.getString("if"), cost,
                settings.seconds("cooldown", "0"), s.getString("cooldown-group"), settings.number("charges", "1"), settings.seconds("cast-time", "0"), interrupt,
                s.getString("after.ability"), Yaml.ticks(s, "after.within", 40) * 50L, settings.targets("target", when.isEmpty() ? self : systems.targeting().compile("current")),
                s.getBoolean("require-target"), settings.effects("start"), settings.effects("run"), settings.effects("effects"), when, Math.max(2, Yaml.ticks(s, "every", 20)),
                s.contains("chance") ? settings.number("chance", "100") : null);
    }

    // ---- 레벨 ----
    int level(LivingEntity entity, String id) {
        Definition ability = store.get(id);
        return ability == null ? 0 : Math.min(ability.maxLevel(), systems.collect(systems.body(entity)).abilities().getOrDefault(id, 0));
    }

    private static Map<String, Double> values(int level, Map<String, Double> more) {
        Map<String, Double> values = new HashMap<>(more);
        values.put("level", (double) level);
        return Map.copyOf(values);
    }

    // ---- 대기시간 ----
    /** 쓴 횟수마다 다시 찰 때를 적어 둠. 한 번에 하나씩 차례로 참 */
    private long[] waiting(EntityState state, String key) {
        long now = SnowTime.now();
        long[] saved = state.cooldowns.get(key);
        return saved == null ? new long[0] : Arrays.stream(saved).filter(until -> until > now).toArray();
    }

    private String key(String id, Definition ability) { return ability.group() != null ? "group:" + ability.group() : id; }

    private int charges(LivingEntity entity, Definition ability, Map<String, Double> values) { return Math.max(1, (int) ability.charges().eval(entity, values)); }

    Duration remaining(LivingEntity entity, String id) {
        Definition ability = Systems.need(store, id);
        long[] waiting = waiting(systems.state(entity), key(id, ability));
        if (waiting.length < charges(entity, ability, values(Math.max(1, level(entity, id)), Map.of()))) return Duration.ZERO;
        return Duration.ofMillis(Math.max(0, waiting[0] - SnowTime.now()));
    }

    private void spend(LivingEntity entity, String id, Definition ability, Map<String, Double> values) {
        long cooldown = (long) (ability.cooldown().eval(entity, values) * 1000);
        if (cooldown <= 0) return;
        EntityState state = systems.state(entity);
        String key = key(id, ability);
        long[] waiting = waiting(state, key);
        long[] next = Arrays.copyOf(waiting, waiting.length + 1);
        next[waiting.length] = (waiting.length == 0 ? SnowTime.now() : waiting[waiting.length - 1]) + cooldown;
        state.cooldowns.put(key, next);
    }

    // ---- 시전 ----
    private Ability.Result cast(String id, LivingEntity caster, LivingEntity target, int wanted, Map<String, Double> more, boolean passive) {
        Definition ability = Systems.need(store, id);
        Systems.Body body = systems.body(caster);
        Plugin owner = store.owner(id);
        int level = wanted > 0 ? Math.min(wanted, ability.maxLevel()) : Math.max(1, level(caster, id));
        Map<String, Double> values = values(level, more);
        if (systems.statuses().prevented(caster, "cast")) return Ability.Result.PREVENTED;
        if (caster instanceof Player player && !Protection.allows(player, player.getLocation(), Protection.Action.ABILITY)) return Ability.Result.PREVENTED;
        if (body.casting != null && !passive) return Ability.Result.BUSY;
        if (!remaining(caster, id).isZero()) return Ability.Result.COOLDOWN;
        if (ability.after() != null && (body.lastAbility == null || !body.lastAbility.equals(Systems.id(store, ability.after())) || SnowTime.now() - body.lastAbilityAt > ability.within())) {
            return Ability.Result.CONDITION;
        }
        Cast context = new Cast(caster, target, caster.getLocation(), owner, values);
        if (ability.condition() != null && !Conditions.test(ability.condition(), EffectTypes.action(context))) return Ability.Result.CONDITION;
        if (!affordable(caster, ability, context)) return Ability.Result.COST;
        if (ability.requireTarget() && ability.target().find(context).isEmpty()) return Ability.Result.NO_TARGET;
        AbilityCastEvent event = Systems.call(new AbilityCastEvent(caster, new Handle(id), level));
        if (event.isCancelled()) return Ability.Result.CANCELLED;
        int finalLevel = event.getLevel();
        long time = passive ? 0 : (long) (ability.castTime().eval(caster, values) * 20);
        ability.start().apply(new Cast(caster, caster, caster.getLocation(), owner, values));
        if (time > 0) {
            body.casting = new Casting(id, finalLevel, target, caster.getLocation(), body.tick, body.tick + time);
            return Ability.Result.SUCCESS;
        }
        finish(id, ability, caster, target, finalLevel, more);
        return Ability.Result.SUCCESS;
    }

    private boolean affordable(LivingEntity caster, Definition ability, EffectContext context) {
        for (Map.Entry<String, Formula> cost : ability.cost().entrySet()) if (systems.entry(Gauge.class, cost.getKey()).value(caster) < context.number(cost.getValue())) return false;
        return true;
    }

    private void finish(String id, Definition ability, LivingEntity caster, LivingEntity target, int level, Map<String, Double> more) {
        Map<String, Double> values = values(level, more);
        Cast context = new Cast(caster, target, caster.getLocation(), store.owner(id), values);
        for (Map.Entry<String, Formula> cost : ability.cost().entrySet()) systems.entry(Gauge.class, cost.getKey()).take(caster, context.number(cost.getValue()));
        spend(caster, id, ability, values);
        Systems.Body body = systems.body(caster);
        body.lastAbility = id;
        body.lastAbilityAt = SnowTime.now();
        run(id, caster, target, level, more);
        if (caster instanceof Player player) systems.objectives().report(player, "cast", List.of(id), 1);
        trigger(caster, "cast", target, Map.of());
    }

    /** 조건과 대가 없이 효과만 실행함 */
    void run(String name, LivingEntity caster, LivingEntity target, int level) { run(Systems.id(store, name), caster, target, level, Map.of()); }

    private void run(String id, LivingEntity caster, LivingEntity target, int level, Map<String, Double> more) {
        Definition ability = Systems.need(store, id);
        if (DEPTH.get() > 8) return; // 기술이 서로를 부르는 경우
        DEPTH.set(DEPTH.get() + 1);
        try (Perf.Span ignored = PerfImpl.span("ability", id)) {
            Cast context = new Cast(caster, target, caster.getLocation(), store.owner(id), values(level, more));
            ability.run().apply(context.at(caster));
            if (ability.effects() != EffectTypes.NOTHING) for (EffectContext each : ability.target().find(context)) ability.effects().apply(each);
        } finally {
            DEPTH.set(DEPTH.get() - 1);
        }
    }

    void tick(Systems.Body body) {
        Casting casting = body.casting;
        if (casting != null) {
            Definition ability = store.get(casting.id);
            if (ability == null || body.entity.isDead() || systems.statuses().prevented(body.entity, "cast")) {
                stop(body);
            } else if (ability.interrupt().contains("move") && (!casting.from.getWorld().equals(body.entity.getWorld()) || casting.from.distanceSquared(body.entity.getLocation()) > 0.25)) {
                stop(body);
            } else if (body.tick >= casting.end) {
                body.casting = null;
                Cast context = new Cast(body.entity, casting.target, body.entity.getLocation(), store.owner(casting.id), values(casting.level, Map.of()));
                if (affordable(body.entity, ability, context)) finish(casting.id, ability, body.entity, casting.target, casting.level, Map.of());
            } else if (body.entity instanceof Player player && body.tick % 4 == 0) {
                double ratio = (double) (body.tick - casting.begin) / (casting.end - casting.begin);
                SnowText.of("<white>" + Systems.label(casting.id, ability.name()) + " <aqua>" + SnowText.bar(ratio, 20, "|", "") + "<dark_gray>" + SnowText.bar(1 - ratio, 20, "|", "")).actionBar(player);
            }
        }
        if (body.tick % 10 == 0 && !body.entity.isDead()) timers(body);
        if (body.entity instanceof Player player && body.casting == null && body.tick % 10 == 0 && active.containsKey(player.getUniqueId())) bar.show(player);
    }

    private void stop(Systems.Body body) {
        body.casting = null;
        if (body.entity instanceof Player player) SnowText.of("<red>시전이 끊겼습니다").actionBar(player);
    }

    /** @param by damage처럼 yml의 interrupt에 적는 이름 */
    void interrupt(LivingEntity entity, String by) {
        Systems.Body body = systems.peek(entity);
        if (body == null || body.casting == null) return;
        Definition ability = store.get(body.casting.id);
        if (ability != null && ability.interrupt().contains(by)) stop(body);
    }

    /** 행동을 빼앗겨 시전이 끊김 */
    void interrupt(LivingEntity entity) {
        Systems.Body body = systems.peek(entity);
        if (body != null && body.casting != null) stop(body);
    }

    // ---- 패시브 ----
    void trigger(LivingEntity entity, String trigger, LivingEntity other, Map<String, Double> values) {
        if (DEPTH.get() > 3) return; // 반격이 반격을 부르는 경우
        DEPTH.set(DEPTH.get() + 1);
        try {
            if (!trigger.equals("kill")) systems.enchants().trigger(entity, trigger, other, null, values); // 처치는 쓰러진 위치가 필요해 따로 처리함
            if (store.isEmpty() || systems.peek(entity) == null && systems.content().mobGrants(entity) == null) return;
            for (String id : List.copyOf(systems.collect(systems.body(entity)).abilities().keySet())) {
                Definition ability = store.get(id);
                if (ability == null || !ability.when().contains(trigger)) continue;
                int level = level(entity, id);
                if (ability.chance() != null && Math.random() * 100 >= ability.chance().eval(entity, other, values(level, values))) continue;
                cast(id, entity, other, level, values, true);
            }
        } finally {
            DEPTH.set(DEPTH.get() - 1);
        }
    }

    private void timers(Systems.Body body) {
        for (String id : List.copyOf(systems.collect(body).abilities().keySet())) {
            Definition ability = store.get(id);
            if (ability == null || !ability.when().contains("timer") || body.tick < body.timers.getOrDefault(id, 0L)) continue;
            body.timers.put(id, body.tick + ability.every());
            int level = level(body.entity, id);
            if (ability.chance() != null && Math.random() * 100 >= ability.chance().eval(body.entity, values(level, Map.of()))) continue;
            cast(id, body.entity, body.entity, level, Map.of(), true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) trigger(event.getPlayer(), "sneak", null, Map.of());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer != null && killer != event.getEntity()) SnowScheduler.of(systems.plugin()).runOwned(killer, () -> trigger(killer, "kill", null, Map.of()));
    }

    // ---- 기술 칸 ----
    final class Bar implements AbilityBar {
        @Override
        public void bind(Player player, int slot, Ability ability) {
            if (slot < 1 || slot > 9) throw new IllegalArgumentException("기술 칸은 1부터 9까지입니다: " + slot);
            if (ability == null) systems.state(player).bar.remove(String.valueOf(slot));
            else systems.state(player).bar.put(String.valueOf(slot), ability.id());
        }

        @Override
        public Map<Integer, Ability> bound(Player player) {
            Map<Integer, Ability> result = new TreeMap<>();
            systems.state(player).bar.forEach((slot, id) -> {
                if (store.get(id) != null) result.put(Integer.parseInt(slot), new Handle(id));
            });
            return result;
        }

        @Override
        public boolean active(Player player) { return active.containsKey(player.getUniqueId()); }

        @Override
        public void toggle(Player player, boolean on) {
            if (!on) {
                if (active.remove(player.getUniqueId()) != null) SnowText.of("<gray>기술 칸을 껐습니다").actionBar(player);
                return;
            }
            active.put(player.getUniqueId(), player.getInventory().getHeldItemSlot());
            show(player);
        }

        void show(Player player) {
            StringBuilder text = new StringBuilder();
            bound(player).forEach((slot, ability) -> {
                Duration left = ability.cooldown(player);
                text.append(text.isEmpty() ? "" : " <dark_gray>|</dark_gray> ").append(left.isZero() ? "<yellow>" : "<gray>").append(slot).append("</").append(left.isZero() ? "yellow" : "gray").append("> ")
                        .append(ability.displayName()).append("<reset>");
                if (!left.isZero()) text.append(" <red>").append((left.toMillis() + 999) / 1000).append("</red>");
            });
            SnowText.of(text.isEmpty() ? "<gray>기술 칸이 비어 있습니다" : text.toString()).actionBar(player);
        }
    }

    /** 숫자 키를 누르면 손에 든 칸이 바뀌는 대신 기술을 씀 */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Integer held = active.get(event.getPlayer().getUniqueId());
        if (held == null) return;
        event.setCancelled(true);
        Ability ability = bar.bound(event.getPlayer()).get(event.getNewSlot() + 1);
        if (ability != null) notify(event.getPlayer(), ability, ability.cast(event.getPlayer()));
    }

    static void notify(Player player, Ability ability, Ability.Result result) {
        String message = switch (result) {
            case COOLDOWN -> "<red>" + (ability.cooldown(player).toMillis() + 999) / 1000 + "초 뒤에 쓸 수 있습니다";
            case COST -> "<red>자원이 부족합니다";
            case CONDITION -> "<red>지금은 쓸 수 없습니다";
            case NO_TARGET -> "<red>대상이 없습니다";
            case PREVENTED -> "<red>기술을 쓸 수 없는 상태입니다";
            default -> null;
        };
        if (message != null) SnowText.of(message).actionBar(player);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        String key = systems.setting("ability-bar-key", "none");
        if (!key.equals("swap") && !(key.equals("sneak-swap") && event.getPlayer().isSneaking())) return;
        if (bar.bound(event.getPlayer()).isEmpty() && !bar.active(event.getPlayer())) return;
        event.setCancelled(true);
        bar.toggle(event.getPlayer(), !bar.active(event.getPlayer()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { active.remove(event.getPlayer().getUniqueId()); }

    // ---- API ----
    private final class Handle extends BaseEntry implements Ability {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public int maxLevel() { return Systems.need(store, id()).maxLevel(); }

        @Override
        public Result cast(LivingEntity caster, LivingEntity target, int level) { return Abilities.this.cast(id(), caster, target, level, Map.of(), false); }

        @Override
        public int level(LivingEntity entity) { return Abilities.this.level(entity, id()); }

        @Override
        public void learn(Player player, int level) {
            if (level <= 0) systems.state(player).abilities.remove(id());
            else systems.state(player).abilities.put(id(), Math.min(level, maxLevel()));
            systems.refresh(player);
        }

        @Override
        public Duration cooldown(LivingEntity entity) { return remaining(entity, id()); }

        @Override
        public void cooldown(LivingEntity entity, Duration duration) {
            String key = key(id(), Systems.need(store, id()));
            if (duration.isZero() || duration.isNegative()) {
                systems.state(entity).cooldowns.remove(key);
                return;
            }
            // 남은 횟수가 여럿이어도 모두 쓴 것으로 봄
            long[] all = new long[charges(entity, store.get(id()), values(Math.max(1, level(entity)), Map.of()))];
            Arrays.fill(all, SnowTime.now() + duration.toMillis());
            systems.state(entity).cooldowns.put(key, all);
        }
    }
}
