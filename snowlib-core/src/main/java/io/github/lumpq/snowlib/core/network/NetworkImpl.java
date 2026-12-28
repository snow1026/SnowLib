package io.github.lumpq.snowlib.core.network;

import com.google.gson.Gson;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.network.NetChannel;
import io.github.lumpq.snowlib.network.NetworkLocation;
import io.github.lumpq.snowlib.network.NetworkLock;
import io.github.lumpq.snowlib.network.NetworkPlayer;
import io.github.lumpq.snowlib.network.NetworkPlayerEvent;
import io.github.lumpq.snowlib.network.NetworkServer;
import io.github.lumpq.snowlib.network.NetworkServerEvent;
import io.github.lumpq.snowlib.network.SharedMap;
import io.github.lumpq.snowlib.network.SnowNetwork;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.DoubleSupplier;
import java.util.logging.Level;

/** 서버들이 Redis의 알림으로 서로를 알고 이야기함. 켜지 않으면 이 서버만 있는 네트워크처럼 동작함 */
public final class NetworkImpl implements SnowNetwork, Listener {
    static final Gson GSON = new Gson();
    static final String RELEASE = "if redis.call('GET',KEYS[1])==ARGV[1] then return redis.call('DEL',KEYS[1]) end return 0";
    private static final long BEAT = 2; // 초
    private static final long GONE = TimeUnit.SECONDS.toNanos(8); // 이만큼 소식이 없으면 꺼진 서버로 봄
    private static final long LEAVE = TimeUnit.SECONDS.toNanos(3); // 나간 것이 아니라 옮기는 중일 수 있어 기다리는 시간

    /** @param strict Redis가 끊긴 동안 세션을 확인하지 못하면 접속을 막을지 */
    public record Settings(String server, String group, String prefix, String host, int port, String user, String password, int database, boolean ssl, boolean commands, boolean strict) {}

    /** 오가는 말 하나. kind는 say, ask, ok, fail */
    record Packet(String from, String server, String topic, String kind, String id, String data) {}

    private record Beat(String group, int players, int max, boolean open, double tps, Map<String, String> properties) {}

    private record Who(String id, String name) {}

    /** @param at 마지막으로 소식을 들은 때 */
    private record Peer(String instance, NetworkServer server, long at) {}

    private record Leaving(String server, long at) {}

    private record Arrival(NetworkLocation to, String friend) {}

    private record Say(String player, String text) {}

    /** 알림을 받는 스레드에서 처리함. 빨리 끝나야 함 */
    @FunctionalInterface
    interface Direct {
        void receive(Packet packet);
    }

    final Plugin plugin;
    final String instance = UUID.randomUUID().toString();
    private final DoubleSupplier tps;
    private final Map<String, Peer> peers = new ConcurrentHashMap<>(); // 이름의 소문자
    private final Map<UUID, NetworkPlayer> players = new ConcurrentHashMap<>();
    private final Map<UUID, Leaving> leaving = new ConcurrentHashMap<>();
    private final Map<String, String> properties = new ConcurrentHashMap<>();
    private final Map<String, Direct> topics = new ConcurrentHashMap<>();
    private final Map<String, ChannelImpl<?>> channels = new ConcurrentHashMap<>();
    private final Map<String, SharedMapImpl<?>> maps = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<String>> waiting = new ConcurrentHashMap<>();
    private final Map<UUID, CompletableFuture<Boolean>> moves = new ConcurrentHashMap<>();
    private final Map<UUID, Arrival> arrivals = new ConcurrentHashMap<>();
    private final Map<String, Long> localLocks = new ConcurrentHashMap<>();
    private final Sessions sessions = new Sessions(this);
    private ScheduledExecutorService worker;
    private volatile Settings settings;
    private volatile Redis redis;
    private volatile boolean up;
    private volatile boolean complained;
    private volatile boolean open = true;
    private volatile long upSince;
    private volatile int maxPlayers;
    private long beats;
    private long warnedTwin;

    public NetworkImpl(Plugin plugin, DoubleSupplier tps) {
        this.plugin = plugin;
        this.tps = tps;
    }

    // ---- 시작과 끝 ----
    public static void defaults(SnowConfig config) {
        config.defaults("network.enabled", false, "여러 서버를 Redis로 연결함. 켜면 플레이어 데이터가 서버를 옮길 때도 안전하게 이어짐 (바꾼 뒤 서버를 다시 켜야 함)")
                .defaults("network.server", "", "프록시(velocity.toml의 servers)에 등록한 이 서버의 이름. 서버마다 달라야 함")
                .defaults("network.group", "default", "같은 역할의 서버를 묶는 이름. 예: lobby")
                .defaults("network.redis.host", "localhost")
                .defaults("network.redis.port", 6379)
                .defaults("network.redis.user", "")
                .defaults("network.redis.password", "")
                .defaults("network.redis.database", 0)
                .defaults("network.redis.ssl", false)
                .defaults("network.prefix", "snowlib", "한 Redis를 여러 네트워크가 함께 쓸 때 구분하는 이름")
                .defaults("network.remote-commands", false, "다른 서버가 이 서버의 콘솔로 명령어를 실행할 수 있게 함")
                .defaults("network.strict-sessions", true, "Redis에 연결할 수 없는 동안 접속을 막음. false면 서버를 옮길 때 저장된 값이 되돌아갈 수 있음")
                .defaults("network.sync", List.of(), "서버를 옮겨도 이어지게 할 것: inventory, ender_chest, health, food, experience, effects, game_mode. storage가 mysql이어야 함");
    }

    /** config.yml에서 켰을 때만 연결함 */
    public void start(SnowConfig config) {
        if (!config.getBoolean("network.enabled", false)) return;
        String server = config.getString("network.server", "").trim();
        if (server.isEmpty() || !server.matches("[A-Za-z0-9_.-]{1,64}")) {
            plugin.getLogger().severe("network.server에 프록시에 등록한 이 서버의 이름을 적으세요. 네트워크를 켜지 않습니다.");
            return;
        }
        if (!config.getString("storage.type", "sqlite").equalsIgnoreCase("mysql")) {
            plugin.getLogger().warning("network를 켰지만 storage가 mysql이 아니어서 플레이어 데이터는 서버마다 따로 저장됩니다.");
        }
        start(new Settings(server, config.getString("network.group", "default"), config.getString("network.prefix", "snowlib"), config.getString("network.redis.host", "localhost"),
                config.getInt("network.redis.port", 6379), config.getString("network.redis.user", ""), config.getString("network.redis.password", ""), config.getInt("network.redis.database", 0),
                config.getBoolean("network.redis.ssl", false), config.getBoolean("network.remote-commands", false), config.getBoolean("network.strict-sessions", true)));
    }

    public void start(Settings target) {
        settings = target;
        maxPlayers = Bukkit.getMaxPlayers();
        worker = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "SnowLibrary Network");
            thread.setDaemon(true);
            return thread;
        });
        for (Player player : Bukkit.getOnlinePlayers()) players.put(player.getUniqueId(), new NetworkPlayer(player.getUniqueId(), player.getName(), target.server()));
        builtin();
        sessions.start();
        redis = new Redis(new Redis.Address(target.host(), target.port(), target.user(), target.password(), target.database(), target.ssl()),
                List.of(channel(null), channel(target.server())), new Redis.Listener() {
            @Override
            public void message(String text) { receive(text); }

            @Override
            public void state(boolean connected, IOException error) { changed(connected, error); }
        });
        worker.scheduleWithFixedDelay(() -> safely(this::beat), BEAT, BEAT, TimeUnit.SECONDS);
        worker.scheduleWithFixedDelay(() -> safely(() -> maps.values().forEach(SharedMapImpl::expire)), 1, 1, TimeUnit.SECONDS);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getPluginManager().registerEvents(sessions, plugin);
        Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "BungeeCord");
    }

    /** 플러그인의 데이터를 모두 저장한 뒤 */
    public void stop() {
        if (redis == null || worker.isShutdown()) return;
        sessions.stop();
        say(null, "#bye", "");
        redis.close(); // 앞의 두 명령을 보내고 닫음
        worker.shutdownNow();
        up = false;
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(plugin, "BungeeCord");
    }

    /** 플러그인이 꺼지면 그 코드를 더 부르지 않음 */
    public void release(Plugin owner) {
        channels.values().removeIf(channel -> channel.owner == owner && topics.remove(channel.topic) != null);
        maps.values().removeIf(map -> map.owner == owner);
    }

    private void safely(Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) { // 예외가 나가면 타이머가 멈춤
            plugin.getLogger().log(Level.SEVERE, "네트워크 작업 오류", e);
        }
    }

    private void changed(boolean connected, IOException error) {
        boolean before = up;
        up = connected;
        if (connected) {
            upSince = System.nanoTime();
            complained = false;
            plugin.getLogger().info("네트워크에 연결했습니다: " + settings.server() + " (" + settings.group() + ")");
            say(null, "#hello", "");
            worker.execute(() -> safely(() -> {
                beat();
                roster();
                maps.values().forEach(SharedMapImpl::load); // 끊긴 동안 바뀐 값
            }));
        } else if (before || !complained) {
            complained = true;
            plugin.getLogger().warning("Redis에 연결할 수 없어 다시 시도합니다: " + settings.host() + ":" + settings.port() + " (" + error.getMessage() + ")");
        }
    }

    // ---- 상태 ----
    Settings settings() { return settings; }

    public Sessions sessions() { return sessions; }

    Redis redis() { return redis; }

    ScheduledExecutorService worker() { return worker; }

    String key(String name) { return settings.prefix() + ":" + name; }

    String channel(String server) { return key(server == null ? "all" : "server:" + server.toLowerCase(Locale.ROOT)); }

    @Override
    public boolean enabled() { return settings != null; }

    @Override
    public boolean connected() { return up; }

    @Override
    public NetworkServer self() {
        Settings now = settings;
        int max = maxPlayers == 0 ? Bukkit.getMaxPlayers() : maxPlayers;
        if (now == null) return new NetworkServer("local", "default", Bukkit.getOnlinePlayers().size(), max, open, tps.getAsDouble(), Map.copyOf(properties));
        int count = 0;
        for (NetworkPlayer player : players.values()) if (player.server().equals(now.server())) count++;
        return new NetworkServer(now.server(), now.group(), count, max, open, tps.getAsDouble(), Map.copyOf(properties));
    }

    @Override
    public List<NetworkServer> servers() {
        List<NetworkServer> result = new ArrayList<>(List.of(self()));
        peers.values().forEach(peer -> result.add(peer.server()));
        result.sort(Comparator.comparing(NetworkServer::name));
        return List.copyOf(result);
    }

    @Override
    public List<NetworkPlayer> players() {
        if (settings == null) return Bukkit.getOnlinePlayers().stream().map(player -> new NetworkPlayer(player.getUniqueId(), player.getName(), "local")).toList();
        return List.copyOf(players.values());
    }

    @Override
    public NetworkPlayer player(UUID id) {
        if (settings != null) return players.get(id);
        Player player = Bukkit.getPlayer(id);
        return player == null ? null : new NetworkPlayer(id, player.getName(), "local");
    }

    /** 다른 서버에 접속해 있으면 그 서버, 아니면 null */
    public String elsewhere(UUID id) {
        NetworkPlayer found = settings == null ? null : players.get(id);
        return found == null || found.server().equals(settings.server()) || !peers.containsKey(lower(found.server())) ? null : found.server();
    }

    /** 살아 있는 서버인지. 방금 연결해 아직 모르면 살아 있다고 봄 */
    boolean alive(String id) { return System.nanoTime() - upSince < GONE || peers.values().stream().anyMatch(peer -> peer.instance().equals(id)); }

    /** 이 서버 실행을 가리키는 이름을 가진 서버. 없으면 null */
    String serverOf(String id) { return peers.values().stream().filter(peer -> peer.instance().equals(id)).map(peer -> peer.server().name()).findFirst().orElse(null); }

    @Override
    public void property(String key, String value) {
        String old = value == null ? properties.remove(key) : properties.put(key, value);
        if (up && !java.util.Objects.equals(old, value)) worker.execute(() -> safely(this::announce));
    }

    @Override
    public void open(boolean value) {
        if (open == value) return;
        open = value;
        if (up) worker.execute(() -> safely(this::announce));
    }

    // ---- 서로 알기 ----
    private void announce() {
        NetworkServer self = self();
        say(null, "#beat", GSON.toJson(new Beat(self.group(), self.players(), self.maxPlayers(), self.open(), Math.round(self.tps() * 10) / 10.0, self.properties())));
    }

    private void beat() {
        announce();
        if (++beats % 5 == 0) roster();
        long now = System.nanoTime();
        peers.forEach((name, peer) -> {
            if (now - peer.at() > GONE && up) gone(peer);
        });
        leaving.forEach((id, left) -> {
            if (now - left.at() > LEAVE && leaving.remove(id, left)) quit(id, left.server());
        });
        if (up) sessions.renew();
    }

    private void roster() {
        say(null, "#players", GSON.toJson(players.values().stream().filter(player -> player.server().equals(settings.server())).map(player -> new Who(player.id().toString(), player.name())).toList()));
    }

    private void gone(Peer peer) {
        if (!peers.remove(lower(peer.server().name()), peer)) return;
        players.values().forEach(player -> {
            if (player.server().equals(peer.server().name())) leaving.putIfAbsent(player.id(), new Leaving(player.server(), System.nanoTime()));
        });
        event(new NetworkServerEventOf(peer.server(), false));
    }

    /** 이벤트는 만든 스레드를 기억하므로 부르는 스레드에서 만듦 */
    private record NetworkServerEventOf(NetworkServer server, boolean up) implements java.util.function.Supplier<Event> {
        @Override
        public Event get() { return new NetworkServerEvent(server, up); }
    }

    private void event(java.util.function.Supplier<Event> event) {
        if (plugin.isEnabled()) SnowScheduler.of(plugin).global().run(() -> Bukkit.getPluginManager().callEvent(event.get()));
    }

    private void join(NetworkPlayer player) {
        leaving.remove(player.id());
        NetworkPlayer old = players.put(player.id(), player);
        if (old == null) event(() -> new NetworkPlayerEvent(player, NetworkPlayerEvent.Type.JOIN, null));
        else if (!old.server().equals(player.server())) event(() -> new NetworkPlayerEvent(player, NetworkPlayerEvent.Type.SWITCH, old.server()));
    }

    private void quit(UUID id, String server) {
        NetworkPlayer player = players.get(id);
        if (player == null || !player.server().equals(server) || !players.remove(id, player)) return;
        event(() -> new NetworkPlayerEvent(player, NetworkPlayerEvent.Type.QUIT, null));
    }

    private static String lower(String name) { return name.toLowerCase(Locale.ROOT); }

    // ---- 주고받기 ----
    /** @param server 받을 서버. null이면 모두 */
    CompletableFuture<Long> say(String server, String topic, String data) { return post(server, new Packet(instance, settings.server(), topic, "say", null, data)); }

    private CompletableFuture<Long> post(String server, Packet packet) {
        if (server != null && server.equalsIgnoreCase(settings.server())) {
            worker.execute(() -> safely(() -> handle(packet)));
            return CompletableFuture.completedFuture(1L);
        }
        return redis.call("PUBLISH", channel(server), GSON.toJson(packet)).thenApply(count -> (Long) count);
    }

    CompletableFuture<String> ask(String server, String topic, String data, Duration timeout) {
        String id = UUID.randomUUID().toString();
        CompletableFuture<String> answer = new CompletableFuture<>();
        waiting.put(id, answer);
        answer.orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS).whenComplete((value, error) -> waiting.remove(id));
        post(server, new Packet(instance, settings.server(), topic, "ask", id, data)).whenComplete((count, error) -> {
            if (error != null) answer.completeExceptionally(error);
            else if (count == 0) answer.completeExceptionally(new IllegalStateException("연결되지 않은 서버입니다: " + server));
        });
        return answer;
    }

    /** @param error 없으면 null */
    void reply(Packet question, String data, Throwable error) {
        post(question.server(), new Packet(instance, settings.server(), question.topic(), error == null ? "ok" : "fail", question.id(), error == null ? data : String.valueOf(error.getMessage())));
    }

    private void receive(String text) {
        try {
            Packet packet = GSON.fromJson(text, Packet.class);
            if (packet == null || packet.topic() == null) return;
            // 맵은 내가 바꾼 것도 Redis에 적힌 순서대로 돌려받아야 함
            if (!instance.equals(packet.from()) || packet.topic().equals("#map")) handle(packet);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "다른 서버의 알림을 처리하지 못했습니다.", e);
        }
    }

    private void handle(Packet packet) {
        if (packet.kind().equals("ok") || packet.kind().equals("fail")) {
            CompletableFuture<String> answer = waiting.remove(packet.id());
            if (answer == null) return;
            if (packet.kind().equals("ok")) answer.completeAsync(packet::data); // 이어지는 코드가 알림을 받는 스레드를 막지 않게
            else answer.completeExceptionally(new IllegalStateException(packet.server() + " 서버: " + packet.data()));
            return;
        }
        Direct topic = topics.get(packet.topic());
        if (topic != null) topic.receive(packet);
        else if (packet.kind().equals("ask")) reply(packet, null, new IllegalStateException("이 통로를 연 플러그인이 없습니다: " + packet.topic()));
    }

    void topic(String name, Direct direct) { topics.put(name, direct); }

    private void builtin() {
        topic("#hello", packet -> worker.execute(() -> safely(() -> {
            announce();
            roster();
        })));
        topic("#bye", packet -> {
            Peer peer = peers.get(lower(packet.server()));
            if (peer != null && peer.instance().equals(packet.from())) gone(peer);
        });
        topic("#beat", packet -> {
            if (packet.server().equalsIgnoreCase(settings.server())) {
                long now = System.nanoTime();
                if (warnedTwin == 0 || now - warnedTwin > TimeUnit.MINUTES.toNanos(1)) {
                    warnedTwin = now;
                    plugin.getLogger().severe("다른 서버도 '" + settings.server() + "'라는 이름을 쓰고 있습니다. 서버마다 network.server를 다르게 적으세요.");
                }
                return;
            }
            Beat beat = GSON.fromJson(packet.data(), Beat.class);
            NetworkServer server = new NetworkServer(packet.server(), beat.group(), beat.players(), beat.max(), beat.open(), beat.tps(), Map.copyOf(beat.properties()));
            if (peers.put(lower(packet.server()), new Peer(packet.from(), server, System.nanoTime())) == null) event(new NetworkServerEventOf(server, true));
        });
        topic("#players", packet -> {
            Map<UUID, String> now = new LinkedHashMap<>();
            for (Who who : GSON.fromJson(packet.data(), Who[].class)) now.put(UUID.fromString(who.id()), who.name());
            players.values().forEach(player -> {
                if (player.server().equals(packet.server()) && !now.containsKey(player.id())) leaving.putIfAbsent(player.id(), new Leaving(player.server(), System.nanoTime()));
            });
            now.forEach((id, name) -> {
                NetworkPlayer known = players.get(id);
                // 옮긴 뒤 늦게 온 이전 서버의 목록이 새 서버를 덮지 않게 함
                if (known == null || known.server().equals(packet.server()) && !leaving.containsKey(id) || !known.server().equals(settings.server()) && !peers.containsKey(lower(known.server())))
                    join(new NetworkPlayer(id, name, packet.server()));
            });
        });
        topic("#join", packet -> {
            Who who = GSON.fromJson(packet.data(), Who.class);
            join(new NetworkPlayer(UUID.fromString(who.id()), who.name(), packet.server()));
        });
        topic("#quit", packet -> leaving.put(UUID.fromString(packet.data()), new Leaving(packet.server(), System.nanoTime())));
        topic("#map", packet -> {
            SharedMapImpl.Change change = GSON.fromJson(packet.data(), SharedMapImpl.Change.class);
            SharedMapImpl<?> map = maps.get(change.map());
            if (map != null) map.receive(change, instance.equals(packet.from()));
        });
        topic("#message", packet -> {
            Say say = GSON.fromJson(packet.data(), Say.class);
            Player player = Bukkit.getPlayer(UUID.fromString(say.player()));
            if (player != null) SnowText.of(say.text()).send(player);
            reply(packet, String.valueOf(player != null), null);
        });
        topic("#broadcast", packet -> {
            Say say = GSON.fromJson(packet.data(), Say.class);
            shout(say.text(), say.player());
        });
        topic("#command", packet -> {
            if (!settings.commands()) {
                plugin.getLogger().warning(packet.server() + " 서버가 보낸 명령어를 실행하지 않았습니다. 허용하려면 network.remote-commands를 켜세요: " + packet.data());
                reply(packet, "false", null);
                return;
            }
            plugin.getLogger().info(packet.server() + " 서버가 명령어를 실행합니다: " + packet.data());
            SnowScheduler.of(plugin).global().run(() -> {
                try {
                    reply(packet, String.valueOf(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), packet.data())), null);
                } catch (RuntimeException e) {
                    plugin.getLogger().log(Level.WARNING, "다른 서버가 보낸 명령어에서 오류가 났습니다: " + packet.data(), e);
                    reply(packet, null, e);
                }
            });
        });
    }

    // ---- 접속 ----
    /** 도착할 위치는 접속하기 전에 읽어 두어 다른 곳에 잠깐 나타나지 않게 함 */
    @EventHandler(priority = EventPriority.HIGH)
    public void onLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED || !up) return;
        String key = key("arrive:" + event.getUniqueId());
        try {
            Object found = redis.script("local v=redis.call('GET',KEYS[1]) redis.call('DEL',KEYS[1]) return v", List.of(key)).get(3, TimeUnit.SECONDS);
            if (found != null) arrivals.put(event.getUniqueId(), GSON.fromJson((String) found, Arrival.class));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, event.getName() + "이(가) 도착할 위치를 읽지 못했습니다.", e);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        NetworkPlayer joined = new NetworkPlayer(player.getUniqueId(), player.getName(), settings.server());
        join(joined);
        say(null, "#join", GSON.toJson(new Who(player.getUniqueId().toString(), player.getName())));
        Arrival arrival = arrivals.remove(player.getUniqueId());
        if (arrival == null) return;
        Player friend = arrival.friend() == null ? null : Bukkit.getPlayer(UUID.fromString(arrival.friend()));
        Location at = friend != null ? friend.getLocation() : arrival.to() == null ? null : arrival.to().toLocation();
        if (at != null) SnowScheduler.of(plugin).teleport(player, at);
        else plugin.getLogger().warning(player.getName() + "이(가) 도착할 곳이 이 서버에 없습니다: " + (arrival.to() == null ? "나간 플레이어" : arrival.to().world()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        leaving.put(id, new Leaving(settings.server(), System.nanoTime()));
        say(null, "#quit", id.toString());
        CompletableFuture<Boolean> move = moves.remove(id);
        if (move != null) move.complete(true);
    }

    @Override
    public CompletableFuture<Boolean> send(Player player, String server, NetworkLocation to, UUID friend) {
        if (server.equalsIgnoreCase(self().name())) {
            Player other = friend == null ? null : Bukkit.getPlayer(friend);
            Location at = other != null ? other.getLocation() : to == null ? null : to.toLocation();
            return at == null ? CompletableFuture.completedFuture(friend == null && to == null) : SnowScheduler.of(plugin).teleport(player, at);
        }
        if (settings == null ? to != null || friend != null : up && !peers.containsKey(lower(server))) return CompletableFuture.completedFuture(false);
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        CompletableFuture<?> ready = to == null && friend == null ? CompletableFuture.completedFuture(null)
                : redis.call("SET", key("arrive:" + player.getUniqueId()), GSON.toJson(new Arrival(to, friend == null ? null : friend.toString())), "PX", "30000");
        ready.whenComplete((ignored, error) -> {
            if (error != null) {
                result.completeExceptionally(error);
                return;
            }
            CompletableFuture<Boolean> old = moves.put(player.getUniqueId(), result);
            if (old != null) old.complete(false);
            result.completeOnTimeout(false, 10, TimeUnit.SECONDS).whenComplete((moved, failed) -> moves.remove(player.getUniqueId(), result));
            SnowScheduler.of(plugin).entity(player, () -> result.complete(false)).run(() -> connect(player, server));
        });
        return result;
    }

    /** Velocity와 BungeeCord가 모두 알아듣는 이동 요청 */
    private void connect(Player player, String server) {
        if (settings == null && !Bukkit.getMessenger().isOutgoingChannelRegistered(plugin, "BungeeCord")) Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, "BungeeCord");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF("Connect");
            out.writeUTF(server);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        player.sendPluginMessage(plugin, "BungeeCord", bytes.toByteArray());
    }

    // ---- 알림 ----
    @Override
    public CompletableFuture<Boolean> message(UUID id, String mini) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            SnowText.of(mini).send(player);
            return CompletableFuture.completedFuture(true);
        }
        String server = elsewhere(id);
        return server == null ? CompletableFuture.completedFuture(false) : ask(server, "#message", GSON.toJson(new Say(id.toString(), mini)), Duration.ofSeconds(5)).thenApply(Boolean::parseBoolean);
    }

    @Override
    public void broadcast(String mini, String permission) {
        shout(mini, permission);
        if (settings != null) say(null, "#broadcast", GSON.toJson(new Say(permission, mini)));
    }

    private static void shout(String mini, String permission) {
        SnowText text = SnowText.of(mini);
        text.send(Bukkit.getConsoleSender());
        for (Player player : Bukkit.getOnlinePlayers()) if (permission == null || player.hasPermission(permission)) text.send(player);
    }

    @Override
    public CompletableFuture<Boolean> command(String server, String line) {
        if (settings != null) return ask(server, "#command", line, Duration.ofSeconds(10)).thenApply(Boolean::parseBoolean);
        if (!server.equalsIgnoreCase("local")) return CompletableFuture.completedFuture(false);
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        SnowScheduler.of(plugin).global().run(() -> result.complete(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line)));
        return result;
    }

    // ---- 잠금 ----
    @Override
    public CompletableFuture<Optional<NetworkLock>> lock(String name, Duration hold) {
        if (hold.isNegative() || hold.isZero()) throw new IllegalArgumentException("잠금 시간은 0보다 길어야 합니다: " + hold);
        if (settings == null) {
            long now = System.currentTimeMillis();
            long until = now + hold.toMillis();
            boolean won = localLocks.compute(name, (key, old) -> old != null && old > now ? old : until) == until;
            return CompletableFuture.completedFuture(won ? Optional.of(new Lock(name, () -> localLocks.remove(name, until))) : Optional.empty());
        }
        String key = key("lock:" + name);
        String token = UUID.randomUUID().toString();
        return redis.call("SET", key, token, "NX", "PX", String.valueOf(Math.max(1, hold.toMillis()))).thenApply(answer -> answer == null ? Optional.empty()
                : Optional.of(new Lock(name, () -> redis.script(RELEASE, List.of(key), token))));
    }

    private record Lock(String name, Runnable release) implements NetworkLock {
        @Override
        public void close() { release.run(); }
    }

    @Override
    public void once(String name, Duration window, Runnable action) {
        lock("once:" + name, window).whenComplete((lock, error) -> {
            if (error != null) plugin.getLogger().log(Level.WARNING, "한 서버에서만 하는 작업을 실행하지 못했습니다: " + name, error);
            else if (lock.isPresent()) SnowScheduler.of(plugin).global().run(action);
        });
    }

    // ---- 통로와 맵 ----
    @Override
    @SuppressWarnings("unchecked")
    public <T> NetChannel<T> channel(Plugin owner, String name, Class<T> type) {
        String topic = topic(owner, name);
        ChannelImpl<?> found = channels.compute(topic, (key, old) -> old != null && old.owner == owner ? old : new ChannelImpl<>(this, owner, key, type));
        if (found.type != type) throw new IllegalStateException("통로 '" + name + "'은(는) 이미 " + found.type.getSimpleName() + "을(를) 주고받습니다.");
        topics.put(topic, found);
        return (NetChannel<T>) found;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> SharedMap<T> map(Plugin owner, String name, Class<T> type) {
        boolean[] made = {false};
        SharedMapImpl<?> found = maps.compute(topic(owner, name), (key, old) -> {
            if (old != null && old.owner == owner) return old;
            made[0] = true;
            return new SharedMapImpl<>(this, owner, key, type);
        });
        if (found.type != type) throw new IllegalStateException("맵 '" + name + "'에는 이미 " + found.type.getSimpleName() + "이(가) 들어 있습니다.");
        if (made[0]) found.load();
        return (SharedMap<T>) found;
    }

    private static String topic(Plugin owner, String name) {
        if (name.isBlank() || name.length() > 100) throw new IllegalArgumentException("이름은 1~100자로 적으세요: " + name);
        return owner.getName().toLowerCase(Locale.ROOT) + ":" + name.toLowerCase(Locale.ROOT);
    }

    /** 점검용: 연결의 왕복 시간(밀리초) */
    public double ping() throws Exception {
        long start = System.nanoTime();
        redis.call("PING").get(5, TimeUnit.SECONDS);
        return (System.nanoTime() - start) / 1e6;
    }

    /** 이 서버의 접속자를 알리는 데 쓰는, 연결된 다른 서버의 이름 */
    public Set<String> names() { return Set.copyOf(peers.values().stream().map(peer -> peer.server().name()).toList()); }
}
