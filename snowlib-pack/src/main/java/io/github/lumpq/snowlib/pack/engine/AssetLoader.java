package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** 폴더 또는 API가 제공한 파일을 버전과 무관한 정의로 바꿈 */
public final class AssetLoader {
    private static final long MAX_FILE = 32L * 1024 * 1024;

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
    /** items, blocks, mobs, armor, gui, raw 폴더를 모두 읽음. 없는 폴더는 건너뜀 */
    public void all(Path root, String namespace) throws IOException {
        items(root.resolve("items"), namespace);
        blocks(root.resolve("blocks"), namespace);
        mobs(root.resolve("mobs"), namespace);
        armor(root.resolve("armor"), namespace);
        guis(root.resolve("gui"), namespace);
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

    /** 모델은 새 몹 모델이 되고, 나머지 PNG는 textures/entity 아래의 바닐라 텍스처를 교체함 */
    public void mobs(Path root, String namespace) throws IOException {
        Source files = reader(root);
        Listing listing = listing(root);
        Set<String> used = new HashSet<>();
        listing.models().forEach((stem, path) -> used.addAll(mob(files, path, namespace, stem)));
        for (String path : unused(files, listing, used)) {
            attempt(path, () -> input.replaceVanilla("entity/" + AssetId.of("minecraft", stem(path)).path(),
                    png(require(files, path)), files.read(path + ".mcmeta"), path));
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
            input.add(new ItemAsset(id, model, hand, bases.isEmpty() ? ItemAsset.DEFAULT_MATERIALS : bases, path));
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

    public Set<String> mob(Source files, String path, String namespace, String name) {
        Set<String> used = new HashSet<>();
        attempt(path, () -> {
            AssetId id = AssetId.of(namespace, name);
            AssetId item = PackInput.mobItem(id);
            if (hasExtension(path, ".png")) throw new IOException("몹 모델은 bbmodel 또는 JSON이어야 합니다.");
            JsonObject model = appearance(files, path, item, "item", used);
            double scale = MobModel.fit(model);
            input.addMob(id, new ItemAsset(item, model, false, ItemAsset.DEFAULT_MATERIALS, path), scale);
        });
        return used;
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
            boolean found = false;
            for (String candidate : candidates) {
                byte[] data = files.read(prefix + candidate + ".png");
                if (data == null) continue;
                String folderInPack = id.path().startsWith(PackInput.MOB_FOLDER) && !candidate.startsWith(PackInput.MOB_FOLDER) ? PackInput.MOB_FOLDER : "";
                AssetId texture = AssetId.of(id.namespace(), folderInPack + candidate);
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
                    ? new int[] {integer(list.get(0)), integer(list.get(1))} : new int[] {0, integer(turn)}));
        }
        return new BlockAsset.Settings(names(settings.get("blocks")), alternatives, states, Boolean.TRUE.equals(settings.get("random-rotation")));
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
