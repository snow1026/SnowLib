package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonObject;

/**
 * 노트블록 상태를 빌려 만드는 새 블록.
 *
 * @param model 모델 JSON; null이면 여섯 면이 같은 정육면체
 */
public record CustomBlockAsset(AssetId id, JsonObject model, Settings settings, String origin) {
    /**
     * @param name 아이템 이름(MiniMessage); null이면 파일 이름
     * @param drop 부수면 나오는 재료; null이면 자기 자신, 빈 문자열이면 없음
     * @param amount 나오는 개수
     * @param randomRotation 위치마다 가로 방향을 무작위로 돌림
     */
    public record Settings(String name, String drop, int amount, boolean randomRotation) {
        public static final Settings DEFAULT = new Settings(null, null, 1, false);
    }
}
