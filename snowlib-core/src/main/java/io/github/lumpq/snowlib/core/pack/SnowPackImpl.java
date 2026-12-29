package io.github.lumpq.snowlib.core.pack;

import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.pack.*;
import io.github.lumpq.snowlib.pack.engine.*;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Stream;

@SuppressWarnings("UnstableApiUsage")
public final class SnowPackImpl implements SnowPack {
    private static final int LOGGED_WARNINGS = 10;

    /** 빌드할 때 원본을 읽어 input에 넣는 등록 항목 */
    private record Registered(Plugin owner, BiConsumer<AssetLoader, AssetId> load) {}

    /** 합칠 팩 하나. 버전마다 overlay가 달라 대상별로 펼침 */
    private record External(String name, ExternalPack pack, PackLayer raw) {
        PackLayer layer(PackTarget target, PackReport report) { return pack != null ? pack.layer(target, report) : raw; }
    }

    /** 한 팩을 만들 원본 전체 */
    private record Bundle(PackInput input, List<External> externals, boolean server) {
        boolean isEmpty() { return input.isEmpty() && externals.isEmpty(); }
    }

    private final Plugin plugin;
    private final PackDelivery delivery;
    private final Map<Plugin, PluginPack> packs = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> items = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> guis = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> blocks = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> armors = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> mobs = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> sounds = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> icons = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> fonts = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> huds = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> particles = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> vanilla = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> languages = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> shaders = new ConcurrentHashMap<>();
    private final Map<AssetId, Registered> customBlocks = new ConcurrentHashMap<>();
    private final MobModels mobModels;
    private final CustomBlocks blockWorld;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private SnowConfig config;
    private volatile IdLock ids;
    private volatile PackResult last;
    private volatile Map<AssetId, Glyph> glyphs = Map.of();
    private volatile Set<AssetId> builtItems = Set.of();
    private volatile Set<AssetId> builtArmors = Set.of();
    private volatile Map<AssetId, MobRig> mobRigs = Map.of();
    private volatile Map<AssetId, CustomBlockAsset> builtBlocks = Map.of();
    private volatile Map<AssetId, Integer> builtIcons = Map.of();
    private volatile Map<Integer, Integer> iconWidths = Map.of();
    private volatile Map<AssetId, HudView> builtHuds = Map.of();
    private final Object buildLock = new Object(); // 빌드 중에도 메인 스레드가 lock()을 쓸 수 있게 따로 둠
    private volatile Runnable built = () -> {};
    private volatile boolean building; // 첫 빌드를 예약했거나 끝냈음
    private final AtomicInteger running = new AtomicInteger(); // 진행 중인 빌드 수

    public SnowPackImpl(Plugin plugin) {
        this.plugin = plugin;
        this.delivery = new PackDelivery(plugin);
        this.mobModels = new MobModels(plugin, this);
        this.blockWorld = new CustomBlocks(plugin, this);
    }

    /** 설정을 읽고 폴더를 준비한 뒤, 다른 플러그인이 모두 켜진 첫 틱에 빌드함 */
    public void start() { start(SnowConfig.of(plugin, "config.yml")); }

    /** @param target 다른 기본값이 이미 들어 있을 수 있는, 아직 읽지 않은 설정 */
    public void start(SnowConfig target) {
        config = target
                .defaults("pack.enabled", true, "리소스팩 자동 생성 기능")
                .defaults("pack.namespace", "snowlib", "아래 폴더의 텍스처 ID 앞에 붙는 이름")
                .defaults("pack.description", "SnowLibrary Server Pack")
                .defaults("pack.paths.items", "pack/items", "PNG 또는 모델 JSON을 넣는 폴더 (이 폴더 기준 경로가 ID가 됨)")
                .defaults("pack.paths.gui", "pack/gui", "GUI 배경 PNG를 넣는 폴더")
                .defaults("pack.paths.blocks", "pack/blocks", "바닐라 블록의 텍스처나 모델을 바꾸는 폴더")
                .defaults("pack.paths.custom-blocks", "pack/custom-blocks", "노트블록을 이용해 추가할 새 블록의 PNG나 모델을 넣는 폴더")
                .defaults("pack.paths.mobs", "pack/mobs", "몹 모델(bbmodel, JSON)과 바닐라 몹 텍스처를 넣는 폴더")
                .defaults("pack.paths.armor", "pack/armor", "이름_layer_1.png, 이름_layer_2.png, 이름_wings.png를 넣는 폴더")
                .defaults("pack.paths.font", "pack/font", "글자처럼 쓰는 PNG(<glyph:이름>)와 TTF 글꼴을 넣는 폴더")
                .defaults("pack.paths.hud", "pack/hud", "화면에 그릴 HUD의 yml과 PNG를 넣는 폴더")
                .defaults("pack.paths.sounds", "pack/sounds", "OGG Vorbis 소리를 넣는 폴더")
                .defaults("pack.paths.lang", "pack/lang", "ko_kr.yml 같은 언어 파일을 넣는 폴더")
                .defaults("pack.paths.particles", "pack/particles", "파티클 이미지를 넣는 폴더")
                .defaults("pack.paths.vanilla", "pack/vanilla", "바닐라 textures 폴더와 같은 경로로 교체할 PNG를 넣는 폴더")
                .defaults("pack.paths.shaders", "pack/shaders", "버전 이름의 폴더(예: 1.21.6-1.21.8) 안에 셰이더를 넣는 폴더")
                .defaults("pack.paths.raw", "pack/raw", "assets 폴더를 가공 없이 그대로 포함할 폴더")
                .defaults("pack.paths.merge", "pack/merge", "서버 팩에 합칠 다른 리소스팩(zip 또는 폴더)을 넣는 폴더")
                .defaults("pack.build.on-start", true)
                .defaults("pack.build.on-reload", true, "/snowlib reload 때 다시 빌드")
                .defaults("pack.build.target", "server", "server 또는 버전 목록 (예: [\"1.21.4\", \"26.4\"])")
                .defaults("pack.custom-blocks.hide-flicker", true,
                        "새 블록의 위아래에 블록을 놓을 때 깜빡이지 않게 함 (먼저 만든 25개까지)",
                        "켜면 같은 음으로 맞춘 보통 노트블록이 레드스톤 신호를 받는 동안 새 블록 모양으로 보임")
                .defaults("pack.hud.bossbar-color", "yellow",
                        "anchor: top인 HUD를 그리는 데 쓸 보스바의 색. 이 색의 막대는 보이지 않게 되므로 다른 보스바에 쓰지 않는 색을 고르세요")
                .defaults("pack.hud.preview", true, "빌드할 때 HUD의 모습을 pack/output/hud에 PNG로 저장")
                .defaults("pack.merge.plugins", true, "다른 플러그인이 등록한 텍스처와 팩을 포함할지 여부")
                .defaults("pack.merge.folder", true, "merge 폴더의 팩을 포함할지 여부")
                .defaults("pack.merge.on-conflict", "priority",
                        "같은 파일이 겹칠 때: priority(아래 순서대로 하나를 사용) 또는 error(빌드 중단)")
                .defaults("pack.merge.priority", List.of("snowlib", "plugin:*", "folder:*"),
                        "위에 있을수록 우선. snowlib, plugin:플러그인이름, folder:파일이름.zip, *는 나머지 전체")
                .defaults("pack.delivery.enabled", true, "접속한 플레이어에게 자동으로 보낼지 여부")
                .defaults("pack.delivery.mode", "http", "http: 이 서버가 아래 port로 직접 제공, game: 게임 포트로 함께 제공(Paper, Folia. 다른 포트를 열지 않아도 됨), external: 아래 url의 파일을 사용")
                .defaults("pack.delivery.bind", "0.0.0.0")
                .defaults("pack.delivery.port", 8163, "http 방식에서 사용할 포트. 방화벽과 공유기에서 열어야 함")
                .defaults("pack.delivery.public-url", "",
                        "플레이어가 접속할 주소 (예: http://pack.example.com:8163). 비우면 접속한 서버 주소를 사용",
                        "Spigot이거나 프록시(Velocity, BungeeCord)를 쓰면 직접 적으세요")
                .defaults("pack.delivery.url", "", "external 방식에서 빌드한 zip을 올려 둔 주소")
                .defaults("pack.delivery.resend-on-build", true, "다시 빌드해 내용이 바뀌면 접속 중인 플레이어에게도 보냄 (http 방식)")
                .defaults("pack.delivery.required", false, "true면 팩을 거절한 플레이어의 접속을 끊음")
                .defaults("pack.delivery.prompt", "<yellow>서버 리소스팩을 적용해 주세요")
                .onReload(() -> {
                    prepareFolders();
                    delivery.configure(config, enabled());
                    if (enabled() && config.getBoolean("pack.build.on-reload", true)) buildAndLog();
                })
                .load();
        prepareFolders();
        delivery.configure(config, enabled());
        Bukkit.getPluginManager().registerEvents(delivery, plugin);
        Bukkit.getPluginManager().registerEvents(mobModels, plugin);
        Bukkit.getPluginManager().registerEvents(blockWorld, plugin);
        SnowScheduler.of(plugin).global().run(mobModels::start);
        if (enabled() && config.getBoolean("pack.build.on-start", true)) {
            building = true;
            SnowScheduler.of(plugin).global().run(this::buildAndLog);
        }
    }

    /** 빌드가 끝날 때마다, 실패했더라도 실행함. 시작할 때 빌드하지 않는 서버에서는 바로 한 번 실행함 */
    public void onBuilt(Runnable listener) {
        built = listener;
        if (!building) listener.run();
    }

    public void stop() {
        delivery.stop();
        mobModels.stop();
    }

    public void release(Plugin owner) {
        packs.remove(owner);
        for (Map<AssetId, Registered> map : registered()) map.values().removeIf(entry -> entry.owner() == owner);
        if (owner == plugin || builtHuds.isEmpty()) return;
        // 팩에는 다음 빌드까지 남지만 화면에서는 바로 지움
        String namespace = AssetId.of(owner.getName(), "x").namespace();
        Map<AssetId, HudView> left = new HashMap<>(builtHuds);
        if (left.keySet().removeIf(id -> id.namespace().equals(namespace))) builtHuds = Map.copyOf(left);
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
        requireExtension(source, ".png", ".json", ".bbmodel");
        return register(items, owner, name, (loader, id) ->
                loader.item(source::read, source.path(), id.namespace(), id.path(), handheld, bases));
    }

    @Override
    public String registerGui(Plugin owner, String name, TextureSource source, Integer x, Integer y) {
        requireExtension(source, ".png");
        return register(guis, owner, name, (loader, id) ->
                loader.gui(source::read, source.path(), id.namespace(), id.path(), x, y));
    }

    @Override
    public String registerBlock(Plugin owner, String name, TextureSource source, BlockTexture.Options options) {
        Map<String, int[]> states = new LinkedHashMap<>();
        options.states().forEach((state, turn) -> states.put(state, new int[] {turn.x(), turn.y()}));
        requireExtension(source, ".png", ".json", ".bbmodel");
        BlockAsset.Settings settings = new BlockAsset.Settings(
                options.blocks().stream().map(block -> block.getKey().getKey()).toList(),
                options.alternatives().stream().map(texture -> parse(texture.id())).toList(), states, options.randomRotation());
        return register(blocks, owner, name, (loader, id) -> loader.block(source::read, source.path(), id.namespace(), id.path(), settings));
    }

    @Override
    public String registerArmor(Plugin owner, String name, TextureSource body, TextureSource leggings, TextureSource wings) {
        if (body == null && leggings == null && wings == null) throw new IllegalArgumentException("갑옷 이미지를 하나 이상 지정하세요.");
        return register(armors, owner, name, (loader, id) ->
                loader.armor(id.namespace(), id.path(), id.toString(), part(body), part(leggings), part(wings)));
    }

    private static AssetLoader.Part part(TextureSource source) {
        return source == null ? null : () -> source.read(source.path());
    }

    @Override
    public String registerMob(Plugin owner, String name, TextureSource source) {
        requireExtension(source, ".bbmodel", ".json");
        return register(mobs, owner, name, (loader, id) -> loader.mob(source::read, source.path(), id.namespace(), id.path()));
    }

    @Override
    public String registerSound(Plugin owner, String name, TextureSource source, PackSound.Options options) {
        requireExtension(source, ".ogg");
        SoundAsset.Settings settings = options == null ? null : new SoundAsset.Settings(options.subtitle(), options.volume(), options.pitch(),
                options.stream(), options.alternatives().stream().map(sound -> AssetLoader.soundId(parse(sound.id()))).toList(), options.replaces());
        String id = register(sounds, owner, name, (loader, key) ->
                loader.sound(source::read, source.path(), key.namespace(), key.path(), settings));
        return AssetLoader.soundId(parse(id)).toString();
    }

    @Override
    public String registerIcon(Plugin owner, String name, TextureSource source, Integer height, Integer ascent) {
        requireExtension(source, ".png");
        if (height != null && (height < 1 || ascent != null && ascent > height)) {
            throw new IllegalArgumentException("height는 1 이상이고 ascent보다 크거나 같아야 합니다.");
        }
        return register(icons, owner, name, (loader, id) ->
                loader.icon(source::read, source.path(), id.namespace(), id.path(), height, ascent));
    }

    @Override
    public String registerFont(Plugin owner, String name, TextureSource source) {
        requireExtension(source, ".ttf");
        return register(fonts, owner, name, (loader, id) -> loader.font(source::read, source.path(), id.namespace(), id.path()));
    }

    @Override
    public Hud registerHud(Plugin owner, String name, TextureSource source, Map<String, ?> settings) {
        if (settings == null) requireExtension(source, ".yml");
        Map<String, ?> copy = settings == null ? null : new LinkedHashMap<>(settings);
        return new Hud(register(huds, owner, name, (loader, id) ->
                loader.hud(source::read, source.path(), id.namespace(), id.path(), copy, List.of())));
    }

    @Override
    public String registerParticle(Plugin owner, Particle particle, List<TextureSource> frames) {
        if (frames.isEmpty()) throw new IllegalArgumentException("이미지를 하나 이상 지정하세요.");
        frames.forEach(frame -> requireExtension(frame, ".png"));
        String namespace = AssetId.of(owner.getName(), "x").namespace();
        AssetId target = AssetId.of("minecraft", particle.getKey().getKey());
        return register(particles, owner, target, (loader, id) ->
                loader.particle(namespace, id.path(), id.toString(), frames.stream().map(SnowPackImpl::part).toList()));
    }

    @Override
    public String registerVanilla(Plugin owner, String path, TextureSource source) {
        requireExtension(source, ".png");
        return register(vanilla, owner, AssetId.of("minecraft", path), (loader, id) -> loader.vanilla(source::read, source.path(), id.path()));
    }

    @Override
    public void registerLanguage(Plugin owner, String locale, Map<String, String> texts) {
        if (!locale.matches("[A-Za-z]{2,3}_[A-Za-z0-9]{2,}")) throw new IllegalArgumentException("언어 코드는 ko_kr 형식이어야 합니다: " + locale);
        Map<String, String> copy = Map.copyOf(texts);
        register(languages, owner, locale, (loader, id) -> loader.language(id.namespace(), id.path(), copy));
    }

    @Override
    public void register(ShaderPack pack) {
        register(shaders, pack.plugin(), pack.name(), (loader, id) -> pack.files().forEach((target, source) ->
                loader.shader(target.versions(), target.path(), part(source), pack.constants(), id + " " + target.path())));
    }

    private static void requireExtension(TextureSource source, String... extensions) {
        String path = source.path().toLowerCase(Locale.ROOT);
        if (Stream.of(extensions).noneMatch(path::endsWith)) {
            throw new IllegalArgumentException(String.join(", ", extensions) + " 파일만 사용할 수 있습니다: " + source.path());
        }
    }

    @Override
    public String icon(FontTexture texture) {
        AssetId id = parse(texture.id());
        Integer character = builtIcons.get(id);
        checkKnown(id, character == null);
        return character == null ? "" : "<white>" + Character.toString(character) + "</white>";
    }

    @Override
    public boolean playMob(Entity entity, String animation) { return mobModels.play(entity, animation); }

    @Override
    public String registerCustomBlock(Plugin owner, String name, TextureSource source, CustomBlock.Options options) {
        requireExtension(source, ".png", ".json", ".bbmodel");
        CustomBlockAsset.Settings settings = options == null ? null : new CustomBlockAsset.Settings(options.name(),
                options.drop(), options.amount(), options.randomRotation(), options.hardness(), options.tools(), options.tier(),
                options.requireTool(), options.light(), Map.of());
        return register(customBlocks, owner, name, (loader, id) ->
                loader.customBlock(source::read, source.path(), id.namespace(), id.path(), settings));
    }

    @Override
    public List<CustomBlock> customBlocks() {
        return builtBlocks.keySet().stream().sorted().map(id -> new CustomBlock(id.toString())).toList();
    }

    @Override
    public ItemStack customBlockItem(CustomBlock block, int amount) { return blockWorld.item(block, amount); }

    @Override
    public CustomBlock customBlockAt(Block block) { return blockWorld.at(block); }

    @Override
    public boolean placeCustomBlock(Block block, CustomBlock value) { return blockWorld.place(block, value); }

    @Override
    public void applyMob(Entity entity, MobTexture texture) {
        if (texture == null) mobModels.clear(entity);
        else mobModels.apply(entity, texture);
    }

    @Override
    public void register(PluginPack pack) { packs.put(pack.plugin(), pack); }

    @Override
    public CompletableFuture<PackResult> build() {
        CompletableFuture<PackResult> future = new CompletableFuture<>();
        if (!enabled()) {
            future.completeExceptionally(new IllegalStateException("config.yml에서 pack.enabled가 꺼져 있습니다."));
            return future;
        }
        running.incrementAndGet();
        SnowScheduler.of(plugin).async().run(() -> {
            try {
                future.complete(buildNow());
            } catch (Throwable e) {
                future.completeExceptionally(e);
            }
            running.decrementAndGet();
            built.run();
        });
        return future;
    }

    @Override
    public boolean send(Player player) { return delivery.send(player); }

    // ---- 아이템과 GUI가 사용 ----
    public void apply(ItemMeta meta, ItemTexture texture) {
        AssetId id = AssetId.parse(texture.id(), namespace());
        checkKnown(id, !builtItems.contains(id));
        SnowImpl.get().bridge().items().model(meta, new NamespacedKey(id.namespace(), id.path()), () -> lock().item(id));
    }

    public void apply(ItemMeta meta, ArmorTexture texture, EquipmentSlot slot, Material type) {
        AssetId id = type == Material.ELYTRA ? ArmorAsset.wings(parse(texture.id())) : parse(texture.id());
        checkKnown(id, !builtArmors.contains(id));
        SnowImpl.get().bridge().items().armor(meta, slot, new NamespacedKey(id.namespace(), id.path()));
    }

    /** 가죽 말 갑옷은 모든 버전에서 모델에 색을 입힐 수 있음. 흰색이면 원래 색 */
    ItemStack mobItem(AssetId id, Color color) {
        return SnowImpl.get().item(Material.LEATHER_HORSE_ARMOR).color(color).texture(new ItemTexture(id.toString())).build();
    }

    /** 배포 중인 팩을 이 서버에서 내려받아 봄. HTTP 배포를 쓰지 않으면 null */
    public String checkDelivery() throws IOException { return delivery.check(); }

    /** 아직 팩에 없으면 null */
    MobRig mobRig(AssetId mob) {
        MobRig rig = mobRigs.get(mob);
        checkKnown(mob, rig == null);
        return rig;
    }

    CustomBlockAsset customBlock(AssetId id) { return builtBlocks.get(id); }

    /** 새 블록에 배정된 노트블록 상태 번호. 없으면 null */
    Integer blockState(AssetId id) { return lock().knownBlock(id); }

    boolean isFolia() { return SnowImpl.get().platform().isFolia(); }

    /** 제목 앞에 붙일 MiniMessage. 아직 팩에 없으면 빈 문자열 */
    public String titlePrefix(GuiTexture texture) {
        AssetId id = AssetId.parse(texture.id(), namespace());
        Glyph glyph = glyphs.get(id);
        checkKnown(id, glyph == null);
        return glyph == null ? "" : "<white>" + glyph.text() + "</white>"; // 흰색이어야 원본 색 그대로 보임
    }

    /** 명령어 안내용: 보낼 수 없는 이유. 보낼 수 있으면 null */
    public String problem(Player player) { return delivery.problem(player); }

    /** 마지막 빌드의 HUD. 다시 빌드하기 전에는 같은 객체를 돌려줌 */
    public Map<AssetId, HudView> huds() { return builtHuds; }

    /** 플레이어의 화면에 최신 팩이 적용되어 있는지 */
    public boolean applied(Player player) { return delivery.applied(player); }

    /** 글리프 문자가 커서를 움직이는 폭. 글리프가 아니면 null */
    public Integer iconWidth(int character) { return iconWidths.get(character); }

    /** 위쪽 HUD를 그리는 보스바의 색 */
    public BarColor bossbarColor() {
        String name = config.getString("pack.hud.bossbar-color", "yellow").toUpperCase(Locale.ROOT);
        for (BarColor color : BarColor.values()) if (color.name().equals(name)) return color;
        return BarColor.YELLOW;
    }

    // ---- 빌드 ----
    public void buildAndLog() {
        build().whenComplete((result, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "리소스팩 빌드 실패. 기존 파일을 유지합니다.", error);
                return;
            }
            if (result.files().isEmpty() && result.warnings().isEmpty()) return; // 기능을 쓰지 않는 서버
            plugin.getLogger().info("리소스팩 빌드 완료: " + summary(result));
            if (!result.conflicts().isEmpty()) {
                plugin.getLogger().warning("겹친 파일 " + result.conflicts().size() + "개를 우선순위대로 처리했습니다. 목록은 pack/output/report.txt에 있습니다.");
            }
            result.warnings().stream().limit(LOGGED_WARNINGS).forEach(plugin.getLogger()::warning);
            if (result.warnings().size() > LOGGED_WARNINGS) {
                plugin.getLogger().warning("그 외 경고 " + (result.warnings().size() - LOGGED_WARNINGS) + "개는 pack/output/report.txt에 있습니다.");
            }
        });
    }

    /** 간격 문자는 글리프나 GUI 이미지와 함께 팩에 들어감. 없으면 깨진 문자가 보이므로 쓰지 않음 */
    public String shift(int pixels) {
        return glyphs.isEmpty() && builtIcons.isEmpty() ? "" : Glyph.shift(pixels);
    }

    /** 들어 있는 종류만 "아이템 3, 소리 2"처럼 적음 */
    public static String summary(PackResult result) {
        return result.counts().isEmpty() ? "병합한 팩만 포함" : String.join(", ", result.counts().entrySet().stream()
                .map(entry -> entry.getKey().label() + " " + entry.getValue()).toList());
    }

    private PackResult buildNow() throws IOException {
        synchronized (buildLock) {
            return buildLocked();
        }
    }

    private PackResult buildLocked() throws IOException {
        PackReport report = new PackReport();
        List<PackTarget> targets = targets();
        Set<String> conflicts = new LinkedHashSet<>();
        Map<AssetId, Glyph> newGlyphs = new HashMap<>();
        Set<AssetId> built = new HashSet<>();
        Set<AssetId> newArmors = new HashSet<>();
        Map<AssetId, MobRig> newRigs = new HashMap<>();
        Map<AssetId, CustomBlockAsset> newBlocks = new HashMap<>();
        Map<AssetId, Integer> newIcons = new HashMap<>();
        Map<Integer, Integer> newWidths = new HashMap<>();
        Map<AssetId, HudView> newHuds = new HashMap<>();
        Map<Path, byte[]> zips = new LinkedHashMap<>();

        // 플러그인이 따로 저장하는 팩. 서버 팩에 합치지 않아도 텍스처를 쓸 수 있게 글리프를 기억함
        for (PluginPack pack : sortedPacks()) {
            if (pack.output() == null) continue;
            Bundle bundle = pluginBundle(pack, report);
            if (bundle.isEmpty()) continue;
            for (PackTarget target : targets) {
                Path path = targets.size() == 1 ? pack.output() : pack.output().resolveSibling(
                        pack.output().getFileName().toString().replaceFirst("\\.zip$", "-" + target.version() + ".zip"));
                zips.put(path, PackZip.zip(compile(bundle, target, report, new LinkedHashSet<>(), newGlyphs, newIcons, newWidths, newHuds)));
            }
            built.addAll(bundle.input().items().keySet());
            newArmors.addAll(bundle.input().equipment());
            newRigs.putAll(bundle.input().mobs());
            newBlocks.putAll(bundle.input().customBlocks());
        }

        Path output = plugin.getDataFolder().toPath().resolve("pack/output");
        List<PackResult.PackFile> files = new ArrayList<>();
        Bundle bundle = serverBundle(report);
        if (!bundle.isEmpty()) {
            for (PackTarget target : targets) {
                SortedMap<String, byte[]> contents = compile(bundle, target, report, conflicts, newGlyphs, newIcons, newWidths, newHuds);
                byte[] zip = PackZip.zip(contents);
                if (files.isEmpty()) preview(newHuds, contents, output);
                Path path = output.resolve("SnowPack-" + target.version() + ".zip");
                zips.put(path, zip);
                files.add(new PackResult.PackFile(target.version().toString(), path, PackZip.sha1(zip), zip.length));
            }
        }
        PackInput server = bundle.input();
        built.addAll(server.items().keySet());
        newArmors.addAll(server.equipment());
        newRigs.putAll(server.mobs());
        newBlocks.putAll(server.customBlocks());

        PackResult result = new PackResult(Instant.now(), List.copyOf(files), Collections.unmodifiableMap(server.counts()),
                report.warnings(), List.copyOf(conflicts));
        writeReport(output.resolve("report.txt"), result);
        if (!conflicts.isEmpty() && config.getString("pack.merge.on-conflict", "priority").equalsIgnoreCase("error")) {
            throw new IllegalStateException("겹친 파일이 " + conflicts.size() + "개 있습니다. pack/output/report.txt를 확인하세요. 첫 항목: "
                    + result.conflicts().getFirst());
        }
        if (!zips.isEmpty()) lock().save(); // 번호를 먼저 고정해야 새 팩과 어긋나지 않음
        for (var zip : zips.entrySet()) PackZip.replace(zip.getKey(), zip.getValue());

        builtItems = Set.copyOf(built);
        builtArmors = Set.copyOf(newArmors);
        mobRigs = Map.copyOf(newRigs);
        newBlocks.keySet().removeIf(id -> lock().knownBlock(id) == null); // 상태가 모자라 만들지 못한 블록
        builtBlocks = Map.copyOf(newBlocks);
        builtIcons = Map.copyOf(newIcons);
        iconWidths = Map.copyOf(newWidths);
        builtHuds = Map.copyOf(newHuds);
        glyphs = Map.copyOf(newGlyphs);
        last = result;
        warned.clear();
        PackResult.PackFile file = serverFile();
        mobModels.refresh();
        delivery.publish(file, file == null ? null : zips.get(file.path()));
        return result;
    }

    /** 게임을 켜지 않고도 위치를 볼 수 있게 함. 실패해도 팩에는 영향이 없음 */
    private void preview(Map<AssetId, HudView> huds, SortedMap<String, byte[]> contents, Path output) {
        if (huds.isEmpty() || !config.getBoolean("pack.hud.preview", true)) return;
        huds.forEach((id, view) -> {
            try {
                String name = (id.namespace().equals(namespace()) ? "" : id.namespace() + "/") + id.path() + ".png";
                PackZip.replace(output.resolve("hud").resolve(name), HudPreview.render(view, contents));
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "HUD 미리보기를 만들지 못했습니다: " + id, e);
            }
        });
    }

    private SortedMap<String, byte[]> compile(Bundle bundle, PackTarget target, PackReport report, Set<String> conflicts,
                                              Map<AssetId, Glyph> glyphs, Map<AssetId, Integer> icons, Map<Integer, Integer> widths, Map<AssetId, HudView> huds) {
        bundle.input().bossbarColor(bossbarColor().name().toLowerCase(Locale.ROOT));
        bundle.input().hideFlicker(config.getBoolean("pack.custom-blocks.hide-flicker", true));
        PackCompiler.Output compiled = new PackCompiler(bundle.input(), lock(),
                config.getString("pack.description", ""), SnowPackImpl::isPlainItem).compile(target);
        glyphs.putAll(compiled.glyphs());
        icons.putAll(compiled.icons());
        widths.putAll(compiled.widths());
        huds.putAll(compiled.huds());
        SortedMap<String, byte[]> own = compiled.files();
        byte[] metadata = own.remove("pack.mcmeta");

        List<String> names = new ArrayList<>(List.of("snowlib"));
        bundle.externals().forEach(external -> names.add(external.name()));
        List<PackLayer> layers = new ArrayList<>();
        List<ExternalPack> ordered = new ArrayList<>();
        // 플러그인 전용 팩에는 다른 팩이 없는 것이 정상이므로 없는 이름을 경고하지 않음
        PackReport orderReport = bundle.server() ? report : new PackReport();
        for (String name : PackMerger.order(names, config.getStringList("pack.merge.priority"), orderReport)) {
            if (name.equals("snowlib")) layers.add(new PackLayer(name, own));
            for (External external : bundle.externals()) {
                if (!external.name().equals(name)) continue;
                layers.add(external.layer(target, report));
                if (external.pack() != null) ordered.add(external.pack());
            }
        }
        PackMerger merger = new PackMerger(report);
        SortedMap<String, byte[]> merged = merger.merge(layers);
        conflicts.addAll(merger.conflicts());
        merged.put("pack.mcmeta", PackMerger.addLanguages(metadata, ordered));
        return merged;
    }

    private Bundle serverBundle(PackReport report) throws IOException {
        boolean plugins = config.getBoolean("pack.merge.plugins", true);
        PackInput input = new PackInput(report);
        AssetLoader loader = new AssetLoader(input);
        for (String kind : AssetLoader.FOLDERS) loader.folder(kind, folder(kind), namespace());
        loader.raw(folder("raw"));
        List<External> externals = new ArrayList<>();
        if (plugins) {
            for (PluginPack pack : sortedPacks()) {
                if (pack.mergeIntoServer()) addPack(pack, loader, externals, report);
            }
        }
        loadEntries(loader, owner -> owner == plugin
                || plugins && (!packs.containsKey(owner) || packs.get(owner).mergeIntoServer()));
        if (config.getBoolean("pack.merge.folder", true) && Files.isDirectory(folder("merge"))) {
            List<Path> found;
            try (Stream<Path> stream = Files.list(folder("merge"))) {
                found = stream.sorted().toList();
            }
            for (Path path : found) {
                String name = path.getFileName().toString();
                if (Files.isDirectory(path) || name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                    addExternal("folder:" + name, path, externals, report);
                } else {
                    report.warn("folder:" + name, "merge 폴더에는 zip 파일이나 폴더만 넣을 수 있습니다.");
                }
            }
        }
        return new Bundle(input, externals, true);
    }

    private Bundle pluginBundle(PluginPack pack, PackReport report) throws IOException {
        PackInput input = new PackInput(report);
        AssetLoader loader = new AssetLoader(input);
        List<External> externals = new ArrayList<>();
        addPack(pack, loader, externals, report);
        loadEntries(loader, owner -> owner == pack.plugin());
        return new Bundle(input, externals, false);
    }

    private void addPack(PluginPack pack, AssetLoader loader, List<External> externals, PackReport report) throws IOException {
        String name = "plugin:" + pack.plugin().getName();
        if (pack.components() != null) {
            String namespace = AssetId.of(pack.plugin().getName(), "x").namespace();
            for (String kind : AssetLoader.FOLDERS) loader.folder(kind, pack.components().resolve(kind), namespace);
            PackInput raw = new PackInput(report);
            new AssetLoader(raw).raw(pack.components().resolve("raw"));
            if (!raw.isEmpty()) externals.add(new External(name, null, new PackLayer(name, new TreeMap<>(raw.raw()))));
        }
        if (pack.assets() != null) addExternal(name, pack.assets(), externals, report);
    }

    private static void addExternal(String name, Path path, List<External> externals, PackReport report) {
        try {
            externals.add(new External(name, ExternalPack.read(name, path, report), null));
        } catch (IOException | RuntimeException e) {
            report.warn(name, "읽을 수 없어 제외합니다: " + e.getMessage());
        }
    }

    private void loadEntries(AssetLoader loader, Predicate<Plugin> owners) {
        for (Map<AssetId, Registered> map : registered()) {
            new TreeMap<>(map).forEach((id, entry) -> {
                if (owners.test(entry.owner())) entry.load().accept(loader, id);
            });
        }
    }

    private List<PluginPack> sortedPacks() {
        return packs.values().stream().sorted(Comparator.comparing(pack -> pack.plugin().getName())).toList();
    }

    private static void writeReport(Path path, PackResult result) throws IOException {
        StringBuilder text = new StringBuilder("[경고] ").append(result.warnings().size()).append("개\n");
        result.warnings().forEach(line -> text.append(line).append('\n'));
        text.append("\n[겹친 파일] ").append(result.conflicts().size()).append("개\n");
        result.conflicts().forEach(line -> text.append(line).append('\n'));
        PackZip.replace(path, text.toString().getBytes(StandardCharsets.UTF_8));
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
    private List<Map<AssetId, Registered>> registered() { 
        return List.of(items, blocks, customBlocks, mobs, armors, guis, sounds, icons, fonts, huds, particles, vanilla, languages, shaders);
    }

    private String register(Map<AssetId, Registered> map, Plugin owner, String name, BiConsumer<AssetLoader, AssetId> load) {
        return register(map, owner, AssetId.of(owner.getName(), name), load);
    }

    private String register(Map<AssetId, Registered> map, Plugin owner, AssetId id, BiConsumer<AssetLoader, AssetId> load) {
        map.compute(id, (key, old) -> {
            if (old != null && old.owner() != owner) {
                throw new IllegalStateException("텍스처 '" + id + "'는 이미 " + old.owner().getName() + " 플러그인이 등록함");
            }
            return new Registered(owner, load);
        });
        return id.toString();
    }

    AssetId parse(String id) { return AssetId.parse(id, namespace()); }

    /** 빌드가 끝나야 새 블록 목록이 맞으며, 그때 onBuilt가 호출됨 */
    public boolean isBuilding() { return running.get() > 0; }

    /** 팩에 들어 있고 번호까지 정해진 새 블록인지 */
    public boolean canPlace(CustomBlock block) {
        AssetId id = parse(block.id());
        return builtBlocks.containsKey(id) && blockState(id) != null;
    }

    /** 한 청크 안의 블록들을 한 번에 바꿈. 물리 갱신을 하지 않음 */
    public void fill(Collection<Block> blocks, CustomBlock value) { blockWorld.fill(blocks, value); }

    /** 다른 기능에서 쓰는 parse */
    public AssetId parseId(String id) { return parse(id); }

    /** 액션을 실행할 때 기준이 되는 플러그인 */
    Plugin blockOwner(AssetId id) {
        Registered entry = customBlocks.get(id);
        return entry == null ? plugin : entry.owner();
    }

    private String namespace() { return config == null ? "snowlib" : config.getString("pack.namespace", "snowlib"); }

    /** 종류별 원본 폴더 (items, gui, raw, merge 등) */
    public Path folder(String key) {
        return plugin.getDataFolder().toPath().resolve(config.getString("pack.paths." + key, "pack/" + key));
    }

    private void prepareFolders() {
        if (!enabled()) return;
        List<String> keys = new ArrayList<>(AssetLoader.FOLDERS);
        keys.addAll(List.of("raw", "merge"));
        for (String key : keys) {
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
