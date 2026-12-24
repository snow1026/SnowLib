package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonObject;
import java.util.List;

/**
 * 버전과 무관한 아이템 정의.
 *
 * @param texture 같은 이름의 PNG; 없으면 null
 * @param animation PNG 옆의 .mcmeta; 없으면 null
 * @param model 사용자가 만든 모델 JSON; null이면 자동 생성
 * @param textureOnly 다른 모델이 참조하는 이미지일 뿐 아이템이 아님
 * @param materials 1.21.3 미만에서 모양을 바꿀 재료 이름(소문자)
 * @param origin 보고서에 표시할 출처
 */
public record ItemAsset(AssetId id, byte[] texture, byte[] animation, JsonObject model,
                        boolean textureOnly, boolean handheld, List<String> materials, String origin) {
    public static final List<String> DEFAULT_MATERIALS = List.of("paper");
}
