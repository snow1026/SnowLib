package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Blockbench 프로젝트(.bbmodel)를 Java 모델 JSON으로 바꿈. 큐브만 지원함 */
final class BbModel {
    private static final Set<String> JAVA_FORMATS = Set.of("java_block", "java_block_item");
    private static final Set<String> IGNORED = Set.of("locator", "null_object", "camera", "bounding_box");
    private static final double EPSILON = 1e-3;

    /** @param animation 여러 프레임짜리 이미지의 mcmeta; 아니면 null */
    record Texture(byte[] png, byte[] animation) {}

    record Result(JsonObject model, List<Texture> textures) {}

    /** @param model 이 뼈대에 붙은 큐브의 모델; 큐브가 없으면 null */
    record BonePart(String name, int parent, double[] pivot, double[] rotation, JsonObject model) {}

    record Rig(List<BonePart> bones, Map<String, MobAnimation> animations, List<Texture> textures, List<MobRig.Hitbox> hitboxes) {}

    /** x → rotation·x + move */
    private record Transform(double[][] rotation, double[] move) {
        static final Transform NONE = new Transform(new double[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, new double[3]);

        /** origin을 중심으로 x, y, z축 순서로 돌림 (Blockbench와 같은 순서) */
        static Transform around(double[] origin, double[] degrees) {
            double[] s = new double[3];
            double[] c = new double[3];
            for (int i = 0; i < 3; i++) {
                s[i] = Math.sin(Math.toRadians(degrees[i]));
                c[i] = Math.cos(Math.toRadians(degrees[i]));
            }
            double[][] r = {
                    {c[2] * c[1], c[2] * s[1] * s[0] - s[2] * c[0], c[2] * s[1] * c[0] + s[2] * s[0]},
                    {s[2] * c[1], s[2] * s[1] * s[0] + c[2] * c[0], s[2] * s[1] * c[0] - c[2] * s[0]},
                    {-s[1], c[1] * s[0], c[1] * c[0]}};
            double[] turned = apply(r, origin);
            return new Transform(r, new double[] {origin[0] - turned[0], origin[1] - turned[1], origin[2] - turned[2]});
        }

        Transform then(Transform inner) {
            double[][] r = new double[3][3];
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    for (int k = 0; k < 3; k++) r[i][j] += rotation[i][k] * inner.rotation[k][j];
                }
            }
            return new Transform(r, point(inner.move));
        }

        double[] point(double[] p) {
            double[] out = apply(rotation, p);
            for (int i = 0; i < 3; i++) out[i] += move[i];
            return out;
        }

        double[] angles() {
            double[][] r = rotation;
            double y = Math.asin(Math.clamp(-r[2][0], -1.0, 1.0));
            boolean locked = Math.abs(r[2][0]) > 1 - 1e-9;
            double x = locked ? Math.atan2(-r[1][2], r[1][1]) : Math.atan2(r[2][1], r[2][2]);
            double z = locked ? 0 : Math.atan2(r[1][0], r[0][0]);
            return new double[] {Math.toDegrees(x), Math.toDegrees(y), Math.toDegrees(z)};
        }

        private static double[] apply(double[][] r, double[] p) {
            double[] out = new double[3];
            for (int i = 0; i < 3; i++) out[i] = r[i][0] * p[0] + r[i][1] * p[1] + r[i][2] * p[2];
            return out;
        }
    }

    private final JsonObject root;
    private final AssetLoader.Source files;
    private final String folder;
    private final String textureBase;
    private final PackReport report;
    private final String origin;
    private final Map<String, Transform> bones = new HashMap<>();
    private final Map<String, JsonObject> groups = new HashMap<>();
    private final Set<String> hidden = new java.util.HashSet<>();
    private final List<MobRig.Hitbox> hitboxes = new ArrayList<>();

    private BbModel(JsonObject root, AssetLoader.Source files, String folder, String textureBase, PackReport report, String origin) {
        this.root = root;
        this.files = files;
        this.folder = folder;
        this.textureBase = textureBase;
        this.report = report;
        this.origin = origin;
    }

    /** @param textureBase 모델이 참조할 텍스처 ID의 앞부분. 뒤에 번호가 붙음 */
    static Result read(byte[] data, AssetLoader.Source files, String folder, String textureBase, PackReport report, String origin) throws IOException {
        JsonElement parsed = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
        if (!parsed.isJsonObject()) throw new IOException("bbmodel 파일이 아닙니다.");
        return new BbModel(parsed.getAsJsonObject(), files, folder, textureBase, report, origin).convert();
    }

    /** 움직임이나 히트박스가 있는 모델을 뼈대별로 나눔. 둘 다 없으면 null */
    static Rig readRig(byte[] data, AssetLoader.Source files, String folder, String textureBase, PackReport report, String origin) throws IOException {
        JsonElement parsed = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
        if (!parsed.isJsonObject() || array(parsed.getAsJsonObject(), "animations").isEmpty() && !hasHitbox(parsed.getAsJsonObject())) return null;
        return new BbModel(parsed.getAsJsonObject(), files, folder, textureBase, report, origin).rig();
    }

    /** Java 이외의 형식은 x, z의 중심이 0이고, Java 모델은 8임 */
    private double shift() {
        return JAVA_FORMATS.contains(root.get("meta") instanceof JsonObject meta ? string(meta, "model_format", "") : "") ? 0 : 8;
    }

    private JsonObject names(List<Texture> textures) throws IOException {
        for (JsonElement group : array(root, "groups")) groups.put(string(group.getAsJsonObject(), "uuid", ""), group.getAsJsonObject());
        JsonObject names = new JsonObject();
        for (JsonElement element : array(root, "textures")) {
            int index = textures.size();
            textures.add(texture(element.getAsJsonObject()));
            names.addProperty(String.valueOf(index), textureBase + index);
        }
        if (!textures.isEmpty()) names.addProperty("particle", textureBase + 0);
        return names;
    }

    private static boolean usable(JsonObject cube) throws IOException {
        String type = string(cube, "type", "cube");
        if (IGNORED.contains(type) || !bool(cube, "export", true)) return false;
        if (!type.equals("cube")) {
            throw new IOException("'" + string(cube, "name", type) + "'은(는) " + type + "입니다. 리소스팩 모델은 큐브만 사용할 수 있습니다.");
        }
        return true;
    }

    private Result convert() throws IOException {
        List<Texture> textures = new ArrayList<>();
        JsonObject names = names(textures);
        walk(array(root, "outliner"), Transform.NONE, true);
        double[] shift = {shift(), 0, shift()};
        JsonArray elements = new JsonArray();
        for (JsonElement element : array(root, "elements")) {
            JsonObject cube = element.getAsJsonObject();
            String uuid = string(cube, "uuid", "");
            if (hidden.contains(uuid) || !usable(cube)) continue;
            JsonObject converted = cube(cube, bones.getOrDefault(uuid, Transform.NONE), shift, textures.size());
            if (converted != null) elements.add(converted);
        }
        if (elements.isEmpty()) throw new IOException("표시할 큐브가 없습니다.");
        if (!array(root, "animations").isEmpty()) report.warn(origin, "모델 애니메이션은 몹에서만 재생됩니다. 멈춘 모습으로 만듭니다.");
        return new Result(model(names, elements), textures);
    }

    // ---- 뼈대와 움직임 ----
    private Rig rig() throws IOException {
        List<Texture> textures = new ArrayList<>();
        JsonObject names = names(textures);
        Map<String, JsonObject> cubes = new HashMap<>();
        for (JsonElement element : array(root, "elements")) {
            JsonObject cube = element.getAsJsonObject();
            if (usable(cube)) cubes.put(string(cube, "uuid", ""), cube);
        }
        double shift = shift();
        List<BonePart> parts = new ArrayList<>();
        Map<String, Integer> indexes = new HashMap<>();
        collect("root", "", array(root, "outliner"), -1, new double[] {8 - shift, 0, 8 - shift}, new double[3], cubes, names, textures.size(), parts, indexes);
        if (parts.stream().allMatch(part -> part.model() == null)) throw new IOException("표시할 큐브가 없습니다.");

        Map<String, MobAnimation> animations = new TreeMap<>();
        for (JsonElement element : array(root, "animations")) {
            MobAnimation animation = animation(element.getAsJsonObject(), indexes);
            animations.put(animation.name(), animation);
        }
        return new Rig(parts, animations, textures, List.copyOf(hitboxes));
    }

    /** 그룹 이름은 형식에 따라 groups나 outliner에 있음 */
    private static boolean hasHitbox(JsonObject root) {
        return hasHitbox(array(root, "groups")) || hasHitbox(array(root, "outliner"));
    }

    private static boolean hasHitbox(JsonArray nodes) {
        for (JsonElement node : nodes) {
            if (node instanceof JsonObject group && (hitbox(string(group, "name", "")) != null || hasHitbox(array(group, "children")))) return true;
        }
        return false;
    }

    /** hitbox_head → head. 히트박스가 아니면 null */
    private static String hitbox(String group) {
        String name = group.toLowerCase(Locale.ROOT);
        return name.startsWith("hitbox_") && name.length() > 7 ? name.substring(7) : null;
    }

    /** 큐브 자체의 회전은 무시하고 모두 감싸는 상자를 만듦 */
    private void addHitbox(String name, int bone, double[] pivot, List<JsonObject> cubes) {
        if (cubes.isEmpty()) return;
        double[] min = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
        double[] max = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (JsonObject cube : cubes) {
            double[] from = vector(cube, "from");
            double[] to = vector(cube, "to");
            for (int i = 0; i < 3; i++) {
                min[i] = Math.min(min[i], Math.min(from[i], to[i]));
                max[i] = Math.max(max[i], Math.max(from[i], to[i]));
            }
        }
        double[] center = new double[3];
        double[] size = new double[3];
        for (int i = 0; i < 3; i++) {
            center[i] = (min[i] + max[i]) / 2 - pivot[i];
            size[i] = max[i] - min[i];
        }
        hitboxes.add(new MobRig.Hitbox(name, bone, center, size, 1));
    }

    /** 큐브는 뼈대의 회전 중심이 모델 한가운데(8, 8, 8)에 오도록 옮김 */
    private void collect(String name, String uuid, JsonArray nodes, int parent, double[] pivot, double[] rotation, Map<String, JsonObject> cubes,
                         JsonObject names, int textureCount, List<BonePart> parts, Map<String, Integer> indexes) {
        int index = parts.size();
        indexes.put(uuid, index);
        parts.add(null);
        double[] center = {8 - pivot[0], 8 - pivot[1], 8 - pivot[2]};
        JsonArray elements = new JsonArray();
        String hitbox = hitbox(name);
        List<JsonObject> boxes = new ArrayList<>();
        for (JsonElement node : nodes) {
            if (node.isJsonPrimitive()) {
                JsonObject cube = cubes.get(node.getAsString());
                if (hitbox != null) {
                    if (cube != null) boxes.add(cube);
                    continue;
                }
                JsonObject converted = cube == null ? null : cube(cube, Transform.NONE, center, textureCount);
                if (converted != null) elements.add(converted);
                continue;
            }
            JsonObject entry = node.getAsJsonObject();
            String id = string(entry, "uuid", "");
            JsonObject group = groups.getOrDefault(id, entry);
            if (!bool(group, "export", true)) continue;
            collect(string(group, "name", "bone"), id, array(entry, "children"), index, vector(group, "origin"), vector(group, "rotation"),
                    cubes, names, textureCount, parts, indexes);
        }
        if (hitbox != null) addHitbox(hitbox, index, pivot, boxes);
        double shift = shift();
        parts.set(index, new BonePart(name, parent, new double[] {pivot[0] + shift, pivot[1], pivot[2] + shift}, rotation,
                elements.isEmpty() ? null : model(names.deepCopy(), elements)));
    }

    private MobAnimation animation(JsonObject source, Map<String, Integer> indexes) {
        String name = string(source, "name", "animation");
        name = name.substring(name.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT); // animation.golem.walk → walk
        MobAnimation.Loop loop = switch (string(source, "loop", "once")) {
            case "loop" -> MobAnimation.Loop.LOOP;
            case "hold" -> MobAnimation.Loop.HOLD;
            default -> MobAnimation.Loop.ONCE;
        };
        Map<Integer, MobAnimation.Track> tracks = new HashMap<>();
        if (source.get("animators") instanceof JsonObject animators) {
            for (String uuid : animators.keySet()) {
                Integer bone = indexes.get(uuid);
                if (bone == null || !(animators.get(uuid) instanceof JsonObject animator)) continue;
                tracks.put(bone, new MobAnimation.Track(keys(animator, "rotation", name), keys(animator, "position", name), keys(animator, "scale", name)));
            }
        }
        return new MobAnimation(name, number(source, "length", 0), loop, tracks);
    }

    private List<MobAnimation.Key> keys(JsonObject animator, String channel, String animation) {
        // Blockbench 5부터 회전 x, y와 이동 x의 부호가 뒤집혀 저장됨
        boolean old = !(root.get("meta") instanceof JsonObject meta) || !string(meta, "format_version", "4").matches("([5-9]|\\d{2,})(\\..*)?");
        double[] sign = {1, 1, 1};
        if (old && channel.equals("rotation")) sign = new double[] {-1, -1, 1};
        if (old && channel.equals("position")) sign = new double[] {-1, 1, 1};
        List<MobAnimation.Key> keys = new ArrayList<>();
        for (JsonElement element : array(animator, "keyframes")) {
            JsonObject key = element.getAsJsonObject();
            JsonArray points = array(key, "data_points");
            if (!string(key, "channel", "").equals(channel) || points.isEmpty()) continue;
            String interpolation = string(key, "interpolation", "linear");
            if (interpolation.equals("bezier")) report.warn(origin, "움직임 '" + animation + "'의 bezier 곡선은 직선으로 재생합니다.");
            keys.add(new MobAnimation.Key(number(key, "time", 0), point(points.get(0), sign, animation),
                    point(points.get(points.size() - 1), sign, animation), interpolation));
        }
        keys.sort(Comparator.comparingDouble(MobAnimation.Key::time));
        return List.copyOf(keys);
    }

    private double[] point(JsonElement source, double[] sign, String animation) {
        double[] result = new double[3];
        String[] axes = {"x", "y", "z"};
        for (int i = 0; i < 3; i++) {
            String text = string(source.getAsJsonObject(), axes[i], "0").trim();
            try {
                result[i] = text.isEmpty() ? 0 : Double.parseDouble(text) * sign[i];
            } catch (NumberFormatException e) {
                report.warn(origin, "움직임 '" + animation + "'의 수식 '" + text + "'은 지원하지 않아 0으로 재생합니다.");
            }
        }
        return result;
    }

    private JsonObject model(JsonObject names, JsonArray elements) {
        JsonObject model = new JsonObject();
        if (root.get("display") instanceof JsonObject display && !display.isEmpty()) model.add("display", display);
        else model.addProperty("parent", "minecraft:block/block"); // 손과 인벤토리에서의 기본 각도
        if (!bool(root, "ambientocclusion", true)) model.addProperty("ambientocclusion", false);
        if (!bool(root, "front_gui_light", false)) model.addProperty("gui_light", "side");
        else model.addProperty("gui_light", "front");
        model.add("textures", names);
        model.add("elements", elements);
        return model;
    }

    /** 새 형식은 outliner에 uuid만 있고 내용은 groups에 있음 */
    private void walk(JsonArray nodes, Transform parent, boolean visible) {
        for (JsonElement node : nodes) {
            if (node.isJsonPrimitive()) {
                bones.put(node.getAsString(), parent);
                if (!visible) hidden.add(node.getAsString());
                continue;
            }
            JsonObject entry = node.getAsJsonObject();
            JsonObject group = groups.getOrDefault(string(entry, "uuid", ""), entry);
            Transform own = Transform.around(vector(group, "origin"), vector(group, "rotation"));
            walk(array(entry, "children"), parent.then(own), visible && bool(group, "export", true));
        }
    }

    /** @param shift 결과 좌표를 옮길 거리 */
    private JsonObject cube(JsonObject cube, Transform bone, double[] shift, int textureCount) {
        double inflate = number(cube, "inflate", 0);
        double[] from = vector(cube, "from");
        double[] to = vector(cube, "to");
        double[] pivot = vector(cube, "origin");
        Transform total = bone.then(Transform.around(pivot, vector(cube, "rotation")));
        double[] moved = total.point(pivot);
        for (int i = 0; i < 3; i++) {
            double offset = moved[i] - pivot[i] + shift[i];
            from[i] += offset - inflate;
            to[i] += offset + inflate;
            moved[i] += shift[i];
        }
        JsonObject faces = faces(cube, textureCount);
        if (faces.isEmpty()) return null;

        JsonObject result = new JsonObject();
        result.add("from", json(from));
        result.add("to", json(to));
        JsonObject rotation = rotation(total.angles(), moved, bool(cube, "rescale", false));
        if (rotation != null) result.add("rotation", rotation);
        if (!bool(cube, "shade", true)) result.addProperty("shade", false);
        result.add("faces", faces);
        return result;
    }

    private static JsonObject rotation(double[] angles, double[] origin, boolean rescale) {
        String[] axes = {"x", "y", "z"};
        int used = 0;
        int axis = 0;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(angles[i]) < EPSILON) continue;
            used++;
            axis = i;
        }
        if (used == 0) return null;
        JsonObject rotation = new JsonObject();
        if (used == 1) {
            rotation.addProperty("axis", axes[axis]);
            rotation.addProperty("angle", round(angles[axis]));
        } else {
            for (int i = 0; i < 3; i++) rotation.addProperty(axes[i], round(angles[i]));
        }
        rotation.add("origin", json(origin));
        if (rescale) rotation.addProperty("rescale", true);
        return rotation;
    }

    private JsonObject faces(JsonObject cube, int textureCount) {
        JsonObject result = new JsonObject();
        if (!(cube.get("faces") instanceof JsonObject faces)) return result;
        for (String side : new String[] {"north", "east", "south", "west", "up", "down"}) {
            if (!(faces.get(side) instanceof JsonObject face) || !isNumber(face.get("texture"))) continue;
            int texture = face.get("texture").getAsInt();
            if (texture < 0 || texture >= textureCount) continue;
            JsonObject source = array(root, "textures").get(texture).getAsJsonObject();
            JsonObject converted = new JsonObject();
            JsonArray uv = array(face, "uv");
            if (uv.size() == 4) {
                double width = size(source, "uv_width", "width");
                double height = size(source, "uv_height", "height");
                double[] scaled = new double[4];
                for (int i = 0; i < 4; i++) scaled[i] = uv.get(i).getAsDouble() * 16 / (i % 2 == 0 ? width : height);
                converted.add("uv", json(scaled));
            }
            int turn = (int) number(face, "rotation", 0);
            if (turn != 0) converted.addProperty("rotation", turn);
            converted.addProperty("texture", "#" + texture);
            String cull = string(face, "cullface", "");
            if (!cull.isEmpty()) converted.addProperty("cullface", cull);
            int tint = (int) number(face, "tint", -1);
            if (tint >= 0) converted.addProperty("tintindex", tint);
            result.add(side, converted);
        }
        return result;
    }

    private double size(JsonObject texture, String own, String shared) {
        double value = number(texture, own, 0);
        if (value <= 0 && root.get("resolution") instanceof JsonObject resolution) value = number(resolution, shared, 16);
        return value <= 0 ? 16 : value;
    }

    private Texture texture(JsonObject texture) throws IOException {
        String name = string(texture, "name", "texture");
        String source = string(texture, "source", "");
        byte[] png;
        if (source.startsWith("data:image/png;base64,")) {
            png = Base64.getDecoder().decode(source.substring(source.indexOf(',') + 1));
        } else {
            png = files.read(folder + (name.endsWith(".png") ? name : name + ".png"));
            if (png == null) throw new IOException("텍스처 '" + name + "'가 프로젝트에 들어 있지 않고 같은 폴더에도 없습니다.");
        }
        AssetLoader.png(png);
        if (png.length < 24) throw new IOException("텍스처 '" + name + "'가 손상되었습니다.");
        int width = ByteBuffer.wrap(png).getInt(16); // PNG 헤더
        int height = ByteBuffer.wrap(png).getInt(20);
        double frame = width * size(texture, "uv_height", "height") / size(texture, "uv_width", "width");
        byte[] animation = null;
        if (height > frame && frame >= 1 && height % frame == 0) {
            animation = ("{\"animation\":{\"frametime\":" + Math.max(1, (int) number(texture, "frame_time", 1))
                    + ",\"width\":" + width + ",\"height\":" + (int) frame + "}}").getBytes(StandardCharsets.UTF_8);
        }
        return new Texture(png, animation);
    }

    // ---- JSON ----
    private static JsonArray array(JsonObject object, String key) {
        return object.get(key) instanceof JsonArray array ? array : new JsonArray();
    }

    private static double[] vector(JsonObject object, String key) {
        JsonArray array = array(object, key);
        double[] result = new double[3];
        for (int i = 0; i < Math.min(3, array.size()); i++) result[i] = array.get(i).getAsDouble();
        return result;
    }

    private static String string(JsonObject object, String key, String def) {
        return object.get(key) instanceof JsonElement value && value.isJsonPrimitive() ? value.getAsString() : def;
    }

    private static double number(JsonObject object, String key, double def) {
        return isNumber(object.get(key)) ? object.get(key).getAsDouble() : def;
    }

    private static boolean isNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    }

    private static boolean bool(JsonObject object, String key, boolean def) {
        return object.get(key) instanceof JsonElement value && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()
                ? value.getAsBoolean() : def;
    }

    static JsonArray json(double[] values) {
        JsonArray array = new JsonArray();
        for (double value : values) array.add(round(value));
        return array;
    }

    private static double round(double value) {
        return Math.round(value * 10_000) / 10_000.0 + 0.0; // -0.0 방지
    }
}
