package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 블록 모델과 바닐라 blockstate를 만듦 */
final class BlockCompiler {
    private BlockCompiler() {}

    static void compile(PackInput input, PackTarget target, Map<String, byte[]> files) {
        Map<String, String> owners = new TreeMap<>();
        for (BlockAsset block : input.blocks().values()) {
            AssetId id = block.id();
            JsonObject model = block.model() != null ? ModelFixer.fix(block.model(), target, block.origin(), input.report()) : cube(reference(id));
            files.put("assets/" + id.namespace() + "/models/block/" + id.path() + ".json", PackCompiler.json(model));

            List<String> models = new ArrayList<>(List.of(reference(id)));
            for (AssetId other : block.settings().alternatives()) {
                if (input.blocks().containsKey(other)) models.add(reference(other));
                else input.report().warn(block.origin(), "alternatives의 '" + other + "'를 찾을 수 없습니다.");
            }
            byte[] state = PackCompiler.json(state(models, block.settings()));
            for (String name : block.settings().blocks().isEmpty() ? List.of(id.path()) : block.settings().blocks()) {
                String owner = owners.putIfAbsent(name, block.origin());
                if (owner != null) input.report().warn(block.origin(), "'" + name + "' 블록은 이미 " + owner + "이(가) 바꾸고 있습니다.");
                else files.put("assets/minecraft/blockstates/" + name + ".json", state);
            }
        }
    }

    private static String reference(AssetId id) { return id.namespace() + ":block/" + id.path(); }

    private static JsonObject cube(String texture) {
        JsonObject textures = new JsonObject();
        textures.addProperty("all", texture);
        JsonObject model = new JsonObject();
        model.addProperty("parent", "minecraft:block/cube_all");
        model.add("textures", textures);
        return model;
    }

    private static JsonObject state(List<String> models, BlockAsset.Settings settings) {
        JsonObject variants = new JsonObject();
        if (settings.states().isEmpty()) variants.add("", choices(models, 0, 0, settings.randomRotation()));
        settings.states().forEach((state, turn) -> variants.add(state, choices(models, turn[0], turn[1], settings.randomRotation())));
        JsonObject root = new JsonObject();
        root.add("variants", variants);
        return root;
    }

    private static JsonArray choices(List<String> models, int x, int y, boolean random) {
        JsonArray list = new JsonArray();
        for (String model : models) {
            for (int turn = 0; turn < (random ? 360 : 90); turn += 90) {
                JsonObject choice = new JsonObject();
                choice.addProperty("model", model);
                if (x != 0) choice.addProperty("x", Math.floorMod(x, 360));
                int angle = Math.floorMod(y + turn, 360);
                if (angle != 0) choice.addProperty("y", angle);
                list.add(choice);
            }
        }
        return list;
    }
}
