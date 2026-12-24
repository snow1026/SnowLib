package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Material;
import org.bukkit.plugin.Plugin;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 아이템의 2D 텍스처 또는 3D 모델입니다. {@code SnowItem.texture(...)}로 아이템에 적용합니다.
 *
 * <pre>{@code
 * // plugins/MyPlugin/items/ruby_sword.png → myplugin:ruby_sword
 * ItemTexture ruby = ItemTexture.fromPath(plugin, "items/ruby_sword.png");
 * SnowItem.of(Material.DIAMOND_SWORD).texture(ruby).give(player);
 * }</pre>
 *
 * <p>{@link #fromId(String)}를 제외한 메서드는 텍스처를 서버 팩에 등록합니다. 플러그인의 {@code onEnable()}에서 호출하면
 * 서버 시작 후 첫 빌드에 포함됩니다. 그 뒤에 등록했다면 {@link SnowPack#build()}를 호출하고 팩을 다시 보내야 보입니다.
 *
 * <p>1.21.3 미만 서버에서는 {@link Builder#materials(Material...)}로 지정한 재료(기본값 종이)에서만 모양이 바뀝니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record ItemTexture(String id) implements Texture {
    /**
     * ID로 텍스처를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 텍스처를 뜻함
     * @return 해당 ID의 텍스처
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static ItemTexture fromId(String id) {
        return new ItemTexture(SnowProvider.get().pack().resolveId(id));
    }

    /**
     * 플러그인 data folder의 PNG, 모델 JSON 또는 bbmodel을 등록합니다. ID는 확장자와 맨 앞의 {@code items/}를 뺀 경로입니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param path data folder 기준 경로
     * @return 등록된 텍스처
     * @throws IllegalArgumentException 지원하지 않는 확장자이거나 경로를 ID로 쓸 수 없는 경우
     */
    public static ItemTexture fromPath(Plugin plugin, String path) {
        return builder(plugin, name(path)).source(TextureSource.file(plugin, path)).build();
    }

    /**
     * 플러그인 JAR 안의 PNG, 모델 JSON 또는 bbmodel을 등록합니다. ID는 {@link #fromPath(Plugin, String)}와 같은 규칙으로 정합니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param path JAR 기준 경로
     * @return 등록된 텍스처
     * @throws IllegalArgumentException 지원하지 않는 확장자이거나 경로를 ID로 쓸 수 없는 경우
     */
    public static ItemTexture fromResource(Plugin plugin, String path) {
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
    public static ItemTexture fromImage(Plugin plugin, String name, BufferedImage image) {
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
    public static ItemTexture fromBytes(Plugin plugin, String name, byte[] png) {
        return builder(plugin, name).source(TextureSource.bytes(png)).build();
    }

    /**
     * 세부 설정을 지정해 등록하는 builder를 만듭니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) {
        return new Builder(plugin, name);
    }

    private static String name(String path) {
        return TextureNames.strip(path, "items/");
    }

    /** 아이템 텍스처의 원본과 표시 방법을 정하는 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private TextureSource source;
        private Boolean handheld;
        private List<Material> materials;

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * 이미지나 모델을 읽을 곳을 지정합니다.
         *
         * @param value 텍스처 source
         * @return fluent builder
         */
        public Builder source(TextureSource value) {
            source = value;
            return this;
        }

        /**
         * 검이나 도구처럼 손에 쥔 모습으로 표시합니다. 모델을 직접 제공했다면 무시됩니다.
         *
         * @return fluent builder
         */
        public Builder handheld() {
            handheld = true;
            return this;
        }

        /**
         * 1.21.3 미만 서버에서 이 텍스처를 쓸 재료를 지정합니다. 그 이상에서는 모든 재료에 쓸 수 있으므로 무시됩니다.
         *
         * <p>활·방패·갑옷·블록처럼 전용 모델이 있는 재료는 사용할 수 없습니다.
         *
         * @param values 재료 목록
         * @return fluent builder
         */
        public Builder materials(Material... values) {
            materials = List.copyOf(Arrays.asList(values));
            return this;
        }

        /**
         * 텍스처를 서버 팩에 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 텍스처
         * @throws NullPointerException source를 지정하지 않은 경우
         * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있는 경우
         */
        public ItemTexture build() {
            Objects.requireNonNull(source, "source(...)를 먼저 지정하세요.");
            return new ItemTexture(SnowProvider.get().pack().registerItem(plugin, name, source, handheld, materials));
        }
    }
}
