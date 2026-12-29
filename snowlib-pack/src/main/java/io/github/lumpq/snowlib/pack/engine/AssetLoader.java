package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/** 폴더 또는 API가 제공한 파일을 버전과 무관한 정의로 바꿈 */
public final class AssetLoader {
    private static final long MAX_FILE = 32L * 1024 * 1024;
    private static final List<String> CUSTOM_BLOCK_ACTIONS = List.of("right-click", "place", "break");

    /** 파일 내용을 돌려줌. 없으면 null */
    @FunctionalInterface
    public interface Source {
        byte[] read(String path) throws IOException;
    }

    /** 모델 파일과, 어떤 모델도 참조하지 않는 PNG */
    private record Listing(Map<String, String> models, List<String> pngs) {}

    private final PackInput input;

    public AssetLoader(PackInput input) {
        this.input = input;
    }

    // ---- 폴더 ----
    public static final List<String> FOLDERS = List.of(
            "items", "blocks", "custom-blocks", "mobs", "armor", "gui", "font", "hud", "sounds", "lang", "particles", "vanilla", "shaders");

    /** 종류별 폴더 하나를 읽음. 폴더가 없으면 건너뜀 */
    public void folder(String kind, Path root, String namespace) throws IOException {
        switch (kind) {
            case "items" -> items(root, namespace);
            case "blocks" -> blocks(root, namespace);
            case "custom-blocks" -> customBlocks(root, namespace);
            case "mobs" -> mobs(root, namespace);
            case "armor" -> armor(root, namespace);
            case "gui" -> guis(root, namespace);
            case "font" -> fonts(root, namespace);
            case "hud" -> huds(root, namespace);
            case "sounds" -> sounds(root, namespace);
            case "lang" -> languages(root, namespace);
            case "particles" -> particles(root, namespace);
            case "vanilla" -> vanilla(root);
            case "shaders" -> shaders(root);
            default -> throw new IllegalArgumentException(kind);
        }
    }

    public void items(Path root, String namespace) throws IOException {
        Source files = reader(root);
        Listing listing = listing(root);
        Set<String> used = new HashSet<>();
        listing.models().forEach((stem, path) -> used.addAll(item(files, path, namespace, stem, null, null)));
        for (String path : unused(files, listing, used)) item(files, path, namespace, stem(path), null, null);
    }

    /** 설정이 없는 PNG는 같은 이름의 바닐라 텍스처를 교체하고, 모델이나 yml이 있으면 블록 모양을 바꿈 */
    public void blocks(Path root, String namespace) throws IOException {
        Source files = reader(root);
        Listing listing = listing(root);
        Set<String> used = new HashSet<>();
        listing.models().forEach((stem, path) -> used.addAll(block(files, path, namespace, stem, null)));
        for (String path : unused(files, listing, used)) block(files, path, namespace, stem(path), null);
    }

    /** PNG나 모델 하나가 새 블록 하나가 됨 */
    public void customBlocks(Path root, String namespace) throws IOException {
        Source files = reader(root);
        Listing listing = listing(root);
        Set<String> used = new HashSet<>();
        listing.models().forEach((stem, path) -> used.addAll(customBlock(files, path, namespace, stem, null)));
        for (String path : unused(files, listing, used)) customBlock(files, path, namespace, stem(path), null);
    }

    /** 모델은 새 몹 모델이 되고, 나머지 PNG는 textures/entity 아래의 바닐라 텍스처를 교체함 */
    public void mobs(Path root, String namespace) throws IOException {
        Source files = reader(root);
        Listing listing = listing(root);
        Set<String> used = new HashSet<>();
        listing.models().forEach((stem, path) -> used.addAll(mob(files, path, namespace, stem)));
        for (String path : unused(files, listing, used)) {
            vanilla(files, path, "entity/" + stem(path));
        }
    }

    /** 이름_layer_1.png(상의·투구·신발), 이름_layer_2.png(하의), 이름_wings.png(겉날개) */
    public void armor(Path root, String namespace) throws IOException {
        Source files = reader(root);
        Map<String, Map<String, String>> sets = new TreeMap<>();
        for (String path : list(root)) {
            if (!hasExtension(path, ".png")) continue;
            String stem = stem(path);
            String part = Stream.of("_layer_1", "_layer_2", "_wings").filter(stem::endsWith).findFirst().orElse(null);
            if (part == null) {
                input.report().warn(path, "갑옷 파일 이름은 _layer_1, _layer_2, _wings 중 하나로 끝나야 합니다.");
            } else {
                sets.computeIfAbsent(stem.substring(0, stem.length() - part.length()), key -> new TreeMap<>()).put(part, path);
            }
        }
        sets.forEach((name, parts) -> armor(namespace, name, name,
                part(files, parts.get("_layer_1")), part(files, parts.get("_layer_2")), part(files, parts.get("_wings"))));
    }

    public void guis(Path root, String namespace) throws IOException {
        Source files = reader(root);
        for (String path : list(root)) {
            if (hasExtension(path, ".png")) gui(files, path, namespace, stem(path), null, null);
        }
    }

    /** PNG는 글자처럼 쓰는 이미지, TTF는 글꼴이 됨. OTF는 경고하기 위해 읽음 */
    public void fonts(Path root, String namespace) throws IOException {
        Source files = reader(root);
        for (String path : list(root)) {
            if (hasExtension(path, ".png")) icon(files, path, namespace, stem(path), null, null);
            else if (hasExtension(path, ".ttf") || hasExtension(path, ".otf")) font(files, path, namespace, stem(path));
        }
    }

    /** yml 하나가 HUD 하나가 됨. PNG는 yml에서 이름으로 가리킴 */
    public void huds(Path root, String namespace) throws IOException {
        Source files = reader(root);
        List<String> all = list(root);
        for (String path : all) {
            if (hasExtension(path, ".yml")) hud(files, path, namespace, stem(path), null, all);
        }
    }

    public void sounds(Path root, String namespace) throws IOException {
        Source files = reader(root);
        for (String path : list(root)) {
            if (hasExtension(path, ".ogg")) sound(files, path, namespace, stem(path), null);
            else if (!hasExtension(path, ".yml")) input.report().warn(path, "소리는 OGG Vorbis 파일만 사용할 수 있습니다.");
        }
    }

    /** 언어코드.yml 또는 언어코드.json. yml은 단계로 나눠 적을 수 있음 */
    public void languages(Path root, String namespace) throws IOException {
        Source files = reader(root);
        for (String path : list(root)) {
            attempt(path, () -> {
                if (path.contains("/")) throw new IOException("언어 파일은 폴더 없이 넣어야 합니다.");
                language(namespace, stem(path), texts(path, new String(require(files, path), StandardCharsets.UTF_8)));
            });
        }
    }

    /** 숫자 이름의 PNG만 든 폴더는 그 파티클의 프레임이 되고, 나머지 PNG는 바닐라 텍스처를 교체함 */
    public void particles(Path root, String namespace) throws IOException {
        Source files = reader(root);
        Map<String, TreeMap<Integer, String>> frames = new TreeMap<>();
        for (String path : list(root)) {
            if (!hasExtension(path, ".png")) continue;
            String stem = stem(path);
            String name = stem.substring(stem.lastIndexOf('/') + 1);
            if (stem.contains("/") && name.matches("\\d{1,4}")) {
                frames.computeIfAbsent(stem.substring(0, stem.lastIndexOf('/')), key -> new TreeMap<>()).put(Integer.parseInt(name), path);
            } else {
                vanilla(files, path, "particle/" + stem);
            }
        }
        frames.forEach((name, paths) -> particle(namespace, name, name, paths.values().stream().map(path -> part(files, path)).toList()));
    }

    /** textures/ 아래와 같은 경로로 바닐라 텍스처를 교체함 */
    public void vanilla(Path root) throws IOException {
        Source files = reader(root);
        for (String path : list(root)) {
            if (hasExtension(path, ".png")) vanilla(files, path, stem(path));
        }
    }

    /** 버전 폴더(1.21.6, 1.21.6-1.21.8, 1.21.6+) 아래의 셰이더. constants.yml의 값을 ${이름}에 넣음 */
    public void shaders(Path root) throws IOException {
        Source files = reader(root);
        Map<String, String> constants = new TreeMap<>();
        attempt("constants.yml", () -> settings(files, "constants").forEach((key, value) -> constants.put(String.valueOf(key), String.valueOf(value))));
        for (String path : list(root)) {
            if (path.equals("constants.yml")) continue;
            int slash = path.indexOf('/');
            if (slash < 0) input.report().warn(path, "셰이더는 버전 이름의 폴더(예: 1.21.6-1.21.8) 안에 넣어야 합니다.");
            else shader(path.substring(0, slash), path.substring(slash + 1), () -> require(files, path), constants, path);
        }
    }

    /** assets/ 아래와 pack.png만 그대로 포함함 */
    public void raw(Path root) throws IOException {
        Source files = reader(root);
        for (String path : list(root)) {
            if (path.startsWith("assets/") || path.equals("pack.png")) {
                attempt(path, () -> input.addRaw(path, require(files, path)));
            } else {
                input.report().warn(path, "raw 폴더에서는 assets/ 아래 파일과 pack.png만 사용합니다.");
            }
        }
    }

    // ---- 파일 하나 ----
    /**
     * PNG 또는 모델을 아이템으로 읽음. handheld와 materials가 null이면 같은 이름의 yml을 따름.
     *
     * @return 모델이 참조하는 이미지의 확장자 없는 파일 경로
     */
    public Set<String> item(Source files, String path, String namespace, String name, Boolean handheld, List<String> materials) {
        Set<String> used = new HashSet<>();
        attempt(path, () -> {
            AssetId id = AssetId.of(namespace, name);
            Map<?, ?> settings = settings(files, stem(path));
            boolean hand = handheld != null ? handheld : Boolean.TRUE.equals(settings.get("handheld"));
            List<String> bases = materials != null ? materials : names(settings.get("materials"));
            JsonObject model = appearance(files, path, id, "item", used);
            input.add(new ItemAsset(id, model, hand, bases.isEmpty() ? ItemAsset.DEFAULT_MATERIALS : bases, false, Boolean.FALSE.equals(settings.get("swap-animation")), path));
        });
        return used;
    }

    /** settings가 null이면 같은 이름의 yml을 따름 */
    public Set<String> block(Source files, String path, String namespace, String name, BlockAsset.Settings settings) {
        Set<String> used = new HashSet<>();
        attempt(path, () -> {
            AssetId id = AssetId.of(namespace, name);
            boolean plain = settings == null && files.read(stem(path) + ".yml") == null;
            if (plain && hasExtension(path, ".png")) {
                input.replaceVanilla("block/" + id.path(), png(require(files, path)), files.read(path + ".mcmeta"), path);
                return;
            }
            BlockAsset.Settings options = settings != null ? settings : blockSettings(settings(files, stem(path)), namespace);
            input.add(new BlockAsset(id, appearance(files, path, id, "block", used), options, path));
        });
        return used;
    }

    /** settings가 null이면 같은 이름의 yml을 따름 */
    public Set<String> customBlock(Source files, String path, String namespace, String name, CustomBlockAsset.Settings settings) {
        Set<String> used = new HashSet<>();
        attempt(path, () -> {
            AssetId id = AssetId.of(namespace, name);
            CustomBlockAsset.Settings options = settings != null ? settings : customBlockSettings(settings(files, stem(path)));
            input.add(new CustomBlockAsset(id, appearance(files, path, PackInput.blockItem(id), "block", used), options, path));
        });
        return used;
    }

    public Set<String> mob(Source files, String path, String namespace, String name) {
        Set<String> used = new HashSet<>();
        attempt(path, () -> {
            AssetId id = AssetId.of(namespace, name);
            AssetId item = PackInput.mobItem(id);
            if (hasExtension(path, ".png")) throw new IOException("몹 모델은 bbmodel 또는 JSON이어야 합니다.");
            if (hasExtension(path, ".bbmodel") && rig(files, path, id, item)) return;
            JsonObject model = appearance(files, path, item, "item", used);
            double scale = MobModel.fit(Objects.requireNonNull(model));
            input.addMob(id, List.of(MobModel.item(item, model, path)), MobRig.still(item, scale), path);
        });
        return used;
    }

    /** 움직임이나 히트박스가 있는 bbmodel은 뼈대마다 모델을 따로 만듦. 둘 다 없으면 false */
    private boolean rig(Source files, String path, AssetId id, AssetId item) throws IOException {
        String base = "item/" + item.path() + "_bb";
        BbModel.Rig rig = BbModel.readRig(require(files, path), files, path.substring(0, path.lastIndexOf('/') + 1),
                id.namespace() + ":" + base, input.report(), path);
        if (rig == null) return false;
        Map<String, Double> multipliers = new HashMap<>();
        if (settings(files, stem(path)).get("parts") instanceof Map<?, ?> map) map.forEach((part, value) -> multipliers.put(String.valueOf(part), decimal(value, 1)));
        for (int i = 0; i < rig.textures().size(); i++) {
            input.addTexture(id.namespace(), base + i, rig.textures().get(i).png(), rig.textures().get(i).animation());
        }
        List<ItemAsset> parts = new ArrayList<>();
        List<MobRig.Bone> bones = new ArrayList<>();
        for (BbModel.BonePart part : rig.bones()) {
            AssetId model = part.model() == null ? null : new AssetId(item.namespace(), item.path() + "/" + bones.size());
            double scale = model == null ? 1 : MobModel.fit(part.model());
            if (model != null) parts.add(MobModel.item(model, part.model(), path));
            bones.add(new MobRig.Bone(part.name(), part.parent(), part.pivot(), part.rotation(), model, scale));
        }
        List<MobRig.Hitbox> hitboxes = rig.hitboxes().stream().map(box ->
                new MobRig.Hitbox(box.name(), box.bone(), box.center(), box.size(), multipliers.getOrDefault(box.name(), 1.0))).toList();
        for (String part : multipliers.keySet()) {
            if (hitboxes.stream().noneMatch(box -> box.name().equals(part))) input.report().warn(path, "히트박스 그룹 hitbox_" + part + "이(가) 없습니다.");
        }
        if (parts.size() > 40) input.report().warn(path, "움직이는 부분이 " + parts.size() + "개입니다. 몹마다 엔티티가 그만큼 생기므로 뼈대를 줄이는 것이 좋습니다.");
        input.addMob(id, parts, new MobRig(List.copyOf(bones), rig.animations(), hitboxes), path);
        return true;
    }

    /** 내용을 읽는 함수. 파일이 없으면 null */
    @FunctionalInterface
    public interface Part {
        byte[] read() throws IOException;
    }

    public void armor(String namespace, String name, String origin, Part body, Part leggings, Part wings) {
        attempt(origin, () -> {
            ArmorAsset armor = new ArmorAsset(AssetId.of(namespace, name), optional(body), optional(leggings), optional(wings), origin);
            if (armor.body() == null && armor.leggings() == null && armor.wings() == null) throw new IOException("갑옷 텍스처를 찾을 수 없습니다.");
            input.add(armor);
        });
    }

    public void gui(Source files, String path, String namespace, String name, Integer x, Integer y) {
        attempt(path, () -> {
            Map<?, ?> settings = settings(files, stem(path));
            input.add(new GuiAsset(AssetId.of(namespace, name), png(require(files, path)),
                    x != null ? x : integer(settings.get("x")), y != null ? y : integer(settings.get("y")), path));
        });
    }

    /** @param target textures/ 아래 경로 (확장자 제외) */
    public void vanilla(Source files, String path, String target) {
        attempt(path, () -> input.replaceVanilla(AssetId.of("minecraft", target).path(), png(require(files, path)), files.read(path + ".mcmeta"), path));
    }

    /** height와 ascent가 null이면 같은 이름의 yml을 따름 */
    public void icon(Source files, String path, String namespace, String name, Integer height, Integer ascent) {
        attempt(path, () -> {
            Map<?, ?> settings = settings(files, stem(path));
            int tall = height != null ? height : settings.containsKey("height") ? integer(settings.get("height")) : IconAsset.DEFAULT_HEIGHT;
            int up = ascent != null ? ascent : settings.containsKey("ascent") ? integer(settings.get("ascent"))
                    : Math.min(tall, IconAsset.DEFAULT_ASCENT);
            input.add(new IconAsset(AssetId.of(namespace, name), png(require(files, path)), tall, up, path));
        });
    }

    public void font(Source files, String path, String namespace, String name) {
        attempt(path, () -> {
            byte[] data = require(files, path);
            String head = data.length < 4 ? "" : new String(data, 0, 4, StandardCharsets.ISO_8859_1);
            if (!Set.of("\0\1\0\0", "true").contains(head)) {
                throw new IOException("TTF 글꼴이 아닙니다. Minecraft는 OTF를 읽지 못하므로 TTF로 변환하세요.");
            }
            Map<?, ?> settings = settings(files, stem(path));
            double[] shift = {0, 0};
            if (settings.get("shift") instanceof List<?> list && list.size() == 2) shift = new double[] {decimal(list.get(0), 0), decimal(list.get(1), 0)};
            input.add(new FontAsset(AssetId.of(namespace, name), data,
                    decimal(settings.get("size"), 11), decimal(settings.get("oversample"), 4), shift[0], shift[1], path));
        });
    }

    /**
     * 이미지는 HUD와 이름이 같은 폴더, 같은 폴더, 맨 위 폴더 순서로 찾음.
     *
     * @param settings null이면 path의 yml을 읽음
     * @param all 들어 있는 파일 목록. 알 수 없으면 빈 목록이며, 이때 effects 폴더의 이미지는 yml에 적어야 함
     */
    public void hud(Source files, String path, String namespace, String name, Map<?, ?> settings, List<String> all) {
        attempt(path, () -> {
            String stem = hasExtension(path, ".yml") ? stem(path) : path;
            if (settings == null) require(files, path);
            String folder = stem.substring(0, stem.lastIndexOf('/') + 1);
            Set<String> places = new LinkedHashSet<>(List.of(stem + "/", folder, ""));
            Set<String> effects = new TreeSet<>();
            for (String file : all) {
                for (String place : places) {
                    String prefix = place + "effects/";
                    if (file.startsWith(prefix) && hasExtension(file, ".png") && file.indexOf('/', prefix.length()) < 0) effects.add(stem(file.substring(prefix.length())));
                }
            }
            input.add(new HudAsset(AssetId.of(namespace, name), settings != null ? settings : settings(files, stem), new HudAsset.Images() {
                @Override
                public byte[] read(String image) throws IOException {
                    for (String place : places) {
                        byte[] data = files.read(place + image + (hasExtension(image, ".png") ? "" : ".png"));
                        if (data != null) return data;
                    }
                    return null;
                }

                @Override
                public Set<String> effects() { return effects; }
            }, path));
        });
    }

    /** settings가 null이면 같은 이름의 yml을 따름 */
    public void sound(Source files, String path, String namespace, String name, SoundAsset.Settings settings) {
        attempt(path, () -> {
            AssetId file = AssetId.of(namespace, name);
            byte[] ogg = require(files, path);
            SoundAsset.Settings options = settings != null ? settings : soundSettings(settings(files, stem(path)), namespace);
            int channels = channels(ogg);
            if (channels > 1 && !options.stream()) {
                input.report().warn(path, "스테레오 소리는 거리와 방향이 적용되지 않습니다. 위치가 필요한 소리는 모노로 저장하세요.");
            }
            input.add(new SoundAsset(soundId(file), file.path(), ogg, options, path));
        });
    }

    public static AssetId soundId(AssetId file) { return new AssetId(file.namespace(), file.path().replace('/', '.')); }

    public void language(String namespace, String locale, Map<String, String> texts) {
        AssetId id = AssetId.of(namespace, locale);
        if (!id.path().matches("[a-z]{2,3}_[a-z0-9]{2,}")) throw new IllegalArgumentException("언어 코드는 ko_kr 형식이어야 합니다: " + locale);
        input.addLanguage(id, texts);
    }

    public void particle(String namespace, String name, String origin, List<Part> frames) {
        attempt(origin, () -> {
            List<byte[]> images = new ArrayList<>();
            for (Part frame : frames) {
                byte[] image = optional(frame);
                if (image == null) throw new IOException("프레임 이미지를 찾을 수 없습니다.");
                images.add(image);
            }
            if (images.isEmpty()) throw new IOException("프레임이 없습니다.");
            input.add(new ParticleAsset(AssetId.of(namespace, name), images, origin));
        });
    }

    public void shader(String versions, String path, Part source, Map<String, String> constants, String origin) {
        attempt(origin, () -> {
            byte[] data = source.read();
            if (data == null) throw new IOException("파일을 찾을 수 없습니다.");
            input.add(new ShaderAsset(ShaderAsset.Versions.parse(versions), ShaderSource.path(path), ShaderSource.fill(data, constants), origin));
        });
    }

    // ---- 모델 ----
    /** 텍스처를 등록하고 모델을 돌려줌. PNG뿐이면 null */
    private JsonObject appearance(Source files, String path, AssetId id, String kind, Set<String> used) throws IOException {
        String stem = stem(path);
        byte[] data = require(files, path);
        if (hasExtension(path, ".bbmodel")) {
            String folder = path.substring(0, path.lastIndexOf('/') + 1);
            String base = kind + "/" + id.path() + "_bb";
            BbModel.Result result = BbModel.read(data, files, folder, id.namespace() + ":" + base, input.report(), path);
            for (int i = 0; i < result.textures().size(); i++) {
                BbModel.Texture texture = result.textures().get(i);
                input.addTexture(id.namespace(), base + i, texture.png(), texture.animation());
            }
            return result.model();
        }
        if (hasExtension(path, ".json")) {
            JsonElement parsed = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) throw new IOException("모델 JSON이 아닙니다.");
            JsonObject model = parsed.getAsJsonObject();
            resolveTextures(files, stem, id, kind, model, used, path);
            return model;
        }
        input.addTexture(id.namespace(), kind + "/" + id.path(), png(data), files.read(path + ".mcmeta"));
        return null;
    }

    /** "ruby"처럼 적힌 참조를 실제 파일과 연결함. 사용자 파일이 없으면 바닐라 텍스처로 보고 그대로 둠 */
    private void resolveTextures(Source files, String stem, AssetId id, String kind, JsonObject model, Set<String> used, String origin) throws IOException {
        if (!(model.get("textures") instanceof JsonObject textures)) return;
        // 파일 경로와 ID 경로는 앞부분이 다를 수 있음 (API: items/a/b.json → a/b)
        String prefix = stem.length() > id.path().length()
                && AssetId.of(id.namespace(), stem).path().endsWith("/" + id.path())
                ? stem.substring(0, stem.length() - id.path().length()) : "";
        String local = stem.substring(prefix.length());
        String folder = local.contains("/") ? local.substring(0, local.lastIndexOf('/') + 1) : "";
        for (String key : List.copyOf(textures.keySet())) {
            if (!(textures.get(key) instanceof JsonElement value) || !value.isJsonPrimitive()) continue;
            String reference = value.getAsString();
            if (reference.startsWith("#") || reference.contains(":")) continue;
            String base = reference.substring(reference.lastIndexOf('/') + 1);
            Set<String> candidates = new LinkedHashSet<>(List.of(folder + reference, reference, folder + base));
            if (reference.startsWith(kind + "/")) candidates.add(reference.substring(kind.length() + 1));
            // 몹과 새 블록은 팩 안에서 전용 폴더를 사용함
            String own = Stream.of(PackInput.MOB_FOLDER, PackInput.BLOCK_FOLDER).filter(id.path()::startsWith).findFirst().orElse("");
            boolean found = false;
            for (String candidate : candidates) {
                byte[] data = files.read(prefix + candidate + ".png");
                if (data == null) continue;
                AssetId texture = AssetId.of(id.namespace(), own + candidate);
                textures.addProperty(key, texture.namespace() + ":" + kind + "/" + texture.path());
                used.add(prefix + candidate);
                input.addTexture(texture.namespace(), kind + "/" + texture.path(), png(data), files.read(prefix + candidate + ".png.mcmeta"));
                found = true;
                break;
            }
            if (!found && !reference.contains("/")) {
                input.report().warn(origin, "텍스처 '" + reference + ".png'를 찾을 수 없습니다.");
            }
        }
    }

    // ---- 설정 ----
    private static BlockAsset.Settings blockSettings(Map<?, ?> settings, String namespace) {
        List<AssetId> alternatives = new ArrayList<>();
        if (settings.get("alternatives") instanceof List<?> list) list.forEach(name -> alternatives.add(AssetId.parse(String.valueOf(name), namespace)));
        Map<String, int[]> states = new LinkedHashMap<>();
        if (settings.get("states") instanceof Map<?, ?> map) {
            map.forEach((state, turn) -> states.put(String.valueOf(state), turn instanceof List<?> list && list.size() == 2
                    ? new int[] {integer(list.getFirst()), integer(list.get(1))} : new int[] {0, integer(turn)}));
        }
        return new BlockAsset.Settings(names(settings.get("blocks")), alternatives, states, Boolean.TRUE.equals(settings.get("random-rotation")));
    }

    private static CustomBlockAsset.Settings customBlockSettings(Map<?, ?> settings) {
        String drop = settings.get("drop") == null ? null : itemId(settings.get("drop"));
        Map<String, List<String>> actions = new LinkedHashMap<>();
        if (settings.get("actions") instanceof Map<?, ?> map) {
            map.forEach((trigger, lines) -> {
                if (!CUSTOM_BLOCK_ACTIONS.contains(String.valueOf(trigger))) {
                    throw new IllegalArgumentException("actions에는 " + String.join(", ", CUSTOM_BLOCK_ACTIONS) + "만 쓸 수 있습니다: " + trigger);
                }
                actions.put(String.valueOf(trigger), lines instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of(String.valueOf(lines)));
            });
        }
        return new CustomBlockAsset.Settings(settings.get("name") == null ? null : String.valueOf(settings.get("name")),
                drop == null || drop.equals("self") ? null : drop.equals("none") ? "" : drop,
                settings.get("amount") == null ? 1 : integer(settings.get("amount")), Boolean.TRUE.equals(settings.get("random-rotation")),
                settings.get("hardness") == null ? null : decimal(settings.get("hardness"), 0), names(settings.get("tool")),
                settings.get("tool-tier") == null ? null : key(settings.get("tool-tier")),
                Boolean.TRUE.equals(settings.get("require-tool")) || settings.get("tool-tier") != null, integer(settings.get("light")), actions);
    }

    private static SoundAsset.Settings soundSettings(Map<?, ?> settings, String namespace) {
        List<AssetId> alternatives = new ArrayList<>();
        if (settings.get("alternatives") instanceof List<?> list) {
            list.forEach(name -> alternatives.add(soundId(AssetId.parse(String.valueOf(name), namespace))));
        }
        return new SoundAsset.Settings(settings.get("subtitle") == null ? null : String.valueOf(settings.get("subtitle")),
                decimal(settings.get("volume"), 1), decimal(settings.get("pitch"), 1),
                Boolean.TRUE.equals(settings.get("stream")), alternatives, names(settings.get("replaces")));
    }

    /** 첫 페이지에 있는 Vorbis 식별 헤더에서 채널 수를 읽음 */
    private static int channels(byte[] ogg) throws IOException {
        String head = new String(ogg, 0, Math.min(ogg.length, 128), StandardCharsets.ISO_8859_1);
        int start = head.indexOf("\1vorbis");
        if (!head.startsWith("OggS") || start < 0 || head.length() < start + 12) {
            throw new IOException("OGG Vorbis 파일이 아닙니다. 확장자만 바꾸지 말고 Vorbis로 변환하세요.");
        }
        return head.charAt(start + 11);
    }

    private static Map<String, String> texts(String path, String text) throws IOException {
        Map<String, String> result = new TreeMap<>();
        if (hasExtension(path, ".json")) {
            JsonParser.parseString(text).getAsJsonObject().entrySet().forEach(entry -> result.put(entry.getKey(), entry.getValue().getAsString()));
        } else if (hasExtension(path, ".yml")) {
            Object root;
            try {
                root = new Yaml(new SafeConstructor(new LoaderOptions())).load(text);
            } catch (RuntimeException e) {
                throw new IOException("문법 오류: " + e.getMessage(), e);
            }
            if (root instanceof Map<?, ?> map) flatten("", map, result);
        } else {
            throw new IOException("언어 파일은 yml 또는 json이어야 합니다.");
        }
        return result;
    }

    private static void flatten(String prefix, Map<?, ?> map, Map<String, String> out) {
        map.forEach((key, value) -> {
            if (value instanceof Map<?, ?> child) flatten(prefix + key + ".", child, out);
            else if (value != null) out.put(prefix + key, String.valueOf(value));
        });
    }

    private static double decimal(Object value, double def) {
        if (value == null) return def;
        if (value instanceof Number number) return number.doubleValue();
        throw new IllegalArgumentException("숫자여야 합니다: " + value);
    }

    private static Map<?, ?> settings(Source files, String stem) throws IOException {
        byte[] data = files.read(stem + ".yml");
        if (data == null) return Map.of();
        try {
            Object root = new Yaml(new SafeConstructor(new LoaderOptions())).load(new String(data, StandardCharsets.UTF_8));
            return root instanceof Map<?, ?> map ? map : Map.of();
        } catch (RuntimeException e) {
            throw new IOException(stem + ".yml 문법 오류: " + e.getMessage(), e);
        }
    }

    /** 재료나 블록 이름 하나 또는 목록 */
    private static List<String> names(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) list.forEach(o -> result.add(key(o)));
        else if (value != null) result.add(key(value));
        return result;
    }

    private static String key(Object value) {
        String text = String.valueOf(value).toLowerCase(Locale.ROOT);
        return text.substring(text.indexOf(':') + 1);
    }

    /** minecraft 이외의 namespace는 커스텀 아이템이므로 남김 */
    private static String itemId(Object value) {
        String text = String.valueOf(value).toLowerCase(Locale.ROOT);
        return text.startsWith("minecraft:") ? key(text) : text;
    }

    private static int integer(Object value) {
        if (value == null) return 0;
        if (value instanceof Number number) return number.intValue();
        throw new IllegalArgumentException("숫자여야 합니다: " + value);
    }

    // ---- 파일 ----
    @FunctionalInterface
    private interface Task {
        void run() throws IOException;
    }

    /** 파일 하나의 문제로 전체 빌드가 멈추지 않게 함 */
    private void attempt(String origin, Task task) {
        try {
            task.run();
        } catch (IOException | RuntimeException e) {
            input.report().warn(origin, e.getMessage());
        }
    }

    private static Part part(Source files, String path) {
        return path == null ? null : () -> require(files, path);
    }

    private static byte[] optional(Part part) throws IOException {
        byte[] data = part == null ? null : part.read();
        return data == null ? null : png(data);
    }

    private Listing listing(Path root) throws IOException {
        Map<String, String> models = new TreeMap<>();
        List<String> pngs = new ArrayList<>();
        for (String path : list(root)) {
            if (hasExtension(path, ".png")) {
                pngs.add(path);
            } else if (hasExtension(path, ".bbmodel") || hasExtension(path, ".json")) {
                String old = models.putIfAbsent(stem(path), path); // 이름순이라 bbmodel이 먼저 옴
                if (old != null) input.report().warn(path, "같은 이름의 " + old + "을(를) 대신 사용합니다.");
            }
        }
        return new Listing(models, pngs);
    }

    /** 모델이 참조하는 이미지는 yml을 따로 두지 않는 한 별도로 만들지 않음 */
    private static List<String> unused(Source files, Listing listing, Set<String> used) throws IOException {
        List<String> result = new ArrayList<>();
        for (String path : listing.pngs()) {
            String stem = stem(path);
            if (!listing.models().containsKey(stem) && (!used.contains(stem) || files.read(stem + ".yml") != null)) result.add(path);
        }
        return result;
    }

    private static Source reader(Path root) {
        return path -> {
            Path file = root.resolve(path).normalize();
            if (!file.startsWith(root.normalize()) || !Files.isRegularFile(file)) return null;
            if (Files.size(file) > MAX_FILE) throw new IOException("파일이 너무 큽니다 (최대 32MB).");
            return Files.readAllBytes(file);
        };
    }

    private static List<String> list(Path root) throws IOException {
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> stream = Files.walk(root)) {
            return stream.filter(Files::isRegularFile)
                    .map(file -> root.relativize(file).toString().replace('\\', '/')).sorted().toList();
        }
    }

    private static byte[] require(Source files, String path) throws IOException {
        byte[] data = files.read(path);
        if (data == null) throw new IOException("파일을 찾을 수 없습니다.");
        return data;
    }

    static byte[] png(byte[] data) throws IOException {
        if (data.length < 8 || (data[0] & 0xFF) != 0x89 || data[1] != 'P' || data[2] != 'N' || data[3] != 'G') {
            throw new IOException("PNG 파일이 아닙니다.");
        }
        return data;
    }

    private static boolean hasExtension(String path, String extension) {
        return path.toLowerCase(Locale.ROOT).endsWith(extension);
    }

    private static String stem(String path) {
        return path.substring(0, path.lastIndexOf('.'));
    }
}
