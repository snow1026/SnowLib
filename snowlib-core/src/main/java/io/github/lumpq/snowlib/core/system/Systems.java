package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.ContentImpl;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.data.PlayerData;
import io.github.lumpq.snowlib.data.SnowDatabase;
import io.github.lumpq.snowlib.pack.engine.HudPainter;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.logging.Level;

/** 능력치, 기술, 목표 같은 구성 요소를 연결하고, 엔티티마다 하나의 타이머로 진행함 */
public final class Systems implements SnowSystems, Listener {
    private static final int PERIOD = 2;
    private static final long REFRESH = 500; // 능력치를 다시 모으는 간격(밀리초)
    private static final long IDLE = 10_000; // 아무 일도 없는 몹의 값을 버리는 시간

    /** 살아 있는 엔티티 하나의 진행 상황. 엔티티를 소유한 스레드에서 바꿈 */
    static final class Body {
        final LivingEntity entity;
        final EntityState state;
        final Map<String, Statuses.Active> statuses = new ConcurrentHashMap<>();
        final Map<String, Long> gaugeDelay = new ConcurrentHashMap<>(); // 다시 차기 시작하는 때
        final Map<String, Long> timers = new HashMap<>(); // timer 패시브가 다음에 나갈 틱
        volatile Collected collected = Collected.EMPTY;
        volatile long collectedAt;
        boolean collecting;
        Abilities.Casting casting;
        String lastAbility;
        long lastAbilityAt;
        long tick;
        long touched = SnowTime.now();

        Body(LivingEntity entity, EntityState state) {
            this.entity = entity;
            this.state = state;
        }
    }

    /** 여러 곳에서 받은 능력치와 기술 */
    record Collected(Map<String, List<StatModifier>> stats, Map<String, Integer> abilities) {
        static final Collected EMPTY = new Collected(Map.of(), Map.of());
    }

    /** 받는 동안 출처를 붙임 */
    static final class Collector implements StatProvider.Output {
        final Map<String, List<StatModifier>> stats = new HashMap<>();
        final Map<String, Integer> abilities = new HashMap<>();
        private final Systems systems;
        String source = "";

        Collector(Systems systems) {
            this.systems = systems;
        }

        @Override
        public void stat(String stat, StatModifier.Operation operation, double value) {
            if (Double.isFinite(value)) stats.computeIfAbsent(systems.id(Stat.class, stat), key -> new ArrayList<>()).add(new StatModifier(source, operation, value, null, false));
        }

        @Override
        public void ability(String ability, int level) {
            if (level > 0) abilities.merge(systems.id(Ability.class, ability), level, Math::max);
        }

        void grant(String from, Grants grants, LivingEntity entity, Map<String, Double> values) {
            source = from;
            grants.give(entity, values, this);
        }
    }

    /** 능력치를 주는 구성 요소 */
    @FunctionalInterface
    interface Giver {
        void give(Body body, Collector collector);
    }

    /** @param handle ID로 API 객체를 만듦 */
    private record Binding<T extends SnowEntry>(String kind, Store<?> store, Function<String, T> handle) {}

    private final Plugin plugin;
    private final Map<Class<?>, Binding<?>> bindings = new LinkedHashMap<>();
    private final Map<UUID, Body> bodies = new ConcurrentHashMap<>();
    private final Extensions<Formula.Variable> variables = new Extensions<>("변수");
    private final Extensions<Formula.Function> functions = new Extensions<>("함수");
    private final Extensions<BiPredicate<ActionContext, List<String>>> conditions = new Extensions<>("조건");
    private final Extensions<StatProvider> providers = new Extensions<>("능력치 제공자");
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private final List<Giver> givers = new ArrayList<>();

    private final EffectTypes effects;
    private final Targeting targeting;
    private final Stats stats;
    private final Gauges gauges;
    private final Statuses statuses;
    private final Damages damages;
    private final Abilities abilities;
    private final Tracks tracks;
    private final Unlocks unlocks;
    private final Profiles profiles;
    private final Currencies currencies;
    private final ItemTraits itemTraits;
    private final Equipment equipment;
    private final Enchants enchants;
    private final Pets pets;
    private final Objectives objectives;
    private final Groups groups;
    private final Instances instances;
    private final Leaderboards leaderboards;
    private final Schedules schedules;

    private final Map<ConfigurationSection, Grants> mobGrants = Collections.synchronizedMap(new WeakHashMap<>());

    private SnowConfig config;
    private SnowDatabase database;
    private PlayerData<EntityState> data;
    private boolean enabled;

    public Systems(Plugin plugin) {
        this.plugin = plugin;
        targeting = new Targeting(this);
        effects = new EffectTypes(this);
        stats = new Stats(this);
        gauges = new Gauges(this);
        statuses = new Statuses(this);
        damages = new Damages(this);
        abilities = new Abilities(this);
        currencies = new Currencies(this);
        tracks = new Tracks(this);
        unlocks = new Unlocks(this);
        profiles = new Profiles(this);
        itemTraits = new ItemTraits(this);
        equipment = new Equipment(this);
        enchants = new Enchants(this);
        pets = new Pets(this);
        objectives = new Objectives(this);
        groups = new Groups(this);
        instances = new Instances(this);
        leaderboards = new Leaderboards(this);
        schedules = new Schedules(this);
        SystemFormulas.register(this);
        // 커스텀 몹의 stats와 abilities
        giver((body, collector) -> {
            ConfigurationSection section = content().mobGrants(body.entity);
            if (section != null) collector.grant("mob", mobGrants.computeIfAbsent(section, key -> Grants.of(this, key)), body.entity, Map.of("level", (double) content().mobLevel(body.entity)));
        });
    }

    static Systems get() { return snow().systems(); }

    static SnowImpl snow() { return SnowImpl.get(); }

    Plugin plugin() { return plugin; }

    EffectTypes effects() { return effects; }

    Targeting targeting() { return targeting; }

    Stats stats() { return stats; }

    Gauges gauges() { return gauges; }

    Statuses statuses() { return statuses; }

    Damages damages() { return damages; }

    Abilities abilities() { return abilities; }

    Tracks tracks() { return tracks; }

    public ItemTraits traits() { return itemTraits; }

    Equipment equipment() { return equipment; }

    Enchants enchants() { return enchants; }

    Pets pets() { return pets; }

    @Override
    public void openPets(Player player) { pets.open(player); }

    @Override
    public Pet petOf(org.bukkit.entity.Entity entity) { return pets.of(entity); }

    @Override
    public Player petOwner(org.bukkit.entity.Entity entity) { return pets.owner(entity); }

    @Override
    public Map<CustomEnchant, Integer> enchants(org.bukkit.inventory.ItemStack item) { return enchants.of(item); }

    Objectives objectives() { return objectives; }

    @Override
    public Groups groups() { return groups; }

    Instances rooms() { return instances; }

    Leaderboards leaderboards() { return leaderboards; }

    Profiles profiles() { return profiles; }

    SnowDatabase database() { return database; }

    PlayerData<EntityState> data() { return data; }

    String setting(String path, String def) { return config == null ? def : config.getString("systems." + path, def); }

    // ---- 종류 ----
    <T extends SnowEntry> void bind(Class<T> type, String kind, Store<?> store, Function<String, T> handle) { bindings.put(type, new Binding<>(kind, store, handle)); }

    /** content의 종류 이름과 저장소 */
    public Map<String, Store<?>> stores() {
        Map<String, Store<?>> result = new LinkedHashMap<>();
        bindings.values().forEach(binding -> result.put(binding.kind(), binding.store()));
        result.put("damage_stages", damages.stages);
        result.put("affixes", itemTraits.affixes);
        result.put("schedules", schedules.store);
        return result;
    }

    @SuppressWarnings("unchecked")
    private <T extends SnowEntry> Binding<T> binding(Class<T> type) {
        Binding<T> binding = (Binding<T>) bindings.get(type);
        if (binding == null) throw new IllegalArgumentException("지원하지 않는 타입: " + type.getName());
        return binding;
    }

    /** 짧은 이름은 snowlib에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀 */
    String id(Class<? extends SnowEntry> type, String text) { return id(binding(type).store(), text); }

    static String id(Store<?> store, String text) {
        String name = text.trim().toLowerCase(Locale.ROOT);
        if (name.indexOf(':') >= 0) return name;
        String first = "snowlib:" + name;
        if (store.get(first) != null) return first;
        String found = null;
        for (String id : store.ids()) {
            if (!id.substring(id.indexOf(':') + 1).equals(name)) continue;
            if (found != null) return first; // 둘 이상이면 전체 ID를 적어야 함
            found = id;
        }
        return found != null ? found : first;
    }

    @Override
    public <T extends SnowEntry> T entry(Class<T> type, String id) {
        // 아직 읽지 않은 항목을 가리킬 수도 있으므로 쓸 때마다 다시 찾는 객체를 돌려줌
        return binding(type).handle().apply(id(type, id));
    }

    @Override
    public <T extends SnowEntry> List<T> entries(Class<T> type) {
        Binding<T> binding = binding(type);
        return binding.store().ids().stream().map(binding.handle()).toList();
    }

    @Override
    public <T extends SnowEntry> T register(Plugin owner, Class<T> type, String name, Map<String, ?> values) {
        if (!enabled) throw new IllegalStateException("SnowLibrary의 config.yml에서 systems.enabled가 꺼져 있습니다.");
        Binding<T> binding = binding(type);
        return binding.handle().apply(snow().content().defineEntry(owner, binding.kind(), name, values));
    }

    /** 항목 이름의 공통 처리 */
    static String label(String id, String name) { return name != null ? name : id.substring(Math.max(id.lastIndexOf('/'), id.indexOf(':')) + 1); }

    static <T> T need(Store<T> store, String id) {
        T value = store.get(id);
        if (value == null) throw new IllegalStateException("정의되지 않은 항목: " + id);
        return value;
    }

    /** 맵이나 섹션을 하위 값까지 찾을 수 있는 섹션으로 바꿈. 아니면 null */
    static ConfigurationSection section(Object raw) {
        if (raw instanceof ConfigurationSection section) return section;
        if (!(raw instanceof Map<?, ?> map)) return null;
        ConfigurationSection result = new MemoryConfiguration();
        fill(result, map);
        return result;
    }

    private static void fill(ConfigurationSection section, Map<?, ?> map) {
        map.forEach((key, value) -> {
            if (value instanceof Map<?, ?> child) fill(section.createSection(String.valueOf(key)), child);
            else section.set(String.valueOf(key), value);
        });
    }

    // ---- 시작과 끝 ----
    public static SnowConfig defaults(SnowConfig config) {
        return config
                .defaults("systems.enabled", true, "능력치, 기술, 목표, 재화, 그룹, 인스턴스 기능. 쓰지 않으면 false (바꾼 뒤 서버를 다시 켜야 함)")
                .defaults("systems.ability-bar-key", "none", "숫자 키로 기술을 쓰는 칸을 켜고 끄는 키. swap이면 F키, sneak-swap이면 웅크리고 F키")
                .defaults("systems.stat-line", "<gray><name> <white><value>", "아이템 설명에 표시하는 능력치 한 줄")
                .defaults("systems.enchants.table-chance", 25, "인챈트 테이블을 쓸 때 커스텀 인챈트가 함께 붙을 확률(%). weight를 정한 인챈트만 나옴")
                .defaults("systems.enchants.drag-book", true, "커스텀 인챈트 책을 들고 인벤토리의 아이템을 클릭하면 바로 붙일지 여부")
                .defaults("systems.pets.max-active", 1, "한 번에 데리고 다닐 수 있는 펫의 수")
                .defaults("systems.instance-world", "snowlib_instances", "인스턴스를 만드는 빈 월드. 서버를 켤 때마다 비워지므로 다른 용도로 쓰지 말 것");
    }

    public void start(SnowConfig target) {
        config = target;
        enabled = target.getBoolean("systems.enabled", true);
        if (!enabled) return;
        database = SnowDatabase.of(target, "storage");
        data = PlayerData.builder(plugin, "systems", EntityState.class, EntityState::new).database(database).build();
        for (Listener listener : List.of(this, statuses, damages, abilities, equipment, enchants, pets, objectives, groups, instances, leaderboards, itemTraits, gauges)) Bukkit.getPluginManager().registerEvents(listener, plugin);
        // 다른 서버로 넘기기 전의 마지막 저장. 나갈 때와 같은 정리를 함
        snow().network().sessions().beforeSave(player -> {
            Body body = bodies.get(player.getUniqueId());
            if (body == null) return;
            abilities.interrupt(player);
            statuses.keep(body);
            body.state.clean();
            body.state.origin = null; // 인스턴스에 들어가기 전 위치는 이 서버의 것
        });
        snow().network().sessions().stayed(player -> statuses.restore(body(player)));
        SystemActions.register(this);
        groups.start();
        leaderboards.start();
        schedules.start();
        currencies.start();
    }

    /** 콘텐츠를 모두 읽은 뒤 */
    public void ready() {
        if (!enabled) return;
        instances.start();
        SnowScheduler.of(plugin).global().runTimer(40, 40, task -> pets.tick());
        for (Player player : Bukkit.getOnlinePlayers()) SnowScheduler.of(plugin).entity(player).run(() -> join(player));
    }

    public void stop() {
        if (!enabled) return;
        instances.stop();
        pets.stop();
        bodies.values().forEach(body -> {
            if (body.entity instanceof Player) statuses.keep(body);
        });
        bodies.clear();
        currencies.stop();
    }

    public void release(Plugin owner) {
        for (Extensions<?> extensions : List.of(variables, functions, conditions, providers, effects.types, targeting.types, damages.coded)) extensions.release(owner);
        groups.release(owner);
    }

    @Override
    public boolean enabled() { return enabled; }

    // ---- 엔티티 ----
    /** 없으면 만듦 */
    Body body(LivingEntity entity) {
        Body body = bodies.get(entity.getUniqueId());
        if (body == null || body.entity != entity) { // 다시 접속했거나 다시 불러온 엔티티
            if (entity instanceof Player player) {
                EntityState saved = data == null ? null : data.get(player.getUniqueId()).orElse(null);
                // 아직 불러오지 못했거나 이미 나간 플레이어. 저장하지 않는 빈 값으로 넘어감
                if (saved == null || !player.isOnline()) return new Body(player, saved == null ? new EntityState() : saved);
                body = new Body(player, saved);
            } else {
                body = new Body(entity, new EntityState());
            }
            bodies.put(entity.getUniqueId(), body);
            Body created = body;
            SnowScheduler.of(plugin).entity(entity).runTimer(PERIOD, PERIOD, task -> tick(task, created));
        }
        body.touched = SnowTime.now();
        return body;
    }

    /** 값을 가진 적이 없는 몹이면 null */
    Body peek(LivingEntity entity) { return entity instanceof Player ? body(entity) : bodies.get(entity.getUniqueId()); }

    EntityState state(LivingEntity entity) { return body(entity).state; }

    private void tick(SnowTask task, Body body) {
        UUID id = body.entity.getUniqueId();
        boolean player = body.entity instanceof Player;
        if (bodies.get(id) != body || (player ? !((Player) body.entity).isOnline() : !body.entity.isValid())) {
            task.cancel();
            bodies.remove(id, body);
            return;
        }
        body.tick += PERIOD;
        try {
            timed("statuses", () -> statuses.tick(body));
            timed("abilities", () -> abilities.tick(body));
            if (body.tick % 10 == 0) {
                timed("gauges", () -> gauges.tick(body));
                timed("stats", () -> stats.sync(body));
            }
            if (body.tick % 20 == 0 && body.entity instanceof Player online) timed("objectives", () -> objectives.tick(online));
            if (body.tick % 1200 == 0) body.state.clean();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, body.entity.getName() + "의 상태를 갱신하지 못했습니다.", e);
        }
        if (!player && body.statuses.isEmpty() && body.casting == null && body.state.modifiers.isEmpty() && SnowTime.now() - body.touched > IDLE && !gauges.running(body)
                && !stats.needed(body)) {
            task.cancel();
            bodies.remove(id, body);
        }
    }

    private static void timed(String name, Runnable action) {
        try (io.github.lumpq.snowlib.perf.Perf.Span ignored = io.github.lumpq.snowlib.core.perf.PerfImpl.span("system", name)) {
            action.run();
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) { join(event.getPlayer()); }

    private void join(Player player) {
        Body body = body(player);
        profiles.join(player);
        statuses.restore(body);
        stats.join(body);
        objectives.join(player);
        instances.join(player);
    }

    /** 다른 구성 요소가 나가는 플레이어를 정리한 뒤, 저장되기 전 */
    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        Body body = bodies.remove(event.getPlayer().getUniqueId());
        if (body == null) return;
        statuses.keep(body);
        body.state.clean();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) { later(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) { later(event.getPlayer()); }

    /** 이벤트가 끝나 손에 든 아이템이 바뀐 뒤 */
    private void later(Player player) { SnowScheduler.of(plugin).entity(player).run(() -> refresh(player)); }

    // ---- 능력치 모으기 ----
    void giver(Giver giver) { givers.add(giver); }

    @Override
    public void refresh(LivingEntity entity) {
        Body body = bodies.get(entity.getUniqueId());
        if (body != null) body.collectedAt = 0;
    }

    @Override
    public String exportState(Player player) {
        EntityState copy = new EntityState();
        copy.replace(state(player));
        copy.clean();
        return new com.google.gson.Gson().toJson(copy);
    }

    @Override
    public void importState(Player player, String state) {
        EntityState loaded;
        try {
            loaded = state == null ? new EntityState() : new com.google.gson.Gson().fromJson(state, EntityState.class);
        } catch (com.google.gson.JsonParseException e) {
            throw new IllegalArgumentException("플레이어의 값을 읽을 수 없습니다.", e);
        }
        if (loaded == null) throw new IllegalArgumentException("플레이어의 값이 비어 있습니다.");
        Body body = body(player);
        body.state.replace(loaded);
        profiles.join(player);
        objectives.join(player);
        refresh(player);
        stats.join(body);
    }

    Collected collect(Body body) {
        long now = SnowTime.now();
        if (body.collecting || now - body.collectedAt < REFRESH || !SnowScheduler.of(plugin).isOwned(body.entity)) return body.collected;
        body.collecting = true; // 능력치를 주는 수식이 다시 능력치를 물어보면 이전 값을 씀
        try {
            Collector collector = new Collector(this);
            for (Giver giver : givers) giver.give(body, collector);
            providers.forEach((name, provider) -> {
                collector.source = name;
                try {
                    provider.provide(body.entity, collector);
                } catch (RuntimeException e) {
                    providers.owner(name).getLogger().log(Level.SEVERE, "능력치 제공자 '" + name + "' 오류", e);
                }
            });
            body.collected = new Collected(collector.stats, collector.abilities);
            body.collectedAt = now;
        } finally {
            body.collecting = false;
        }
        return body.collected;
    }

    // ---- 수식 ----
    private final FormulaParser.Lookup lookup = new FormulaParser.Lookup() {
        @Override
        public double variable(String name, FormulaParser.Scope scope) {
            Double given = scope.values().get(name);
            if (given != null) return given;
            LivingEntity entity = scope.self();
            String rest = name;
            if (name.equals("distance")) return scope.self() == null || scope.target() == null || !scope.self().getWorld().equals(scope.target().getWorld()) ? 0
                    : scope.self().getLocation().distance(scope.target().getLocation());
            if (name.startsWith("target.")) {
                entity = scope.target();
                rest = name.substring(7);
            } else if (name.startsWith("self.")) {
                rest = name.substring(5);
            }
            int dot = rest.indexOf('.');
            Formula.Variable variable = variables.get(dot < 0 ? rest : rest.substring(0, dot));
            if (variable == null) {
                if (warned.add(name)) plugin.getLogger().warning("수식에 알 수 없는 변수 '" + name + "'이(가) 있어 0으로 계산합니다.");
                return 0;
            }
            return entity == null ? 0 : variable.value(entity, dot < 0 ? "" : rest.substring(dot + 1));
        }

        @Override
        public Formula.Function function(String name) {
            Formula.Function builtin = FormulaParser.builtin(name);
            return builtin != null ? builtin : functions.get(name);
        }

        @Override
        public double placeholder(String text, FormulaParser.Scope scope) {
            try {
                return Double.parseDouble(snow().placeholders().resolvePlain(text, scope.self() instanceof Player player ? player : null).trim());
            } catch (NumberFormatException e) {
                return 0;
            }
        }
    };

    @Override
    public Formula formula(String text) { return FormulaParser.parse(text, lookup); }

    @Override
    public void variable(Plugin owner, String prefix, Formula.Variable variable) { variables.put(owner, prefix, variable); }

    @Override
    public void function(Plugin owner, String name, Formula.Function function) {
        if (FormulaParser.builtin(name) != null) throw new IllegalStateException("기본으로 있는 함수입니다: " + name);
        functions.put(owner, name, function);
    }

    @Override
    public void effectType(Plugin owner, String name, EffectType type) { effects.types.put(Objects.requireNonNull(owner), name, type); }

    @Override
    public void targetType(Plugin owner, String name, TargetType type) { targeting.types.put(Objects.requireNonNull(owner), name, type); }

    @Override
    public void condition(Plugin owner, String name, BiPredicate<ActionContext, List<String>> test) { conditions.put(owner, name, test); }

    /** if와 require의 첫 단어. 없으면 null */
    public BiPredicate<ActionContext, List<String>> condition(String name) { return conditions.get(name); }

    /** 조건의 한쪽이 stat.strength * 2처럼 변수를 쓰는 수식이면 계산함 */
    public OptionalDouble numeric(String text, ActionContext context) {
        int dot = text.indexOf('.');
        if (!enabled || dot <= 0 || !Character.isLetter(text.charAt(0))) return OptionalDouble.empty();
        String first = text.substring(0, dot);
        if (!first.equals("target") && !first.equals("self") && variables.get(first) == null) return OptionalDouble.empty();
        LivingEntity self = context.player() != null ? context.player() : context.self() instanceof LivingEntity living ? living : null;
        return OptionalDouble.of(formula(text).eval(self, context.self() instanceof LivingEntity living ? living : null, Map.of()));
    }

    @Override
    public Effect effect(String type, Map<String, ?> values) { return effects.create(type, section(values)); }

    @Override
    public Targeter targeter(String type, Map<String, ?> values) { return targeting.create(type, section(values)); }

    @Override
    public void damageStage(Plugin owner, String name, int order, DamageStage stage) { damages.stage(owner, name, order, stage); }

    @Override
    public void statProvider(Plugin owner, String name, StatProvider provider) { providers.put(owner, name, provider); }

    @Override
    public double deal(Damage damage) { return damages.deal(damage); }

    @Override
    public void report(Player player, String type, String subject, double amount) {
        if (enabled) objectives.report(player, type, List.of(subject), amount);
    }

    @Override
    public void openEquipment(Player player) { equipment.open(player); }

    @Override
    public void openObjectives(Player player) { objectives.open(player); }

    /** 기술의 시전을 끊음 */
    public void interrupt(LivingEntity entity) {
        if (enabled) abilities.interrupt(entity);
    }

    /** 정의한 상태가 몹의 이동을 막고 있는지 */
    public boolean holding(LivingEntity entity) { return enabled && statuses.holds(entity, "move"); }

    /** 효과의 피해를 주는 중인지 */
    public boolean dealing() { return damages.busy(); }

    public boolean enemies(LivingEntity entity, LivingEntity other) { return targeting.enemies(entity, other); }

    @Override
    public AbilityBar abilityBar() { return abilities.bar; }

    @Override
    public ItemDataAccess items() { return itemTraits; }

    @Override
    public List<Instance> instances() { return instances.all(); }

    /** 두 모서리 사이를 인스턴스에서 쓸 구조물로 저장함 */
    public void saveStructure(String name, Location first, Location second) throws java.io.IOException { instances.save(name, first, second); }

    /** 몹을 읽을 때 stats와 abilities의 형식을 미리 확인함 */
    public void checkGrants(ConfigurationSection section) { mobGrants.put(section, Grants.of(this, section)); }

    // ---- 도우미 ----
    /** 효과를 소유한 플러그인의 이름으로 실행함 */
    void run(Effect effect, Player player, Store<?> store, String id, Map<String, Double> values) {
        Plugin owner = store.owner(id);
        if (owner != null && effect != EffectTypes.NOTHING) effect.apply(Cast.of(player, player, owner, values));
    }

    static <E extends org.bukkit.event.Event> E call(E event) {
        Bukkit.getPluginManager().callEvent(event);
        return event;
    }

    static Location location(String text) {
        if (text == null) return null;
        String[] part = text.split(" ");
        var world = Bukkit.getWorld(part[0]);
        return world == null ? null : new Location(world, Double.parseDouble(part[1]), Double.parseDouble(part[2]), Double.parseDouble(part[3]), Float.parseFloat(part[4]), Float.parseFloat(part[5]));
    }

    static String text(Location at) {
        return Objects.requireNonNull(at.getWorld()).getName() + " " + at.getX() + " " + at.getY() + " " + at.getZ() + " " + at.getYaw() + " " + at.getPitch();
    }

    /** HUD에 표시할, 걸려 있는 상태 */
    public List<HudPainter.Active> shownStatuses(LivingEntity entity) { return enabled ? statuses.shown(entity) : List.of(); }

    /** 점검용: 수식과 효과를 실제로 읽어 봄 */
    public void selfTest() {
        double value = formula("(2 + 3) * 2 ^ 2 - min(4, 8) + (x > 1 ? 1 : 0)").eval(null, Map.of("x", 2.0));
        if (value != 17) throw new IllegalStateException("수식 결과가 다릅니다: " + value);
        effects.compile(List.of("message a", Map.of("type", "damage", "amount", "5", "target", Map.of("type", "cone", "range", 3))), "점검");
        for (String particle : List.of("flame", "dust")) if (Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(particle)) == null) throw new IllegalStateException("없는 파티클: " + particle);
    }

    /** 점검용 */
    public String summary() {
        StringBuilder text = new StringBuilder();
        stores().forEach((kind, store) -> {
            if (!store.isEmpty()) text.append(text.isEmpty() ? "" : ", ").append(kind).append(' ').append(store.ids().size());
        });
        return text.isEmpty() ? "정의한 항목 없음" : text.toString();
    }

    ContentImpl content() { return snow().content(); }
}
