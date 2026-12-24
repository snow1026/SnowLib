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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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

    private final PackInput input;

    public AssetLoader(PackInput input) {
        this.input = input;
    }

    // ---- 폴더 ----
    public void items(Path root, String namespace) throws IOException {
        Source files = reader(root);
        List<String> paths = list(root);
        Set<String> models = new LinkedHashSet<>();
        for (String path : paths) {
            if (hasExtension(path, ".json")) models.add(stem(path));
            else if (hasExtension(path, ".bbmodel")) {
                input.report().warn(path, "bbmodel은 아직 지원하지 않습니다. Blockbench에서 Java Block/Item JSON으로 내보내세요.");
            }
        }
        Set<String> referenced = new HashSet<>();
        for (String model : models) referenced.addAll(item(files, model + ".json", namespace, model, null, null));
        for (String path : paths) {
            if (!hasExtension(path, ".png")) continue;
            String stem = stem(path);
            // 모델이 참조하는 이미지는 yml을 따로 두지 않는 한 별도 아이템으로 만들지 않음
            if (models.contains(stem) || (referenced.contains(stem) && !paths.contains(stem + ".yml"))) continue;
            item(files, path, namespace, stem, null, null);
        }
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
                try {
                    input.addRaw(path, files.read(path));
                } catch (IOException e) {
                    input.report().warn(path, "읽을 수 없습니다: " + e.getMessage());
                }
            } else {
                input.report().warn(path, "raw 폴더에서는 assets/ 아래 파일과 pack.png만 사용합니다.");
            }
        }
    }

    // ---- 파일 하나 ----
    /**
     * PNG 또는 모델 JSON을 아이템으로 읽음. handheld와 materials가 null이면 같은 이름의 yml을 따름.
     *
     * @return 모델이 참조하는 이미지의 확장자 없는 파일 경로
     */
    public Set<String> item(Source files, String path, String namespace, String name, Boolean handheld, List<String> materials) {
        Set<String> used = new HashSet<>();
        try {
            AssetId id = AssetId.of(namespace, name);
            String stem = stem(path);
            Map<?, ?> settings = settings(files, stem);
            boolean hand = handheld != null ? handheld : Boolean.TRUE.equals(settings.get("handheld"));
            List<String> bases = materials != null ? materials : materials(settings.get("materials"));
            if (hasExtension(path, ".json")) {
                byte[] json = require(files, path);
                JsonElement parsed = JsonParser.parseString(new String(json, StandardCharsets.UTF_8));
                if (!parsed.isJsonObject()) throw new IOException("모델 JSON이 아닙니다.");
                JsonObject model = parsed.getAsJsonObject();
                resolveTextures(files, stem, id, model, used, path);
                input.add(new ItemAsset(id, files.read(stem + ".png"), files.read(stem + ".png.mcmeta"), model, false, hand, bases, path));
            } else {
                input.add(new ItemAsset(id, png(require(files, path)), files.read(path + ".mcmeta"), null, false, hand, bases, path));
            }
        } catch (IOException | RuntimeException e) {
            input.report().warn(path, e.getMessage());
        }
        return used;
    }

    public void gui(Source files, String path, String namespace, String name, Integer x, Integer y) {
        try {
            Map<?, ?> settings = settings(files, stem(path));
            input.add(new GuiAsset(AssetId.of(namespace, name), png(require(files, path)),
                    x != null ? x : integer(settings.get("x")), y != null ? y : integer(settings.get("y")), path));
        } catch (IOException | RuntimeException e) {
            input.report().warn(path, e.getMessage());
        }
    }

    /** "ruby"처럼 적힌 참조를 실제 파일과 연결함. 사용자 파일이 없으면 바닐라 텍스처로 보고 그대로 둠 */
    private void resolveTextures(Source files, String stem, AssetId id, JsonObject model, Set<String> used, String origin) throws IOException {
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
            if (reference.startsWith("item/")) candidates.add(reference.substring(5));
            boolean found = false;
            for (String candidate : candidates) {
                byte[] data = files.read(prefix + candidate + ".png");
                if (data == null) continue;
                AssetId texture = AssetId.of(id.namespace(), candidate);
                textures.addProperty(key, texture.namespace() + ":item/" + texture.path());
                used.add(prefix + candidate);
                if (!texture.equals(id)) {
                    input.add(new ItemAsset(texture, png(data), files.read(prefix + candidate + ".png.mcmeta"),
                            null, true, false, List.of(), prefix + candidate + ".png"));
                }
                found = true;
                break;
            }
            if (!found && !reference.contains("/")) {
                input.report().warn(origin, "텍스처 '" + reference + ".png'를 찾을 수 없습니다.");
            }
        }
    }

    // ---- 내부 ----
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

    private static byte[] png(byte[] data) throws IOException {
        if (data.length < 8 || (data[0] & 0xFF) != 0x89 || data[1] != 'P' || data[2] != 'N' || data[3] != 'G') {
            throw new IOException("PNG 파일이 아닙니다.");
        }
        return data;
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

    private static List<String> materials(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) list.forEach(o -> result.add(material(o)));
        else if (value != null) result.add(material(value));
        return result.isEmpty() ? ItemAsset.DEFAULT_MATERIALS : result;
    }

    private static String material(Object value) {
        String text = String.valueOf(value).toLowerCase(Locale.ROOT);
        return text.substring(text.indexOf(':') + 1);
    }

    private static int integer(Object value) {
        if (value == null) return 0;
        if (value instanceof Number number) return number.intValue();
        throw new IllegalArgumentException("x, y는 숫자여야 합니다: " + value);
    }

    private static boolean hasExtension(String path, String extension) {
        return path.toLowerCase(Locale.ROOT).endsWith(extension);
    }

    private static String stem(String path) {
        return path.substring(0, path.lastIndexOf('.'));
    }
}
