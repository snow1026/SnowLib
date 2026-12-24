package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

/**
 * 하늘, 날씨, 화면 요소, 그림처럼 전용 타입이 없는 바닐라 텍스처를 그대로 교체합니다.
 *
 * <pre>{@code
 * VanillaTexture.replace(plugin, "environment/clouds", TextureSource.file(plugin, "clouds.png"));
 * }</pre>
 *
 * <p>바닐라 텍스처의 경로는 Minecraft 버전마다 다를 수 있습니다. 경로가 틀리면 아무 변화가 없습니다.
 *
 * @param id {@code minecraft:경로} 형식의 ID
 */
@SuppressWarnings("unused")
public record VanillaTexture(String id) implements Texture {
    /**
     * 바닐라 텍스처를 교체합니다.
     *
     * @param plugin 이미지를 소유할 플러그인
     * @param path {@code assets/minecraft/textures/} 아래 경로; 확장자는 생략
     * @param source 사용할 PNG
     * @return 등록된 텍스처
     * @throws IllegalArgumentException PNG가 아니거나 경로에 사용할 수 없는 문자가 있는 경우
     * @throws IllegalStateException 다른 플러그인이 이미 같은 텍스처를 바꾼 경우
     */
    public static VanillaTexture replace(Plugin plugin, String path, TextureSource source) {
        return new VanillaTexture(SnowProvider.get().pack().registerVanilla(plugin, path, source));
    }
}
