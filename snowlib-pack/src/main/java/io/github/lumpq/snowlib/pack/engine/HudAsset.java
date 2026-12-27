package io.github.lumpq.snowlib.pack.engine;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

/** 화면에 그릴 HUD의 원본. 설정은 yml의 내용 그대로임 */
public record HudAsset(AssetId id, Map<?, ?> settings, Images images, String origin) {
    /** HUD 가까이에 있는 이미지를 이름으로 찾음 */
    public interface Images {
        /** @return PNG 내용. 없으면 null */
        byte[] read(String name) throws IOException;

        /** effects 폴더에 있는 이미지 이름 */
        Set<String> effects();
    }
}
