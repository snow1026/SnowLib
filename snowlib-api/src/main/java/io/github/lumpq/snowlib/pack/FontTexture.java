package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

/**
 * 채팅, 이름, 제목 등 모든 텍스트에 글자처럼 넣는 작은 이미지입니다.
 *
 * <pre>{@code
 * FontTexture coin = FontTexture.fromPath(plugin, "font/coin.png");
 * SnowText.of("<coin> 100원").raw("coin", coin.text()).send(player);
 * }</pre>
 *
 * <p>템플릿에 {@code <glyph:myplugin:coin>}을 바로 적어도 됩니다. SnowLibrary 폴더의 이미지는 {@code <glyph:coin>}입니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record FontTexture(String id) implements Texture {
    /**
     * ID로 이미지를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 이미지를 뜻함
     * @return 해당 ID의 이미지
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static FontTexture fromId(String id) {
        return new FontTexture(SnowProvider.get().pack().resolveId(id));
    }

    /**
     * 플러그인 data folder의 PNG를 등록합니다. ID는 확장자와 맨 앞의 {@code font/}를 뺀 경로입니다.
     * 크기는 같은 이름의 yml을 따르며, 없으면 높이 9, ascent 8입니다.
     *
     * @param plugin 이미지를 소유할 플러그인
     * @param path data folder 기준 경로
     * @return 등록된 이미지
     * @throws IllegalArgumentException PNG가 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static FontTexture fromPath(Plugin plugin, String path) {
        return new FontTexture(SnowProvider.get().pack()
                .registerIcon(plugin, TextureNames.strip(path, "font/"), TextureSource.file(plugin, path), null, null));
    }

    /**
     * 플러그인 JAR 안의 PNG를 등록합니다. 규칙은 {@link #fromPath(Plugin, String)}와 같습니다.
     *
     * @param plugin 이미지를 소유할 플러그인
     * @param path JAR 기준 경로
     * @return 등록된 이미지
     * @throws IllegalArgumentException PNG가 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static FontTexture fromResource(Plugin plugin, String path) {
        return new FontTexture(SnowProvider.get().pack()
                .registerIcon(plugin, TextureNames.strip(path, "font/"), TextureSource.resource(plugin, path), null, null));
    }

    /**
     * 크기를 지정해 등록합니다.
     *
     * @param plugin 이미지를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param source PNG를 읽을 곳
     * @param height 화면에 그릴 높이(픽셀); 글자의 높이는 약 8
     * @param ascent 글자 기준선에서 위로 올라가는 높이; {@code height} 이하
     * @return 등록된 이미지
     * @throws IllegalArgumentException PNG가 아니거나 크기 또는 이름이 잘못된 경우
     */
    public static FontTexture from(Plugin plugin, String name, TextureSource source, int height, int ascent) {
        return new FontTexture(SnowProvider.get().pack().registerIcon(plugin, name, source, height, ascent));
    }

    /**
     * 텍스트에 넣을 MiniMessage 조각을 반환합니다. {@code SnowText.raw(...)}로 넣어야 합니다.
     *
     * @return 이미지를 표시하는 MiniMessage; 아직 팩에 없으면 빈 문자열
     */
    public String text() {
        return SnowProvider.get().pack().icon(this);
    }
}
