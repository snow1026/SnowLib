package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

import java.awt.image.BufferedImage;
import java.util.Objects;

/**
 * GUI 창 위에 그리는 배경 이미지입니다. {@code SnowGui.texture(...)}로 적용합니다.
 *
 * <pre>{@code
 * GuiTexture shop = GuiTexture.fromPath(plugin, "gui/shop.png");
 * SnowGui.of(plugin, "<gold>상점").rows(6).texture(shop).open(player);
 * }</pre>
 *
 * <p>6줄 상자 창의 크기는 176×222픽셀이며, 이미지는 최대 256×256입니다. 이미지는 창 제목의 특수 문자로 그리므로
 * 아이템보다 뒤에 표시되고, 팩을 적용하지 않은 플레이어에게는 제목 앞에 깨진 문자가 보입니다.
 *
 * <p>{@link #fromId(String)}를 제외한 메서드는 텍스처를 서버 팩에 등록합니다. 첫 빌드가 끝나기 전에 연 창에는 표시되지 않습니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record GuiTexture(String id) implements Texture {
    /**
     * ID로 텍스처를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 텍스처를 뜻함
     * @return 해당 ID의 텍스처
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static GuiTexture fromId(String id) {
        return new GuiTexture(SnowProvider.get().pack().resolveId(id));
    }

    /**
     * 플러그인 data folder의 PNG를 등록합니다. ID는 확장자와 맨 앞의 {@code gui/}를 뺀 경로입니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param path data folder 기준 경로
     * @return 등록된 텍스처
     * @throws IllegalArgumentException PNG가 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static GuiTexture fromPath(Plugin plugin, String path) {
        return builder(plugin, name(path)).source(TextureSource.file(plugin, path)).build();
    }

    /**
     * 플러그인 JAR 안의 PNG를 등록합니다. ID는 {@link #fromPath(Plugin, String)}와 같은 규칙으로 정합니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param path JAR 기준 경로
     * @return 등록된 텍스처
     * @throws IllegalArgumentException PNG가 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static GuiTexture fromResource(Plugin plugin, String path) {
        return builder(plugin, name(path)).source(TextureSource.resource(plugin, path)).build();
    }

    /**
     * 코드로 그린 이미지를 등록합니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param image 사용할 이미지
     * @return 등록된 텍스처
     */
    public static GuiTexture fromImage(Plugin plugin, String name, BufferedImage image) {
        return builder(plugin, name).source(TextureSource.image(image)).build();
    }

    /**
     * 메모리에 있는 PNG를 등록합니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param png PNG 형식의 바이트
     * @return 등록된 텍스처
     */
    public static GuiTexture fromBytes(Plugin plugin, String name, byte[] png) {
        return builder(plugin, name).source(TextureSource.bytes(png)).build();
    }

    /**
     * 위치를 지정해 등록하는 builder를 만듭니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) {
        return new Builder(plugin, name);
    }

    private static String name(String path) {
        return TextureNames.strip(path, "gui/");
    }

    /** GUI 이미지의 원본과 위치를 정하는 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private TextureSource source;
        private Integer x;
        private Integer y;

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * 이미지를 읽을 곳을 지정합니다.
         *
         * @param value 텍스처 source
         * @return fluent builder
         */
        public Builder source(TextureSource value) {
            source = value;
            return this;
        }

        /**
         * 창의 왼쪽 위 모서리를 기준으로 이미지 위치를 옮깁니다. 기본값은 {@code (0, 0)}입니다.
         *
         * @param x 오른쪽으로 옮길 픽셀; 음수면 왼쪽
         * @param y 아래로 옮길 픽셀; 음수면 위쪽
         * @return fluent builder
         */
        public Builder offset(int x, int y) {
            this.x = x;
            this.y = y;
            return this;
        }

        /**
         * 텍스처를 서버 팩에 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 텍스처
         * @throws NullPointerException source를 지정하지 않은 경우
         * @throws IllegalArgumentException PNG가 아니거나 이름에 사용할 수 없는 문자가 있는 경우
         */
        public GuiTexture build() {
            Objects.requireNonNull(source, "source(...)를 먼저 지정하세요.");
            return new GuiTexture(SnowProvider.get().pack().registerGui(plugin, name, source, x, y));
        }
    }
}
