package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** 대상 버전이 읽지 못하는 회전값을 가장 가까운 값으로 바꿈. 그대로 두면 모델 전체가 깨져 보임 */
final class ModelFixer {
    private ModelFixer() {}

    static JsonObject fix(JsonObject source, PackTarget target, String origin, PackReport report) {
        JsonObject model = source.deepCopy();
        if (!(model.get("elements") instanceof JsonArray elements)) return model;
        for (JsonElement element : elements) {
            if (!element.isJsonObject()) continue;
            JsonObject cube = element.getAsJsonObject();
            for (String corner : new String[] {"from", "to"}) {
                if (cube.get(corner) instanceof JsonArray position) {
                    for (JsonElement value : position) {
                        if (value.getAsDouble() < -16 || value.getAsDouble() > 32) {
                            report.warn(origin, "큐브 좌표는 -16~32 범위여야 합니다: " + value);
                        }
                    }
                }
            }
            if (cube.get("rotation") instanceof JsonObject rotation && !target.multiAxis()) rotate(rotation, target, origin, report);
        }
        return model;
    }

    private static void rotate(JsonObject rotation, PackTarget target, String origin, PackReport report) {
        String axis = rotation.has("axis") ? rotation.get("axis").getAsString() : null;
        double angle = rotation.has("angle") ? rotation.get("angle").getAsDouble() : 0;
        if (axis == null) { // 1.21.11부터의 {x, y, z} 형식
            int used = 0;
            for (String name : new String[] {"x", "y", "z"}) {
                double value = rotation.has(name) ? rotation.remove(name).getAsDouble() : 0;
                if (value != 0) used++;
                if (axis == null || Math.abs(value) > Math.abs(angle)) {
                    axis = name;
                    angle = value;
                }
            }
            if (used > 1) report.warn(origin, target.version() + "은 여러 축 회전을 지원하지 않아 " + axis + "축만 적용합니다.");
        }
        double fixed = Math.clamp(angle, -45.0, 45.0);
        if (!target.freeAngles()) fixed = Math.round(fixed / 22.5) * 22.5;
        if (fixed != angle) report.warn(origin, target.version() + "에서 쓸 수 없는 각도 " + angle + "도를 " + fixed + "도로 바꿨습니다.");
        rotation.addProperty("axis", axis);
        rotation.addProperty("angle", fixed);
    }
}
