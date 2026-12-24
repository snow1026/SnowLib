package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

/**
 * 바닐라 블록의 모양을 바꾸는 정의.
 *
 * @param model 모델 JSON; null이면 여섯 면이 같은 정육면체
 * @param settings 적용할 블록과 변형
 */
public record BlockAsset(AssetId id, JsonObject model, Settings settings, String origin) {
    /**
     * @param blocks 모양을 바꿀 블록 이름; 비어 있으면 파일 이름
     * @param alternatives 위치마다 무작위로 섞을 다른 블록 텍스처
     * @param states 블록 상태별 회전 {x, y}; 비어 있으면 모든 상태에 같은 모델
     * @param randomRotation 위치마다 가로 방향을 무작위로 돌림
     */
    public record Settings(List<String> blocks, List<AssetId> alternatives, Map<String, int[]> states, boolean randomRotation) {}
}
