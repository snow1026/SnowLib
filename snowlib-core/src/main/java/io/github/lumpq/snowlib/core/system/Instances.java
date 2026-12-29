package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.SnowTime;
import io.github.lumpq.snowlib.world.Blueprint;
import io.github.lumpq.snowlib.world.Box;
import io.github.lumpq.snowlib.world.Sight;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** 빈 월드 하나를 멀리 떨어진 자리로 나누어 쓰는 전용 공간 */
final class Instances implements Listener {
    private static final int SPACING = 1024;
    private static final int COLUMNS = 200;
    private static final int FLOOR = 64;
    private static final int BLOCKS_PER_TICK = 5000;

    /** 구조물이 없을 때 만드는 바닥과 벽 */
    record Platform(int size, BlockData block, int wall, BlockData wallBlock) {}

    /** @param marker 구조물의 표식 이름. 있으면 표식마다 소환함; 없으면 null */
    record MobSpawn(String mob, double[] at, String marker, Formula amount, Formula level) {}

    record Goal(String name, String text, Matcher matcher, Formula amount) {}

    /** @param time 버티는 시간(틱). 0이면 쓰지 않음 */
    record Stage(String name, String title, Effect start, List<MobSpawn> mobs, List<Goal> goals, boolean clear, int time, Effect end, String next) {
        /** 저절로 끝나는 단계인지. 아니면 코드나 액션으로 넘김 */
        boolean automatic() { return clear || time > 0 || !goals.isEmpty(); }
    }

    /** @param spawn 좌표; 구조물의 spawn 표식을 쓰면 null */
    record Definition(String name, String structure, String layout, Platform platform, double[] spawn, float yaw, int maxPlayers, int limit, int lives, String condition, int endDelay, long daytime,
                      boolean keepInventory, Map<String, Stage> stages, Effect start, Effect success, Effect fail) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section), (id, type) -> prepare(), id -> {});
    private boolean started;
    private final List<Room> rooms = new CopyOnWriteArrayList<>();
    private final Set<UUID> waiting = ConcurrentHashMap.newKeySet(); // 공간을 짓는 동안 기다리는 플레이어
    private int next = (int) (SnowTime.now() / 1000 % (COLUMNS * COLUMNS)); // 지난번 실행에서 쓴 자리와 겹치지 않게 함
    private World world;

    Instances(Systems systems) {
        this.systems = systems;
        systems.bind(InstanceType.class, "instances", store, Handle::new);
    }

    // ---- yml ----
    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        Map<String, Stage> stages = new LinkedHashMap<>();
        Map<String, ConfigurationSection> children = Yaml.children(s, "stages");
        List<String> names = List.copyOf(children.keySet());
        children.forEach((name, stage) -> {
            int index = names.indexOf(name);
            try {
                stages.put(name, stage(name, stage, index + 1 < names.size() ? names.get(index + 1) : null));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("stages의 '" + name + "': " + e.getMessage());
            }
        });
        if (stages.isEmpty()) throw new IllegalArgumentException("stages에 단계를 하나 이상 적으세요.");
        for (Stage stage : stages.values()) if (stage.next() != null && !stages.containsKey(stage.next())) throw new IllegalArgumentException("'" + stage.name() + "'의 next 단계가 없습니다: " + stage.next());
        String structure = s.getString("structure");
        if (structure != null && !structure.matches("[a-zA-Z0-9_./-]+") || structure != null && structure.contains("..")) throw new IllegalArgumentException("structure의 이름이 잘못되었습니다: " + structure);
        ConfigurationSection platform = s.getConfigurationSection("platform");
        int size = platform == null ? 21 : platform.getInt("size", 21);
        if (size < 3 || size > 201) throw new IllegalArgumentException("platform의 size는 3부터 201까지입니다: " + size);
        String layout = s.getString("layout");
        if (layout != null && structure != null) throw new IllegalArgumentException("structure와 layout은 하나만 적으세요.");
        double[] spawn = s.contains("spawn") ? Yaml.vector(s, "spawn") : structure != null || layout != null ? null : new double[] {size / 2.0, 1, size / 2.0};
        int limit = Yaml.ticks(s, "time-limit", 0);
        return new Definition(s.getString("name"), structure, layout, structure != null || layout != null ? null : new Platform(size, block(platform, "block", "stone_bricks"), platform == null ? 0 : platform.getInt("wall"),
                block(platform, "wall-block", "barrier")), spawn, (float) s.getDouble("spawn-yaw"), s.getInt("max-players", 4), limit, s.getInt("lives", -1), s.getString("if"), Yaml.ticks(s, "end-delay", 100),
                s.getLong("time", 6000), s.getBoolean("keep-inventory", true), stages, settings.effects("start"), settings.effects("success"), settings.effects("fail"));
    }

    private static BlockData block(ConfigurationSection s, String key, String def) {
        String text = s == null ? def : s.getString(key, def);
        try {
            return Bukkit.createBlockData(text.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("알 수 없는 블록: " + text);
        }
    }

    private Stage stage(String name, ConfigurationSection s, String following) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        List<MobSpawn> mobs = new ArrayList<>();
        for (ConfigurationSection mob : Yaml.children(s, "mobs").values()) {
            boolean marker = mob.isString("at");
            mobs.add(new MobSpawn(Yaml.required(mob, "mob"), marker ? null : Yaml.vector(mob, "at"), marker ? mob.getString("at") : null, systems.formula(mob.getString("amount", "1")), systems.formula(mob.getString("level", "0"))));
        }
        List<Goal> goals = new ArrayList<>();
        Yaml.children(s, "goals").forEach((key, goal) -> goals.add(new Goal(key, goal.getString("text", key), Matcher.of(systems, goal, "count"), systems.formula(goal.getString("amount", "1")))));
        return new Stage(name, s.getString("title"), settings.effects("start"), mobs, goals, s.getBoolean("clear"), Yaml.ticks(s, "time", 0), settings.effects("end"),
                s.getString("next", following));
    }

    // ---- 월드 ----
    /** 첫 입장 때 서버가 멈칫하지 않게 월드를 미리 만듦. 다른 플러그인은 나중에 등록하므로 등록할 때마다 확인함 */
    private void prepare() {
        if (started && world == null && !Systems.snow().platform().isFolia()) SnowScheduler.of(systems.plugin()).global().runLater(20, this::world);
    }

    void start() {
        started = true;
        if (!store.isEmpty()) prepare();
        SnowScheduler.of(systems.plugin()).global().runTimer(20, 20, task -> rooms.forEach(Room::tick));
    }

    private World world() {
        String name = systems.setting("instance-world", "snowlib_instances");
        if (world != null && Bukkit.getWorld(name) == world) return world;
        world = Bukkit.getWorld(name);
        if (world == null) {
            WorldCreator creator = new WorldCreator(name).environment(World.Environment.NORMAL).generateStructures(false);
            creator.generator(new ChunkGenerator() {});
            creator.biomeProvider(new BiomeProvider() {
                @Override
                public Biome getBiome(WorldInfo info, int x, int y, int z) { return Biome.THE_VOID; }

                @Override
                public List<Biome> getBiomes(WorldInfo info) { return List.of(Biome.THE_VOID); }
            });
            world = creator.createWorld();
        }
        if (world == null) throw new IllegalStateException("인스턴스 월드를 만들 수 없습니다: " + name);
        world.setAutoSave(false);
        world.setTime(18000); // 언데드가 햇빛에 타지 않게 함. 플레이어에게는 종류마다 정한 시간이 보임
        return world;
    }

    private boolean inside(World other) { return world != null && world.equals(other); }

    /** 다음에 같은 자리를 쓰더라도 비어 있도록 저장하지 않음 */
    @EventHandler
    public void onUnload(ChunkUnloadEvent event) {
        if (inside(event.getWorld())) event.setSaveChunk(false);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (inside(event.getLocation().getWorld()) && event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL) event.setCancelled(true);
    }

    void stop() {
        if (Systems.snow().platform().isFolia()) return;
        for (Room room : rooms) {
            for (Player player : room.players()) {
                Location origin = origin(player);
                room.players.remove(player.getUniqueId());
                player.resetPlayerTime();
                systems.state(player).origin = null;
                player.teleport(origin);
            }
            room.discard();
        }
        rooms.clear();
        if (world != null) Bukkit.unloadWorld(world, false);
        world = null;
    }

    /** 인스턴스 안에서 나갔거나 서버가 꺼졌던 플레이어를 원래 자리로 보냄 */
    void join(Player player) {
        EntityState state = systems.state(player);
        if (state.origin == null && !inside(player.getWorld())) return;
        SnowScheduler.of(systems.plugin()).entity(player).runLater(1, () -> {
            if (of(player) != null) return;
            Location origin = origin(player);
            state.origin = null;
            SnowScheduler.of(systems.plugin()).teleport(player, origin);
        });
    }

    private Location origin(Player player) {
        Location saved = Systems.location(systems.state(player).origin);
        return saved != null ? saved : Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    // ---- 구조물 ----
    private record Built(Map<String, List<Location>> markers, Box box) {}

    /** @return 다 지으면 표식의 위치와 건물의 범위로 완료됨 */
    private CompletableFuture<Built> build(Definition type, Location corner) {
        if (type.structure() != null) return Blueprint.named(type.structure()).paste(systems.plugin()).perTick(BLOCKS_PER_TICK).at(corner).thenApply(placed -> new Built(placed.markers(), placed.box()));
        if (type.layout() != null) {
            return systems.content().layout(type.layout()).build(corner).thenApply(layout -> {
                Map<String, List<Location>> markers = new HashMap<>();
                layout.rooms().forEach(room -> room.markers().forEach((name, places) -> markers.computeIfAbsent(name, key -> new ArrayList<>()).addAll(places)));
                return new Built(markers, layout.bounds());
            });
        }
        platform(type.platform(), corner);
        return CompletableFuture.completedFuture(new Built(Map.of(), Box.of(corner, corner.clone().add(type.platform().size() - 1, 1, type.platform().size() - 1))));
    }

    private static void platform(Platform platform, Location corner) {
        for (int x = 0; x < platform.size(); x++) {
            for (int z = 0; z < platform.size(); z++) {
                corner.clone().add(x, 0, z).getBlock().setBlockData(platform.block(), false);
                if (x != 0 && z != 0 && x != platform.size() - 1 && z != platform.size() - 1) continue;
                for (int y = 1; y <= platform.wall(); y++) corner.clone().add(x, y, z).getBlock().setBlockData(platform.wallBlock(), false);
            }
        }
    }

    /** 두 모서리 사이를 구조물로 저장함 */
    public void save(String name, Location first, Location second) throws IOException {
        Blueprint.capture(Box.of(first, second), true).save(name);
    }

    // ---- 열기 ----
    List<Instance> all() { return List.copyOf(rooms); }

    Room of(Player player) {
        for (Room room : rooms) if (room.players.contains(player.getUniqueId())) return room;
        return null;
    }

    private CompletableFuture<Instance> open(String id, Collection<? extends Player> players) {
        CompletableFuture<Instance> result = new CompletableFuture<>();
        if (Systems.snow().platform().isFolia()) return CompletableFuture.failedFuture(new UnsupportedOperationException("Folia에서는 월드를 만들 수 없어 인스턴스를 쓸 수 없습니다."));
        List<Player> members = List.copyOf(new LinkedHashSet<>(players));
        SnowScheduler scheduler = SnowScheduler.of(systems.plugin());
        scheduler.global().run(() -> {
            try {
                check(id, members);
                Definition type = Systems.need(store, id);
                int slot = next++ % (COLUMNS * COLUMNS);
                Room room = new Room(id, type, new Location(world(), (slot % COLUMNS) * SPACING, FLOOR, (slot / COLUMNS) * (double) SPACING));
                members.forEach(player -> waiting.add(player.getUniqueId()));
                build(type, room.corner.clone()).whenComplete((built, error) -> scheduler.global().run(() -> {
                    members.forEach(player -> waiting.remove(player.getUniqueId()));
                    if (error != null) {
                        fail(result, error);
                        return;
                    }
                    try {
                        room.markers = built.markers();
                        room.hold(built.box());
                        // 짓는 동안 나갔거나 다른 곳에 들어간 사람은 빼고 시작함
                        List<Player> ready = members.stream().filter(player -> player.isOnline() && !player.isDead() && of(player) == null).toList();
                        if (ready.isEmpty()) throw new IllegalStateException("들어갈 사람이 없습니다.");
                        enter(room, ready, result);
                    } catch (RuntimeException e) {
                        room.discard();
                        fail(result, e);
                    }
                }));
            } catch (RuntimeException e) {
                fail(result, e);
            }
        });
        return result;
    }

    private static void fail(CompletableFuture<?> result, Throwable error) {
        Throwable cause = error instanceof java.util.concurrent.CompletionException && error.getCause() != null ? error.getCause() : error;
        result.completeExceptionally(cause instanceof IllegalStateException ? cause : new IllegalStateException(cause.getMessage(), cause));
    }

    private void check(String id, List<Player> members) {
        Definition type = Systems.need(store, id);
        if (members.isEmpty() || members.size() > type.maxPlayers()) throw new IllegalStateException("1명부터 " + type.maxPlayers() + "명까지 들어갈 수 있습니다.");
        for (Player player : members) {
            if (!player.isOnline() || player.isDead()) throw new IllegalStateException(player.getName() + "님이 들어갈 수 없는 상태입니다.");
            if (of(player) != null || waiting.contains(player.getUniqueId())) throw new IllegalStateException(player.getName() + "님이 이미 다른 인스턴스에 있습니다.");
            if (type.condition() != null && !Conditions.test(type.condition(), new ActionContext(player, store.owner(id), null))) throw new IllegalStateException(player.getName() + "님의 조건이 맞지 않습니다.");
        }
    }

    private void enter(Room room, List<Player> members, CompletableFuture<Instance> result) {
        SnowScheduler scheduler = SnowScheduler.of(systems.plugin());
        rooms.add(room);
        List<CompletableFuture<Boolean>> moves = new ArrayList<>();
        for (Player player : members) {
            systems.state(player).origin = Systems.text(player.getLocation());
            room.players.add(player.getUniqueId());
            if (player.isInsideVehicle()) player.leaveVehicle();
            moves.add(scheduler.teleport(player, room.spawn()));
        }
        CompletableFuture.allOf(moves.toArray(CompletableFuture[]::new)).whenComplete((ignored, error) -> scheduler.global().run(() -> {
            for (Player player : members) if (!inside(player.getWorld())) room.players.remove(player.getUniqueId()); // 다른 플러그인이 순간이동을 막음
            if (room.players.isEmpty()) {
                room.close();
                result.completeExceptionally(new IllegalStateException("순간이동하지 못했습니다."));
                return;
            }
            room.begin();
            result.complete(room);
        }));
    }

    boolean busy() { return !rooms.isEmpty(); }

    void activity(Player player, String type, List<String> subjects, double amount, org.bukkit.block.Block block) {
        Room room = of(player);
        if (room != null) room.activity(player, type, subjects, amount, block);
    }

    // ---- 이벤트 ----
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Room room = of(event.getEntity());
        if (room == null) return;
        if (room.definition.keepInventory()) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            event.setKeepLevel(true);
            event.setDroppedExp(0);
        }
        if (room.lives == 0) room.out.add(event.getEntity().getUniqueId());
        else if (room.lives > 0) room.lives--;
        room.call(InstanceEvent.Type.DEATH, event.getEntity());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Room room = of(event.getPlayer());
        if (room == null) return;
        if (room.out.remove(event.getPlayer().getUniqueId())) {
            event.setRespawnLocation(origin(event.getPlayer()));
            SnowText.of("<red>부활 횟수를 모두 써서 나왔습니다").send(event.getPlayer());
            room.drop(event.getPlayer());
        } else {
            event.setRespawnLocation(room.spawn());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMobDeath(EntityDeathEvent event) {
        for (Room room : rooms) room.mobs.removeIf(mob -> mob.getUniqueId().equals(event.getEntity().getUniqueId()));
    }

    /** 명령어 등으로 밖으로 나간 플레이어. 지금 있는 자리에 그대로 둠 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent event) {
        Room room = of(event.getPlayer());
        if (room != null && inside(event.getFrom()) && !inside(event.getPlayer().getWorld())) room.drop(event.getPlayer());
    }

    /** origin은 남겨 두어 다시 접속할 때 돌려보냄 */
    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent event) {
        Room room = of(event.getPlayer());
        if (room == null) return;
        room.players.remove(event.getPlayer().getUniqueId());
        event.getPlayer().resetPlayerTime();
        room.call(InstanceEvent.Type.LEAVE, event.getPlayer());
        room.check();
    }

    // ---- 진행 중인 인스턴스 ----
    final class Room implements Instance {
        private final String id;
        private final Definition definition; // 진행 중에 설정을 다시 읽어도 시작할 때의 내용으로 끝까지 감
        private final Location corner;
        private Box held;
        private final Set<UUID> players = Collections.synchronizedSet(new LinkedHashSet<>());
        private final Set<UUID> out = ConcurrentHashMap.newKeySet();
        private final List<LivingEntity> mobs = new CopyOnWriteArrayList<>();
        private final Map<String, Double> progress = new ConcurrentHashMap<>();
        private final Map<String, Object> data = new ConcurrentHashMap<>();
        private final long started = SnowTime.now();
        private long staged;
        private Stage stage;
        private int lives;
        private boolean finished;
        private Map<String, List<Location>> markers = Map.of();

        Room(String id, Definition definition, Location corner) {
            this.id = id;
            this.definition = definition;
            this.corner = corner;
            this.lives = definition.lives();
        }

        private Location spawn() {
            Location marker = marker("spawn");
            if (definition.spawn() == null) return marker != null ? marker : at(1.5, 1, 1.5);
            Location at = at(definition.spawn()[0], definition.spawn()[1], definition.spawn()[2]);
            at.setYaw(definition.yaw());
            return at;
        }

        private void call(InstanceEvent.Type type, Player player) { Systems.call(new InstanceEvent(this, type, player)); }

        private void each(Effect effect) {
            if (effect == EffectTypes.NOTHING || store.owner(id) == null) return;
            Map<String, Double> values = Map.of("players", (double) players.size(), "seconds", (double) elapsed().toSeconds());
            for (Player player : players()) effect.apply(Cast.of(player, player, store.owner(id), values));
        }

        void begin() {
            for (Player player : players()) player.setPlayerTime(definition.daytime(), false);
            each(definition.start());
            call(InstanceEvent.Type.START, null);
            enter(definition.stages().values().iterator().next());
        }

        private void enter(Stage next) {
            stage = next;
            staged = SnowTime.now();
            progress.clear();
            call(InstanceEvent.Type.STAGE, null);
            if (next.title() != null) for (Player player : players()) SnowText.of(next.title()).title(player, null);
            each(next.start());
            Map<String, Double> values = Map.of("players", (double) players.size());
            for (MobSpawn spawn : next.mobs()) {
                int amount = Math.min(200, (int) spawn.amount().eval(null, values));
                List<Location> places = spawn.marker() != null ? markers(spawn.marker()) : List.of(at(spawn.at()[0], spawn.at()[1], spawn.at()[2]));
                if (places.isEmpty()) systems.plugin().getLogger().warning("인스턴스 '" + id + "'의 구조물에 @" + spawn.marker() + " 표식이 없습니다.");
                for (Location place : places) for (int i = 0; i < amount; i++) {
                    // 같은 자리에 겹치지 않게 조금씩 흩어 놓음
                    double angle = i * 2.4;
                    double away = i == 0 ? 0 : 0.6 * Math.sqrt(i);
                    Location at = place.clone().add(Math.cos(angle) * away, 0, Math.sin(angle) * away);
                    if (!Sight.open(at.getBlock())) at = place.clone();
                    try {
                        track(EffectTypes.spawn(spawn.mob(), at, (int) spawn.level().eval(null, values)));
                    } catch (IllegalArgumentException e) {
                        systems.plugin().getLogger().warning("인스턴스 '" + id + "': " + e.getMessage());
                    }
                }
            }
        }

        void tick() {
            if (finished) return;
            mobs.removeIf(mob -> !mob.isValid());
            if (definition.limit() > 0 && SnowTime.now() - started >= definition.limit() * 50L) {
                finish(false);
                return;
            }
            if (!check()) return;
            for (Player player : players()) {
                if (player.getLocation().getY() < FLOOR - 40 && !player.isDead()) { // 허공으로 떨어짐
                    player.setFallDistance(0);
                    SnowScheduler.of(systems.plugin()).teleport(player, spawn());
                }
            }
            advance();
        }

        /** @return 아직 진행 중인지 */
        private boolean check() {
            if (finished) return false;
            if (players.isEmpty()) {
                finished = true;
                call(InstanceEvent.Type.FAIL, null);
                close();
                return false;
            }
            return true;
        }

        private void advance() {
            if (finished || stage == null || !stage.automatic()) return;
            Map<String, Double> values = Map.of("players", (double) players.size());
            if (stage.time() > 0 && SnowTime.now() - staged < stage.time() * 50L) return;
            if (stage.clear() && !mobs.isEmpty()) return;
            for (Goal goal : stage.goals()) if (progress.getOrDefault(goal.name(), 0.0) < goal.amount().eval(null, values)) return;
            Stage done = stage;
            each(done.end());
            if (stage != done || finished) return; // end에서 직접 단계를 바꿈
            if (done.next() == null) finish(true);
            else enter(definition.stages().get(done.next()));
        }

        void activity(Player player, String type, List<String> subjects, double amount, org.bukkit.block.Block block) {
            if (finished || stage == null) return;
            for (Goal goal : stage.goals()) {
                if (goal.matcher().matches(player, type, subjects, block, store.owner(id))) progress.merge(goal.name(), amount * goal.matcher().value().eval(player), Double::sum);
            }
        }

        /** 치환자용: 지금 단계에서 할 일 */
        String goal() {
            if (stage == null) return "";
            Map<String, Double> values = Map.of("players", (double) players.size());
            for (Goal goal : stage.goals()) {
                double need = goal.amount().eval(null, values);
                double now = progress.getOrDefault(goal.name(), 0.0);
                if (now < need) return goal.text() + " " + Stats.number(now, 0) + "/" + Stats.number(need, 0);
            }
            if (stage.clear() && !mobs.isEmpty()) return "남은 적 " + mobs.size();
            if (stage.time() > 0) return "버티기 " + Math.max(0, (stage.time() * 50L - (SnowTime.now() - staged)) / 1000) + "초";
            return "";
        }

        /** 원래 자리로 보내지 않고 명단에서만 뺌 */
        private void drop(Player player) {
            players.remove(player.getUniqueId());
            player.resetPlayerTime();
            systems.state(player).origin = null;
            call(InstanceEvent.Type.LEAVE, player);
            check();
        }

        private void discard() {
            finished = true;
            letGo();
            for (LivingEntity mob : mobs) {
                MobTexture.clear(mob);
                mob.remove();
            }
            mobs.clear();
        }

        /** 플레이어에게서 먼 방의 청크가 내려가면 그 방의 몹이 죽은 것처럼 되므로, 닫을 때까지 붙들어 둠 */
        void hold(Box box) {
            held = box;
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) box.world().addPluginChunkTicket(x, z, systems.plugin());
        }

        private void letGo() {
            if (held == null) return;
            for (int x = held.minX() >> 4; x <= held.maxX() >> 4; x++) for (int z = held.minZ() >> 4; z <= held.maxZ() >> 4; z++) held.world().removePluginChunkTicket(x, z, systems.plugin());
            held = null;
        }

        void close() {
            if (!rooms.remove(this)) return;
            discard();
            // 떨어진 아이템과 투사체까지 지움
            for (Entity entity : Objects.requireNonNull(corner.getWorld()).getNearbyEntities(corner, SPACING / 2.0, 512, SPACING / 2.0)) if (!(entity instanceof Player)) entity.remove();
            call(InstanceEvent.Type.CLOSE, null);
        }

        @Override
        public InstanceType type() { return new Handle(id); }

        @Override
        public List<Player> players() {
            synchronized (players) {
                return players.stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList();
            }
        }

        @Override
        public String stage() { return finished || stage == null ? null : stage.name(); }

        @Override
        public Duration elapsed() { return Duration.ofMillis(SnowTime.now() - started); }

        @Override
        public int lives() { return lives; }

        @Override
        public Location at(double x, double y, double z) { return corner.clone().add(x, y, z); }

        @Override
        public List<Location> markers(String name) { return markers.getOrDefault(name, List.of()).stream().map(Location::clone).toList(); }

        @Override
        public List<LivingEntity> mobs() { return List.copyOf(mobs); }

        @Override
        public void track(LivingEntity mob) {
            mob.setPersistent(false);
            SnowImpl.get().adapter().keep(mob);
            mobs.add(mob);
        }

        @Override
        public void stage(String name) {
            Stage next = definition.stages().get(name);
            if (next == null) throw new IllegalArgumentException("없는 단계: " + name);
            if (!finished) enter(next);
        }

        @Override
        public void finish(boolean success) {
            if (finished) return;
            finished = true;
            each(success ? definition.success() : definition.fail());
            call(success ? InstanceEvent.Type.SUCCESS : InstanceEvent.Type.FAIL, null);
            if (success) for (Player player : players()) systems.objectives().report(player, "instance", List.of(id), 1);
            SnowScheduler.of(systems.plugin()).global().runLater(Math.max(1, definition.endDelay()), () -> {
                for (Player player : players()) leave(player);
                SnowScheduler.of(systems.plugin()).global().runLater(20, this::close);
            });
        }

        @Override
        public void leave(Player player) {
            if (!players.contains(player.getUniqueId())) return;
            Location origin = origin(player);
            if (player.isDead()) { // 부활할 때 내보냄
                out.add(player.getUniqueId());
                return;
            }
            players.remove(player.getUniqueId());
            player.resetPlayerTime();
            SnowScheduler.of(systems.plugin()).teleport(player, origin).thenAccept(moved -> {
                if (moved) systems.state(player).origin = null;
            });
            call(InstanceEvent.Type.LEAVE, player);
            check();
        }

        @Override
        public Map<String, Object> data() { return data; }
    }

    private final class Handle extends BaseEntry implements InstanceType {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public CompletableFuture<Instance> open(Collection<? extends Player> players) { return Instances.this.open(id(), players); }
    }
}
