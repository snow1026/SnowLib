package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;

/** 큰 몹 모델을 아이템 모델의 좌표 제한(-16~32) 안으로 줄임 */
final class MobModel {
    private static final double CENTER = 8;
    private static final double LIMIT = 24;

    private MobModel() {}

    /** 맞았을 때 색을 바꿀 수 있도록 모든 면이 아이템 색을 따르게 함 */
    static ItemAsset item(AssetId id, JsonObject model, String origin) {
        if (model.get("elements") instanceof JsonArray elements) {
            for (JsonElement element : elements) {
                if (!(element.getAsJsonObject().get("faces") instanceof JsonObject faces)) continue;
                faces.entrySet().forEach(face -> face.getValue().getAsJsonObject().addProperty("tintindex", 0));
            }
        }
        return new ItemAsset(id, model, false, List.of("leather_horse_armor"), true, origin);
    }

    /** model을 직접 줄이고, 화면에서 원래 크기로 되돌릴 배율을 반환함 */
    static double fit(JsonObject model) {
        if (!(model.get("elements") instanceof JsonArray elements)) return 1;
        double far = LIMIT;
        for (JsonElement element : elements) {
            for (String corner : new String[] {"from", "to"}) {
                if (!(element.getAsJsonObject().get(corner) instanceof JsonArray point)) continue;
                for (JsonElement value : point) far = Math.max(far, Math.abs(value.getAsDouble() - CENTER));
            }
        }
        if (far == LIMIT) return 1;
        double scale = LIMIT / far;
        for (JsonElement element : elements) {
            JsonObject cube = element.getAsJsonObject();
            shrink(cube, "from", scale);
            shrink(cube, "to", scale);
            if (cube.get("rotation") instanceof JsonObject rotation) shrink(rotation, "origin", scale);
        }
        return 1 / scale;
    }

    private static void shrink(JsonObject object, String key, double scale) {
        if (!(object.get(key) instanceof JsonArray point)) return;
        double[] values = new double[point.size()];
        for (int i = 0; i < values.length; i++) values[i] = CENTER + (point.get(i).getAsDouble() - CENTER) * scale;
        object.add(key, BbModel.json(values));
    }
}
