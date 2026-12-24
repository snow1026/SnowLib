package io.github.lumpq.snowlib.pack;

/**
 * 서버 리소스팩에 들어 있는 텍스처나 모델을 가리키는 값입니다. 종류마다 하위 타입이 있습니다.
 *
 * <p>이미지 자체가 아니라 {@code namespace:path} ID만 가지므로 상수로 두고 공유해도 됩니다.
 *
 * @see ItemTexture
 * @see BlockTexture
 * @see GuiTexture
 * @see ArmorTexture
 * @see MobTexture
 * @see FontTexture
 * @see ParticleTexture
 * @see VanillaTexture
 */
public sealed interface Texture permits ItemTexture, BlockTexture, GuiTexture, ArmorTexture, MobTexture,
        FontTexture, ParticleTexture, VanillaTexture {
    /**
     * 팩 안에서 이 텍스처를 구분하는 ID를 반환합니다.
     *
     * @return {@code namespace:path} 형식의 ID
     */
    String id();
}
