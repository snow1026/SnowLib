package io.github.lumpq.snowlib.core.pack;

import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.pack.GuiTexture;
import io.github.lumpq.snowlib.pack.ItemTexture;
import io.github.lumpq.snowlib.pack.PackResult;
import io.github.lumpq.snowlib.pack.SnowPack;
import io.github.lumpq.snowlib.pack.TextureSource;
import io.github.lumpq.snowlib.pack.engine.AssetId;
import io.github.lumpq.snowlib.pack.engine.AssetLoader;
import io.github.lumpq.snowlib.pack.engine.Glyph;
import io.github.lumpq.snowlib.pack.engine.IdLock;
import io.github.lumpq.snowlib.pack.engine.PackCompiler;
import io.github.lumpq.snowlib.pack.engine.PackInput;
import io.github.lumpq.snowlib.pack.engine.PackReport;
import io.github.lumpq.snowlib.pack.engine.PackTarget;
import io.github.lumpq.snowlib.pack.engine.PackZip;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

public final class SnowPackImpl implements SnowPack {
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("snowlib:pack".getBytes(StandardCharsets.UTF_8));
    private static final int LOGGED_WARNINGS = 10;

    /** 빌드할 때 원본을 읽어 input에 넣는 등록 항목 */
    private record Entry(Plugin owner, BiConsumer<AssetLoader, AssetId> load) {}

    private final Plugin plugin;
    private final Map<AssetId, Entry> items = new ConcurrentHashMap<>();
    private final Map<AssetId, Entry> guis = new ConcurrentHashMap<>();
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private SnowConfig config;
    private volatile IdLock ids;
    private volatile PackResult last;
    private volatile Map<AssetId, Glyph> glyphs = Map.of();
    private volatile Set<AssetId> builtItems = Set.of();
    private final Object buildLock = new Object(); // 빌드 중에도 메인 스레드가 lock()을 쓸 수 있게 따로 둠

    public SnowPackImpl(Plugin plugin) {
        this.plugin = plugin;
    }

    /** 설정을 읽고 폴더를 준비한 뒤, 다른 플러그인이 모두 켜진 첫 틱에 빌드함 */
    public void start() {
        config = SnowConfig.of(plugin, "config.yml")
                .defaults("pack.enabled", true, "리소스팩 자동 생성 기능")
                .defaults("pack.namespace", "snowlib", "아래 폴더의 텍스처 ID 앞에 붙는 이름")
                .defaults("pack.description", "SnowLibrary Server Pack")
                .defaults("pack.paths.items", "pack/items", "PNG 또는 모델 JSON을 넣는 폴더 (이 폴더 기준 경로가 ID가 됨)")
                .defaults("pack.paths.gui", "pack/gui", "GUI 배경 PNG를 넣는 폴더")
                .defaults("pack.paths.raw", "pack/raw", "assets 폴더를 가공 없이 그대로 포함할 폴더")
                .defaults("pack.build.on-start", true)
                .defaults("pack.build.on-reload", true, "/snowlib reload 때 다시 빌드")
                .defaults("pack.build.target", "server", "server 또는 버전 목록 (예: [\"1.21.4\", \"26.4\"])")
                .defaults("pack.delivery.url", "", "빌드한 zip을 올려 둔 주소. /snowlib pack send가 사용")
                .defaults("pack.delivery.required", false, "true면 팩을 거절한 플레이어의 접속을 끊음")
                .defaults("pack.delivery.prompt", "<yellow>서버 리소스팩을 적용해 주세요")
                .onReload(() -> {
                    prepareFolders();
                    if (enabled() && config.getBoolean("pack.build.on-reload", true)) buildAndLog();
                })
                .load();
        prepareFolders();
        if (enabled() && config.getBoolean("pack.build.on-start", true)) {
            SnowScheduler.of(plugin).global().run(this::buildAndLog);
        }
    }

    public void release(Plugin owner) {
        items.values().removeIf(entry -> entry.owner() == owner);
        guis.values().removeIf(entry -> entry.owner() == owner);
    }

    // ---- API ----
    @Override
    public boolean enabled() { return config != null && config.getBoolean("pack.enabled", true); }

    @Override
    public Optional<PackResult> last() { return Optional.ofNullable(last); }

    @Override
    public String resolveId(String id) { return parse(id).toString(); }

    @Override
    public String registerItem(Plugin owner, String name, TextureSource source, Boolean handheld, List<Material> materials) {
        List<String> bases = materials == null ? null
                : materials.stream().map(material -> material.getKey().getKey()).toList();
        return register(items, owner, name, (loader, id) ->
                loader.item(source::read, source.path(), id.namespace(), id.path(), handheld, bases));
    }

    @Override
    public String registerGui(Plugin owner, String name, TextureSource source, Integer x, Integer y) {
        if (!source.path().toLowerCase(Locale.ROOT).endsWith(".png")) {
            throw new IllegalArgumentException("GUI에는 PNG만 사용할 수 있습니다: " + source.path());
        }
        return register(guis, owner, name, (loader, id) ->
                loader.gui(source::read, source.path(), id.namespace(), id.path(), x, y));
    }

    @Override
    public CompletableFuture<PackResult> build() {
        CompletableFuture<PackResult> future = new CompletableFuture<>();
        if (!enabled()) {
            future.completeExceptionally(new IllegalStateException("config.yml에서 pack.enabled가 꺼져 있습니다."));
            return future;
        }
        SnowScheduler.of(plugin).async().run(() -> {
            try {
                future.complete(buildNow());
            } catch (Throwable e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    @Override
    public boolean send(Player player) {
        String url = url();
        PackResult.PackFile file = serverFile();
        if (url == null || file == null) return false;
        String prompt = SnowImpl.get().text(config.getString("pack.delivery.prompt", "")).legacy(player);
        byte[] hash = HexFormat.of().parseHex(file.sha1());
        boolean required = config.getBoolean("pack.delivery.required", false);
        SnowScheduler.of(plugin).runOwned(player, () -> player.addResourcePack(PACK_ID, url, hash, prompt, required));
        return true;
    }

    // ---- 아이템과 GUI가 사용 ----
    public void apply(ItemMeta meta, ItemTexture texture) {
        AssetId id = AssetId.parse(texture.id(), namespace());
        checkKnown(id, !builtItems.contains(id));
        SnowImpl.get().bridge().items().model(meta, new NamespacedKey(id.namespace(), id.path()), () -> lock().item(id));
    }

    /** 제목 앞에 붙일 MiniMessage. 아직 팩에 없으면 빈 문자열 */
    public String titlePrefix(GuiTexture texture) {
        AssetId id = AssetId.parse(texture.id(), namespace());
        Glyph glyph = glyphs.get(id);
        checkKnown(id, glyph == null);
        return glyph == null ? "" : "<white>" + glyph.text() + "</white>"; // 흰색이어야 원본 색 그대로 보임
    }

    /** 명령어 안내용: 올바른 URL이 없으면 null */
    public String url() {
        String url = config == null ? "" : config.getString("pack.delivery.url", "").trim();
        try {
            String scheme = URI.create(url).getScheme();
            return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme) ? url : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ---- 빌드 ----
    public void buildAndLog() {
        build().whenComplete((result, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "리소스팩 빌드 실패. 기존 파일을 유지합니다.", error);
                return;
            }
            if (result.files().isEmpty() && result.warnings().isEmpty()) return; // 기능을 쓰지 않는 서버
            plugin.getLogger().info("리소스팩 빌드 완료: 아이템 " + result.items() + "개, GUI " + result.guis() + "개");
            result.warnings().stream().limit(LOGGED_WARNINGS).forEach(plugin.getLogger()::warning);
            if (result.warnings().size() > LOGGED_WARNINGS) {
                plugin.getLogger().warning("그 외 경고 " + (result.warnings().size() - LOGGED_WARNINGS) + "개는 pack/output/report.txt에 있습니다.");
            }
        });
    }

    private PackResult buildNow() throws IOException {
        synchronized (buildLock) {
            return buildLocked();
        }
    }

    private PackResult buildLocked() throws IOException {
        PackReport report = new PackReport();
        PackInput input = new PackInput(report);
        AssetLoader loader = new AssetLoader(input);
        loader.items(folder("items"), namespace());
        loader.guis(folder("gui"), namespace());
        loader.raw(folder("raw"));
        items.forEach((id, entry) -> entry.load().accept(loader, id));
        guis.forEach((id, entry) -> entry.load().accept(loader, id));

        Path output = plugin.getDataFolder().toPath().resolve("pack/output");
        List<PackResult.PackFile> files = new ArrayList<>();
        Map<AssetId, Glyph> newGlyphs = Map.of();
        if (!input.isEmpty()) {
            PackCompiler compiler = new PackCompiler(input, lock(), config.getString("pack.description", ""), SnowPackImpl::isPlainItem);
            Map<Path, byte[]> zips = new LinkedHashMap<>();
            for (PackTarget target : targets()) {
                PackCompiler.Output compiled = compiler.compile(target);
                byte[] zip = PackZip.zip(compiled.files());
                Path path = output.resolve("SnowPack-" + target.version() + ".zip");
                zips.put(path, zip);
                files.add(new PackResult.PackFile(target.version().toString(), path, PackZip.sha1(zip), zip.length));
                newGlyphs = compiled.glyphs();
            }
            lock().save(); // 번호를 먼저 고정해야 새 팩과 어긋나지 않음
            for (var zip : zips.entrySet()) PackZip.replace(zip.getKey(), zip.getValue());
        }
        List<String> warnings = report.warnings();
        PackZip.replace(output.resolve("report.txt"), (warnings.isEmpty() ? "문제가 없습니다.\n"
                : String.join("\n", warnings) + "\n").getBytes(StandardCharsets.UTF_8));

        Set<AssetId> built = new HashSet<>();
        input.items().values().stream().filter(item -> !item.textureOnly()).forEach(item -> built.add(item.id()));
        PackResult result = new PackResult(Instant.now(), List.copyOf(files), built.size(), newGlyphs.size(), warnings);
        builtItems = Set.copyOf(built);
        glyphs = Map.copyOf(newGlyphs);
        last = result;
        warned.clear();
        return result;
    }

    private List<PackTarget> targets() {
        List<String> names = config.getStringList("pack.build.target");
        if (names.isEmpty()) {
            String name = config.getString("pack.build.target", "server");
            if (name.equalsIgnoreCase("server")) return List.of(serverTarget());
            names = List.of(name);
        }
        return names.stream().distinct()
                .map(name -> name.equalsIgnoreCase("server") ? serverTarget() : PackTarget.of(MinecraftVersion.parse(name))).toList();
    }

    /** 표에 없는 새 버전도 정확히 만들도록 서버 JAR의 정보를 먼저 사용 */
    private PackTarget serverTarget() {
        MinecraftVersion version = MinecraftVersion.current();
        try (InputStream in = Bukkit.getServer().getClass().getClassLoader().getResourceAsStream("version.json")) {
            if (in != null) return PackTarget.fromVersionJson(version, new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException ignored) {
            // 아래 표를 사용
        }
        return PackTarget.of(version);
    }

    private PackResult.PackFile serverFile() {
        PackResult result = last;
        if (result == null || result.files().isEmpty()) return null;
        String version = MinecraftVersion.current().toString();
        return result.files().stream().filter(file -> file.version().equals(version)).findFirst().orElse(result.files().getFirst());
    }

    // ---- 내부 ----
    private String register(Map<AssetId, Entry> map, Plugin owner, String name, BiConsumer<AssetLoader, AssetId> load) {
        AssetId id = AssetId.of(owner.getName(), name);
        map.compute(id, (key, old) -> {
            if (old != null && old.owner() != owner) {
                throw new IllegalStateException("텍스처 '" + id + "'는 이미 " + old.owner().getName() + " 플러그인이 등록함");
            }
            return new Entry(owner, load);
        });
        return id.toString();
    }

    private AssetId parse(String id) { return AssetId.parse(id, namespace()); }

    private String namespace() { return config == null ? "snowlib" : config.getString("pack.namespace", "snowlib"); }

    private Path folder(String key) {
        return plugin.getDataFolder().toPath().resolve(config.getString("pack.paths." + key, "pack/" + key));
    }

    private void prepareFolders() {
        if (!enabled()) return;
        for (String key : List.of("items", "gui", "raw")) {
            try {
                Files.createDirectories(folder(key));
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "리소스팩 폴더를 만들 수 없습니다: " + key, e);
            }
        }
    }

    private synchronized IdLock lock() {
        if (ids == null) {
            try {
                ids = IdLock.load(plugin.getDataFolder().toPath().resolve("pack/cache/ids.lock.yml"));
            } catch (IOException e) {
                throw new IllegalStateException(e.getMessage(), e);
            }
        }
        return ids;
    }

    private void checkKnown(AssetId id, boolean missing) {
        if (missing && last != null && warned.add(id.toString())) {
            plugin.getLogger().warning("리소스팩에 텍스처 '" + id + "'가 없습니다. 파일을 확인하고 /snowlib pack build를 실행하세요.");
        }
    }

    private static boolean isPlainItem(String name) {
        Material material = Material.matchMaterial(name);
        return material != null && material.isItem() && !material.isBlock();
    }
}
