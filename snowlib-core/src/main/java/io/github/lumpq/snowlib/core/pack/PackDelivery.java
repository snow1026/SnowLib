package io.github.lumpq.snowlib.core.pack;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.pack.PackResult;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.hook.Bedrock;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.regex.Pattern;

/** 완성된 팩을 플레이어에게 보냄. 내장 HTTP 서버는 현재 팩과 직전 팩만 제공함 */
public final class PackDelivery implements Listener {
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("snowlib:pack".getBytes(StandardCharsets.UTF_8));
    private static final Pattern HOST = Pattern.compile("[A-Za-z0-9._-]+|[0-9A-Fa-f:.]+");

    private record Settings(boolean enabled, boolean http, boolean game, String bind, int port, String base, String url,
                            boolean required, String prompt, boolean resend) {}

    private final Plugin plugin;
    private final Map<String, byte[]> served = new LinkedHashMap<>();
    private final AtomicBoolean failureLogged = new AtomicBoolean();
    private final Set<UUID> applied = ConcurrentHashMap.newKeySet(); // 최신 팩까지 적용한 플레이어
    private volatile Settings settings = new Settings(false, false, false, "", 0, "", "", false, "", false);
    private volatile String sha1;
    private HttpServer server;
    private ExecutorService workers;
    private boolean gamePort; // HTTP 서버 대신 게임 포트로 보내는 중
    private String serverError;

    PackDelivery(Plugin plugin) {
        this.plugin = plugin;
    }

    /** 설정을 다시 읽음. 주소나 포트가 바뀌었으면 HTTP 서버를 다시 엶 */
    synchronized void configure(SnowConfig config, boolean packEnabled) {
        Settings old = settings;
        settings = new Settings(
                packEnabled && config.getBoolean("pack.delivery.enabled", true),
                !config.getString("pack.delivery.mode", "http").equalsIgnoreCase("external"),
                config.getString("pack.delivery.mode", "http").equalsIgnoreCase("game"),
                config.getString("pack.delivery.bind", "0.0.0.0"),
                config.getInt("pack.delivery.port", 8163),
                config.getString("pack.delivery.public-url", "").trim().replaceFirst("/+$", ""),
                config.getString("pack.delivery.url", "").trim(),
                config.getBoolean("pack.delivery.required", false),
                config.getString("pack.delivery.prompt", ""),
                config.getBoolean("pack.delivery.resend-on-build", true));
        boolean moved = !old.bind().equals(settings.bind()) || old.port() != settings.port() || old.game() != settings.game();
        if (moved || !settings.enabled() || !settings.http()) stop();
        if (sha1 != null) start();
    }

    /** 새 빌드 결과를 배포함. 보낼 내용이 없으면 file은 null */
    void publish(PackResult.PackFile file, byte[] data) {
        boolean changed;
        synchronized (this) {
            String next = file == null ? null : file.sha1();
            changed = next != null && !next.equals(sha1);
            sha1 = next;
            if (changed) applied.clear();
            failureLogged.set(false);
            if (next == null) {
                served.clear();
                stop();
                return;
            }
            served.remove(next);
            served.put(next, data);
            while (served.size() > 2) served.remove(served.keySet().iterator().next()); // 받는 중인 플레이어를 위해 직전 팩은 유지
            start();
        }
        Settings now = settings;
        // external은 새 파일을 아직 올리지 않았으므로 다시 보내지 않음
        if (changed && now.enabled() && now.http() && now.resend()) {
            SnowScheduler.of(plugin).global().run(() -> Bukkit.getOnlinePlayers().forEach(this::send));
        }
    }

    boolean send(Player player) {
        Settings now = settings;
        String hash = sha1;
        if (hash == null || problem(player) != null) return false;
        String url = url(player, hash);
        String prompt = SnowImpl.get().text(now.prompt()).legacy(player);
        byte[] bytes = HexFormat.of().parseHex(hash);
        applied.remove(player.getUniqueId()); // 새 팩이 적용될 때까지는 글자가 어긋날 수 있음
        SnowScheduler.of(plugin).runOwned(player, () -> player.addResourcePack(PACK_ID, url, bytes, prompt, now.required()));
        return true;
    }

    /** 직접 배포하지 않으면 알 수 없으므로 적용한 것으로 봄 */
    boolean applied(Player player) { return !settings.enabled() || applied.contains(player.getUniqueId()); }

    /** 보낼 수 없는 이유. 보낼 수 있으면 null */
    synchronized String problem(Player player) {
        Settings now = settings;
        if (sha1 == null) return "보낼 리소스팩이 없습니다. 먼저 /snowlib pack build를 실행하세요.";
        if (!now.http()) {
            return isHttp(now.url()) ? null : "config.yml의 pack.delivery.url에 zip을 올린 http(s) 주소를 적으세요.";
        }
        if (!now.enabled()) return "config.yml에서 pack.delivery.enabled가 꺼져 있습니다.";
        if (!open()) return "HTTP 서버를 열지 못했습니다: " + serverError;
        if (!now.base().isEmpty()) return isHttp(now.base()) ? null : "pack.delivery.public-url은 http:// 또는 https://로 시작해야 합니다.";
        return player == null || host(player) != null ? null : "플레이어가 접속할 주소를 알 수 없습니다. config.yml의 pack.delivery.public-url을 설정하세요.";
    }

    /** 방화벽과 관계없이 HTTP 서버 자체가 파일을 제공하는지 확인함 */
    String check() throws IOException {
        Settings now = settings;
        String hash = sha1;
        if (hash == null || !now.enabled() || !now.http()) return null;
        synchronized (this) {
            if (!open()) throw new IOException("HTTP 서버를 열지 못했습니다: " + serverError);
        }
        String bind = gamePort ? Bukkit.getIp() : now.bind();
        String host = bind.equals("0.0.0.0") || bind.isEmpty() ? "127.0.0.1" : bind;
        URI uri = URI.create("http://" + (host.contains(":") ? "[" + host + "]" : host) + ":" + (gamePort ? Bukkit.getPort() : now.port()) + "/" + hash + ".zip");
        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setRequestMethod("HEAD");
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(3000);
        try {
            if (connection.getResponseCode() != 200) throw new IOException("HTTP " + connection.getResponseCode() + ": " + uri);
        } finally {
            connection.disconnect();
        }
        return uri.toString();
    }

    private boolean open() { return server != null || gamePort; }

    synchronized void stop() {
        if (gamePort) SnowImpl.get().adapter().serveOnGamePort(null);
        gamePort = false;
        if (!open()) return;
        server.stop(0);
        workers.shutdownNow();
        server = null;
        workers = null;
    }

    // ---- 이벤트 ----
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!settings.enabled() || sha1 == null || Bedrock.is(event.getPlayer()) || send(event.getPlayer())) return; // Bedrock은 Java의 팩을 쓸 수 없음
        if (failureLogged.compareAndSet(false, true)) plugin.getLogger().warning("리소스팩을 보내지 못했습니다. " + problem(event.getPlayer()));
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        if (!PACK_ID.equals(event.getID())) return;
        Player player = event.getPlayer();
        if (event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) applied.add(player.getUniqueId());
        switch (event.getStatus()) {
            case DECLINED -> { // 클라이언트가 스스로 끊지 않는 경우도 있어 서버에서 확인
                if (settings.required()) {
                    SnowScheduler.of(plugin).entity(player).run(() -> player.kickPlayer("서버 리소스팩을 적용해야 접속할 수 있습니다."));
                }
            }
            case FAILED_DOWNLOAD, INVALID_URL -> {
                String hash = sha1;
                if (hash != null && failureLogged.compareAndSet(false, true)) {
                    plugin.getLogger().warning(player.getName() + "이(가) 리소스팩을 내려받지 못했습니다: " + url(player, hash)
                            + " - 이 주소가 외부에서 열리는지, 파일이 최신 빌드인지 확인하세요.");
                }
            }
            default -> { }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { applied.remove(event.getPlayer().getUniqueId()); }

    // ---- 주소 ----
    private String url(Player player, String hash) {
        Settings now = settings;
        if (!now.http()) return now.url();
        String base = now.base().isEmpty() ? "http://" + host(player) + ":" + (gamePort ? SnowImpl.get().adapter().virtualPort(player) : now.port()) : now.base();
        return base + "/" + hash + ".zip";
    }

    /** 플레이어가 서버에 접속할 때 쓴 주소. 알 수 없으면 server.properties의 server-ip */
    private String host(Player player) {
        String host = SnowImpl.get().adapter().virtualHost(player);
        if (host != null) {
            int end = host.indexOf('\0'); // 일부 모드 클라이언트가 뒤에 정보를 덧붙임
            if (end >= 0) host = host.substring(0, end);
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        }
        if (host == null || !HOST.matcher(host).matches()) host = Bukkit.getIp();
        if (host.isEmpty() || host.equals("0.0.0.0") || !HOST.matcher(host).matches()) return null;
        return host.contains(":") ? "[" + host + "]" : host;
    }

    private static boolean isHttp(String url) {
        try {
            URI uri = URI.create(url);
            return uri.getHost() != null && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // ---- HTTP ----
    private void start() {
        Settings now = settings;
        if (open() || !now.enabled() || !now.http()) return;
        if (now.game()) {
            gamePort = SnowImpl.get().adapter().serveOnGamePort(this::find);
            if (gamePort) {
                serverError = null;
                plugin.getLogger().info("리소스팩을 게임 포트로 보냅니다. 다른 포트를 열지 않아도 됩니다.");
                return;
            }
            plugin.getLogger().warning("이 서버에서는 게임 포트로 리소스팩을 보낼 수 없어 " + now.port() + " 포트의 HTTP 서버를 엽니다.");
        }
        try {
            HttpServer created = HttpServer.create(new InetSocketAddress(now.bind(), now.port()), 0);
            ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor(); // 느린 연결이 다른 플레이어를 막지 않음
            created.createContext("/", this::handle);
            created.setExecutor(pool);
            created.start();
            server = created;
            workers = pool;
            serverError = null;
            plugin.getLogger().info("리소스팩 HTTP 서버를 열었습니다: " + now.bind() + ":" + now.port());
        } catch (IOException | RuntimeException e) {
            serverError = e.getMessage();
            plugin.getLogger().log(Level.SEVERE, "리소스팩 HTTP 서버를 열 수 없습니다 (" + now.bind() + ":" + now.port()
                    + "). config.yml의 pack.delivery.port를 확인하세요.", e);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String method = exchange.getRequestMethod();
            boolean head = method.equals("HEAD");
            byte[] data = head || method.equals("GET") ? find(exchange.getRequestURI().getPath()) : null;
            if (data == null) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "application/zip");
            if (head) exchange.getResponseHeaders().set("Content-Length", String.valueOf(data.length));
            exchange.sendResponseHeaders(200, head ? -1 : data.length);
            if (!head) exchange.getResponseBody().write(data);
        }
    }

    private synchronized byte[] find(String path) {
        return path != null && path.startsWith("/") && path.endsWith(".zip") ? served.get(path.substring(1, path.length() - 4)) : null;
    }
}
