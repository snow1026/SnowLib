package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

/**
 * 노트블록 상태를 빌려 만드는 새 블록.
 *
 * @param model 모델 JSON; null이면 여섯 면이 같은 정육면체
 */
public record CustomBlockAsset(AssetId id, JsonObject model, Settings settings, String origin) {
    /**
     * @param name 아이템 이름(MiniMessage); null이면 파일 이름
     * @param drop 부수면 나오는 아이템 ID; null이면 자기 자신, 빈 문자열이면 없음
     * @param amount 나오는 개수
     * @param randomRotation 위치마다 가로 방향을 무작위로 돌림
     * @param hardness 바닐라 기준 단단함; null이면 노트블록과 같음
     * @param tools 빨리 캘 수 있는 도구 종류(pickaxe 등)나 재료 이름; 비면 노트블록과 같음
     * @param tier 드롭에 필요한 도구 등급(stone, iron 등); null이면 아무 도구나 됨
     * @param requireTool 알맞은 도구로 캐야만 드롭됨
     * @param light 밝기 0-15
     * @param actions right-click, place, break마다 실행할 액션
     */
    public record Settings(String name, String drop, int amount, boolean randomRotation, Double hardness, List<String> tools, String tier,
                           boolean requireTool, int light, Map<String, List<String>> actions) {
        public Settings {
            if (hardness != null && !(hardness > 0)) throw new IllegalArgumentException("hardness는 0보다 커야 합니다: " + hardness);
            if (light < 0 || light > 15) throw new IllegalArgumentException("light는 0부터 15까지입니다: " + light);
        }
    }
}
