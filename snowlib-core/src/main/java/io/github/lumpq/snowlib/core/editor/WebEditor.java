package io.github.lumpq.snowlib.core.editor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.ToNumberPolicy;
import com.google.gson.reflect.TypeToken;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.ContentImpl;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * 브라우저에서 content 폴더를 고치는 편집기.
 *
 * <p>액션에는 콘솔 명령도 적을 수 있어 편집 권한은 관리자 권한과 같음. 그래서 명령을 실행했을 때만 열고, 기본으로 이 컴퓨터에서만 접속되며,
 * 주소에 든 임의의 열쇠가 있어야 내용을 읽거나 고칠 수 있음. 열쇠는 주소의 # 뒤에 있어 서버 기록이나 다른 사이트에 전달되지 않음.
 */
public final class WebEditor {
    private static final long IDLE = TimeUnit.MINUTES.toMillis(30);
    private static final int MAX_BODY = 2 * 1024 * 1024;
    private static final Map<String, String> ASSETS = Map.of("/", "index.html", "/app.js", "app.js", "/style.css", "style.css");
    private static final Map<String, String> TYPES = Map.of("html", "text/html; charset=utf-8", "js", "text/javascript; charset=utf-8", "css", "text/css; charset=utf-8");

    /** 사용자에게 그대로 보여 줄 오류 */
    private static final class Problem extends Exception {
        final int status;

        Problem(int status, String message) {
            super(message, null, false, false);
            this.status = status;
        }
    }

    private final Plugin plugin;
    private final Gson gson = new GsonBuilder().setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE).disableHtmlEscaping().create();
    private SnowConfig config;
    private HttpServer server;
    private ExecutorService executor;
    private byte[] token;
    private volatile long used;

    public WebEditor(Plugin plugin) {
        this.plugin = plugin;
    }

    public static SnowConfig defaults(SnowConfig config) {
        return config
                .defaults("editor.enabled", true, "/snowlib editor로 웹 편집기를 열 수 있는지 여부")
                .defaults("editor.bind", "127.0.0.1", "127.0.0.1이면 서버가 있는 컴퓨터에서만 접속됨. 다른 컴퓨터에서 쓰려면 0.0.0.0",
                        "편집기로 콘솔 명령도 실행시킬 수 있고 HTTP는 암호화되지 않으므로, 밖에서 쓸 때는 SSH 터널이나 HTTPS 프록시를 권장")
                .defaults("editor.port", 8164)
                .defaults("editor.public-url", "", "명령어가 알려 줄 주소 (예: https://edit.example.com). 비우면 bind와 port를 사용");
    }

    public void configure(SnowConfig target) { config = target; }

    // ---- 열고 닫기 ----
    /**
     * 새 열쇠로 편집기를 염. 이전 주소는 쓸 수 없게 됨.
     *
     * @return 브라우저에서 열 주소
     */
    public synchronized String open() throws IOException {
        if (!config.getBoolean("editor.enabled", true)) throw new IOException("config.yml에서 editor.enabled가 꺼져 있습니다.");
        stop();
        String bind = config.getString("editor.bind", "127.0.0.1");
        int port = config.getInt("editor.port", 8164);
        byte[] random = new byte[24];
        new SecureRandom().nextBytes(random);
        String key = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        HttpServer created = HttpServer.create(new InetSocketAddress(bind, port), 0);
        token = key.getBytes(StandardCharsets.US_ASCII);
        used = System.currentTimeMillis();
        executor = Executors.newFixedThreadPool(4, task -> {
            Thread thread = new Thread(task, "SnowLibrary 편집기");
            thread.setDaemon(true);
            return thread;
        });
        created.setExecutor(executor);
        created.createContext("/", this::handle);
        created.start();
        server = created;
        SnowScheduler.of(plugin).async().runTimer(1200, 1200, task -> {
            if (server != created) task.cancel();
            else if (System.currentTimeMillis() - used > IDLE) {
                task.cancel();
                stop();
                plugin.getLogger().info("30분 동안 쓰지 않아 웹 편집기를 닫았습니다.");
            }
        });
        String base = config.getString("editor.public-url", "");
        if (base.isBlank()) base = "http://" + (bind.equals("0.0.0.0") ? "서버주소" : bind) + ":" + created.getAddress().getPort();
        return base.replaceFirst("/$", "") + "/#" + key;
    }

    public synchronized boolean stop() {
        if (server == null) return false;
        server.stop(0);
        executor.shutdown();
        server = null;
        token = null;
        return true;
    }

    // ---- 요청 ----
    private void handle(HttpExchange exchange) {
        try (exchange) {
            try {
                route(exchange);
            } catch (Problem e) {
                send(exchange, e.status, "application/json", gson.toJson(Map.of("error", e.getMessage())).getBytes(StandardCharsets.UTF_8));
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "웹 편집기 요청 처리 오류", e);
                send(exchange, 500, "application/json", gson.toJson(Map.of("error", "처리하지 못했습니다: " + e.getMessage())).getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
            // 브라우저가 연결을 끊음
        }
    }

    private void route(HttpExchange exchange) throws IOException, Problem {
        String path = exchange.getRequestURI().getPath();
        boolean post = exchange.getRequestMethod().equals("POST");
        if (!post && !exchange.getRequestMethod().equals("GET")) throw new Problem(405, "지원하지 않는 요청입니다.");
        String asset = post ? null : ASSETS.get(path);
        if (asset != null) {
            send(exchange, 200, TYPES.get(asset.substring(asset.lastIndexOf('.') + 1)), resource("editor/" + asset));
            return;
        }
        byte[] expected = token;
        String given = exchange.getRequestHeaders().getFirst("X-Snow-Token");
        if (expected == null || given == null || !MessageDigest.isEqual(expected, given.getBytes(StandardCharsets.UTF_8))) {
            throw new Problem(401, "주소가 만료되었습니다. 게임이나 콘솔에서 /snowlib editor를 다시 실행하세요.");
        }
        used = System.currentTimeMillis();
        if (path.equals("/api/texture")) {
            send(exchange, 200, "image/png", texture(query(exchange, "id")));
            return;
        }
        Object result = switch ((post ? "POST " : "GET ") + path) {
            case "GET /api/state" -> state(List.of());
            case "GET /api/yaml" -> Map.of("yaml", yaml(query(exchange, "kind"), query(exchange, "name")));
            case "POST /api/entry" -> state(save(body(exchange)));
            case "GET /api/files" -> files();
            case "GET /api/file" -> Map.of("text", Files.readString(file(query(exchange, "path"), true)));
            case "POST /api/file" -> state(write(body(exchange)));
            default -> throw new Problem(404, "없는 주소입니다.");
        };
        send(exchange, 200, "application/json", gson.toJson(result).getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] data) throws IOException {
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", type);
        headers.set("Cache-Control", "no-store");
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("Content-Security-Policy", "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' blob:; connect-src 'self'; form-action 'none'; base-uri 'none'");
        exchange.sendResponseHeaders(status, data.length == 0 ? -1 : data.length);
        exchange.getResponseBody().write(data);
    }

    private byte[] resource(String name) throws IOException {
        try (InputStream in = plugin.getResource(name)) {
            if (in == null) throw new IOException("플러그인에 " + name + "이(가) 없습니다.");
            return in.readAllBytes();
        }
    }

    private JsonObject body(HttpExchange exchange) throws IOException, Problem {
        byte[] data = exchange.getRequestBody().readNBytes(MAX_BODY + 1);
        if (data.length > MAX_BODY) throw new Problem(413, "내용이 너무 큽니다.");
        try {
            return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new Problem(400, "요청을 읽을 수 없습니다.");
        }
    }

    private static String query(HttpExchange exchange, String key) throws Problem {
        String query = exchange.getRequestURI().getRawQuery();
        if (query != null) {
            for (String part : query.split("&")) {
                if (part.startsWith(key + "=")) return URLDecoder.decode(part.substring(key.length() + 1), StandardCharsets.UTF_8);
            }
        }
        throw new Problem(400, key + "이(가) 필요합니다.");
    }

    // ---- 읽기 ----
    private Map<String, Object> state(List<String> problems) throws IOException {
        ContentImpl content = SnowImpl.get().content();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kinds", content.export());
        result.put("problems", problems);
        result.put("ids", content.ids());
        result.put("materials", Arrays.stream(Material.values()).filter(material -> !material.name().startsWith("LEGACY_") && material.isItem())
                .map(material -> material.getKey().getKey()).sorted().toList());
        result.put("textures", textures("items"));
        result.put("guiTextures", textures("gui"));
        return result;
    }

    private static List<String> textures(String kind) throws IOException {
        Path root = SnowImpl.get().pack().folder(kind);
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> stream = Files.walk(root)) {
            return stream.filter(Files::isRegularFile).map(file -> root.relativize(file).toString().replace('\\', '/'))
                    .filter(name -> name.matches("(?i).*\\.(png|json|bbmodel)")).map(name -> name.substring(0, name.lastIndexOf('.')).toLowerCase(Locale.ROOT))
                    .distinct().sorted().toList();
        }
    }

    /** items나 gui 폴더의 PNG. 모델에는 미리 볼 이미지가 없음 */
    private static byte[] texture(String id) throws IOException, Problem {
        int colon = id.indexOf(':');
        String kind = colon < 0 ? "items" : id.substring(0, colon);
        if (!kind.equals("items") && !kind.equals("gui")) throw new Problem(400, "없는 종류입니다.");
        Path root = SnowImpl.get().pack().folder(kind).toAbsolutePath().normalize();
        Path file = root.resolve(id.substring(colon + 1) + ".png").normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file) || Files.size(file) > MAX_BODY) throw new Problem(404, "이미지가 없습니다.");
        return Files.readAllBytes(file);
    }

    private static String yaml(String kind, String name) throws IOException, Problem {
        Map<String, Object> entries = SnowImpl.get().content().export().get(kind);
        if (entries == null || !entries.containsKey(name)) throw new Problem(404, "없는 항목입니다.");
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setAllowUnicode(true);
        options.setWidth(200);
        return new Yaml(options).dump(entries.get(name));
    }

    // ---- 쓰기 ----
    /** data나 yaml로 항목을 바꿈. 둘 다 없으면 지움. from이 있으면 그 이름에서 바꾼 것 */
    private List<String> save(JsonObject request) throws IOException, Problem {
        ContentImpl.Kind kind = kind(text(request, "kind"));
        String name = text(request, "name");
        if (!name.matches("[A-Za-z0-9_./-]+")) throw new Problem(400, "이름에는 영문, 숫자, _ . - / 만 쓸 수 있습니다.");
        Map<String, Object> data = request.has("yaml") ? parse(text(request, "yaml"))
                : request.has("data") ? gson.fromJson(request.get("data"), new TypeToken<Map<String, Object>>() {}.getType()) : null;
        if (data != null && data.isEmpty()) throw new Problem(400, "내용이 비어 있습니다.");
        String from = request.has("from") ? text(request, "from") : name;
        return onServer(() -> {
            ContentImpl content = SnowImpl.get().content();
            if (!from.equals(name) && data != null) content.edit(kind, from, section -> false);
            return content.edit(kind, name, section -> {
                if (data == null) return false;
                section.getKeys(false).forEach(key -> section.set(key, null));
                data.forEach((key, value) -> put(section, key, value));
                return true;
            });
        });
    }

    private static void put(ConfigurationSection section, String key, Object value) {
        if (value instanceof Map<?, ?> map) section.createSection(key, map);
        else section.set(key, value);
    }

    private static Map<String, Object> parse(String text) throws Problem {
        try {
            Object root = new Yaml(new SafeConstructor(new LoaderOptions())).load(text);
            if (!(root instanceof Map<?, ?> map)) throw new Problem(400, "'이름: 값' 형식으로 적으세요.");
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, value) -> result.put(String.valueOf(key), value));
            return result;
        } catch (RuntimeException e) {
            throw new Problem(400, "YAML 문법 오류: " + e.getMessage());
        }
    }

    private Map<String, Object> files() throws IOException {
        Path root = root();
        try (Stream<Path> stream = Files.walk(root)) {
            return Map.of("files", stream.filter(file -> Files.isRegularFile(file) && file.toString().endsWith(".yml"))
                    .map(file -> root.relativize(file).toString().replace('\\', '/')).sorted().toList());
        }
    }

    /** 다른 곳에서 먼저 고친 파일을 덮어쓰지 않도록 before가 지금 내용과 같을 때만 저장함 */
    private List<String> write(JsonObject request) throws IOException, Problem {
        Path file = file(text(request, "path"), false);
        String text = text(request, "text");
        parseFile(text);
        String now = Files.exists(file) ? Files.readString(file) : "";
        if (!now.equals(text(request, "before"))) throw new Problem(409, "그 사이 파일이 바뀌었습니다. 다시 불러온 뒤 고치세요.");
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "edit", ".tmp");
        Files.writeString(temporary, text);
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        return onServer(() -> SnowImpl.get().content().reload());
    }

    private static void parseFile(String text) throws Problem {
        if (!text.isBlank()) parse(text);
    }

    private Path root() { return plugin.getDataFolder().toPath().resolve("content").toAbsolutePath().normalize(); }

    /** content 폴더의 종류별 폴더 안에 있는 yml만 허용함 */
    private Path file(String name, boolean exists) throws Problem {
        Path root = root();
        Path file;
        try {
            file = root.resolve(name).normalize();
        } catch (InvalidPathException e) {
            throw new Problem(400, "잘못된 경로입니다.");
        }
        if (!file.startsWith(root) || root.relativize(file).getNameCount() < 2 || !name.matches("[A-Za-z0-9_./-]+\\.yml")) throw new Problem(400, "잘못된 경로입니다.");
        kind(root.relativize(file).getName(0).toString());
        if (exists && !Files.isRegularFile(file)) throw new Problem(404, "없는 파일입니다.");
        return file;
    }

    private static ContentImpl.Kind kind(String name) throws Problem {
        for (ContentImpl.Kind kind : ContentImpl.Kind.values()) if (kind.name().equalsIgnoreCase(name)) return kind;
        throw new Problem(400, "없는 종류: " + name);
    }

    private static String text(JsonObject request, String key) throws Problem {
        if (!request.has(key) || !request.get(key).isJsonPrimitive()) throw new Problem(400, key + "이(가) 필요합니다.");
        return request.get(key).getAsString();
    }

    @FunctionalInterface
    private interface Work {
        List<String> run() throws IOException;
    }

    /** 게임에 영향을 주는 일은 서버 스레드에서 처리함 */
    private List<String> onServer(Work work) throws Problem {
        CompletableFuture<List<String>> result = new CompletableFuture<>();
        SnowScheduler.of(plugin).global().run(() -> {
            try {
                result.complete(work.run());
            } catch (IOException | RuntimeException e) {
                result.completeExceptionally(e);
            }
        });
        try {
            return result.get(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Problem(500, "중단되었습니다.");
        } catch (ExecutionException e) {
            throw new Problem(400, e.getCause().getMessage() == null ? e.getCause().toString() : e.getCause().getMessage());
        } catch (TimeoutException e) {
            throw new Problem(504, "서버가 응답하지 않습니다.");
        }
    }
}
