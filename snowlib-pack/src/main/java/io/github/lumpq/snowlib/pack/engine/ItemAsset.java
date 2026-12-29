package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonObject;

import java.util.List;

/**
 * 버전과 무관한 아이템 정의.
 *
 * @param model 텍스처 참조가 정리된 모델 JSON; null이면 같은 ID의 텍스처로 자동 생성
 * @param materials 1.21.3 미만에서 모양을 바꿀 재료 이름(소문자)
 * @param tinted 가죽처럼 아이템 색을 모델에 입힘
 * @param steady 이 아이템으로 바뀔 때 손을 내렸다 올리지 않음
 * @param origin 보고서에 표시할 출처
 */
public record ItemAsset(AssetId id, JsonObject model, boolean handheld, List<String> materials, boolean tinted, boolean steady, String origin) {
    public static final List<String> DEFAULT_MATERIALS = List.of("paper");

    public ItemAsset(AssetId id, JsonObject model, boolean handheld, List<String> materials, boolean tinted, String origin) { this(id, model, handheld, materials, tinted, false, origin); }
}
