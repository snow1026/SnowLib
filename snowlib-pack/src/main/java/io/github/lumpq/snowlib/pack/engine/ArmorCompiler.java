package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.Map;

/** 착용 모습을 정하는 equipment 정의를 만듦 (1.21.3부터) */
final class ArmorCompiler {
    private ArmorCompiler() {}

    static void compile(PackInput input, PackTarget target, Map<String, byte[]> files) {
        for (ArmorAsset armor : input.armors().values()) {
            if (target.usesOverrides()) {
                input.report().warn(armor.origin(), target.version() + "은 새 갑옷 모양을 지원하지 않아 제외합니다.");
                continue;
            }
            AssetId id = armor.id();
            JsonObject worn = new JsonObject();
            layer(files, worn, id, "humanoid", armor.body());
            layer(files, worn, id, "humanoid_leggings", armor.leggings());
            write(files, target, id, worn);
            // 한 정의에 함께 넣으면 흉갑에 날개가, 겉날개에 흉갑이 같이 그려짐
            JsonObject wings = new JsonObject();
            layer(files, wings, id, "wings", armor.wings());
            write(files, target, ArmorAsset.wings(id), wings);
        }
    }

    private static void write(Map<String, byte[]> files, PackTarget target, AssetId id, JsonObject layers) {
        if (layers.isEmpty()) return;
        JsonObject root = new JsonObject();
        root.add("layers", layers);
        String folder = target.usesDefinitions() ? "/equipment/" : "/models/equipment/";
        files.put("assets/" + id.namespace() + folder + id.path() + ".json", PackCompiler.json(root));
    }

    private static void layer(Map<String, byte[]> files, JsonObject layers, AssetId id, String type, byte[] png) {
        if (png == null) return;
        files.put("assets/" + id.namespace() + "/textures/entity/equipment/" + type + "/" + id.path() + ".png", png);
        JsonObject texture = new JsonObject();
        texture.addProperty("texture", id.toString());
        JsonArray list = new JsonArray();
        list.add(texture);
        layers.add(type, list);
    }
}
