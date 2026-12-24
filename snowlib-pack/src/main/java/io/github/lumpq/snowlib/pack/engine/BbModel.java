package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Blockbench 프로젝트(.bbmodel)를 Java 모델 JSON으로 바꿈. 큐브만 지원하고 모델 애니메이션은 무시함 */
final class BbModel {
    private static final Set<String> JAVA_FORMATS = Set.of("java_block", "java_block_item");
    private static final Set<String> IGNORED = Set.of("locator", "null_object", "camera", "bounding_box");
    private static final double EPSILON = 1e-3;

    /** @param animation 여러 프레임짜리 이미지의 mcmeta; 아니면 null */
    record Texture(byte[] png, byte[] animation) {}

    record Result(JsonObject model, List<Texture> textures) {}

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

    private Result convert() throws IOException {
        String format = root.get("meta") instanceof JsonObject meta ? string(meta, "model_format", "") : "";
        for (JsonElement group : array(root, "groups")) groups.put(string(group.getAsJsonObject(), "uuid", ""), group.getAsJsonObject());
        walk(array(root, "outliner"), Transform.NONE, true);

        List<Texture> textures = new ArrayList<>();
        JsonObject names = new JsonObject();
        for (JsonElement element : array(root, "textures")) {
            int index = textures.size();
            textures.add(texture(element.getAsJsonObject()));
            names.addProperty(String.valueOf(index), textureBase + index);
        }
        if (!textures.isEmpty()) names.addProperty("particle", textureBase + 0);

        // Java 이외의 형식은 x, z의 중심이 0이고, Java 모델은 8임
        double shift = JAVA_FORMATS.contains(format) ? 0 : 8;
        JsonArray elements = new JsonArray();
        for (JsonElement element : array(root, "elements")) {
            JsonObject cube = element.getAsJsonObject();
            String type = string(cube, "type", "cube");
            if (IGNORED.contains(type) || hidden.contains(string(cube, "uuid", "")) || !bool(cube, "export", true)) continue;
            if (!type.equals("cube")) {
                throw new IOException("'" + string(cube, "name", type) + "'은(는) " + type + "입니다. 리소스팩 모델은 큐브만 사용할 수 있습니다.");
            }
            JsonObject converted = cube(cube, shift, textures.size());
            if (converted != null) elements.add(converted);
        }
        if (elements.isEmpty()) throw new IOException("표시할 큐브가 없습니다.");
        if (!array(root, "animations").isEmpty()) report.warn(origin, "모델 애니메이션은 아직 지원하지 않아 멈춘 모습으로 만듭니다.");

        JsonObject model = new JsonObject();
        if (root.get("display") instanceof JsonObject display && !display.isEmpty()) model.add("display", display);
        else model.addProperty("parent", "minecraft:block/block"); // 손과 인벤토리에서의 기본 각도
        if (!bool(root, "ambientocclusion", true)) model.addProperty("ambientocclusion", false);
        if (!bool(root, "front_gui_light", false)) model.addProperty("gui_light", "side");
        else model.addProperty("gui_light", "front");
        model.add("textures", names);
        model.add("elements", elements);
        return new Result(model, textures);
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

    private JsonObject cube(JsonObject cube, double shift, int textureCount) {
        double inflate = number(cube, "inflate", 0);
        double[] from = vector(cube, "from");
        double[] to = vector(cube, "to");
        double[] pivot = vector(cube, "origin");
        Transform total = bones.getOrDefault(string(cube, "uuid", ""), Transform.NONE)
                .then(Transform.around(pivot, vector(cube, "rotation")));
        double[] moved = total.point(pivot);
        for (int i = 0; i < 3; i++) {
            double offset = moved[i] - pivot[i] + (i == 1 ? 0 : shift);
            from[i] += offset - inflate;
            to[i] += offset + inflate;
            moved[i] += i == 1 ? 0 : shift;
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
