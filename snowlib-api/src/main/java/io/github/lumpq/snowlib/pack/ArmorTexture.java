package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

import java.util.function.Function;

/**
 * 플레이어나 몹이 입었을 때 보이는 갑옷 텍스처입니다. {@code SnowItem.armor(...)}로 적용합니다.
 *
 * <pre>{@code
 * // plugins/MyPlugin/armor/ruby_layer_1.png, ruby_layer_2.png
 * ArmorTexture ruby = ArmorTexture.fromPath(plugin, "armor/ruby");
 * SnowItem.of(Material.DIAMOND_CHESTPLATE).armor(ruby).give(player);
 * }</pre>
 *
 * <p>1.21.3 이상에서만 동작합니다. 인벤토리에서 보이는 아이콘은 바뀌지 않으므로 필요하면
 * {@code SnowItem.texture(...)}를 함께 사용하세요.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record ArmorTexture(String id) implements Texture {
    /**
     * ID로 텍스처를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 텍스처를 뜻함
     * @return 해당 ID의 텍스처
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static ArmorTexture fromId(String id) {
        return new ArmorTexture(SnowProvider.get().pack().resolveId(id));
    }

    /**
     * 플러그인 data folder의 갑옷 텍스처를 등록합니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param path {@code _layer_1.png}, {@code _layer_2.png}, {@code _wings.png}를 뺀 경로; 일부 파일은 없어도 됨
     * @return 등록된 텍스처
     */
    public static ArmorTexture fromPath(Plugin plugin, String path) {
        return parts(plugin, path, file -> TextureSource.file(plugin, file));
    }

    /**
     * 플러그인 JAR 안의 갑옷 텍스처를 등록합니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param path {@code _layer_1.png}, {@code _layer_2.png}, {@code _wings.png}를 뺀 경로; 일부 파일은 없어도 됨
     * @return 등록된 텍스처
     */
    public static ArmorTexture fromResource(Plugin plugin, String path) {
        return parts(plugin, path, file -> TextureSource.resource(plugin, file));
    }

    /**
     * 부분마다 다른 source를 지정하는 builder를 만듭니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) {
        return new Builder(plugin, name);
    }

    private static ArmorTexture parts(Plugin plugin, String path, Function<String, TextureSource> source) {
        return builder(plugin, TextureNames.strip(path, "armor/")).body(source.apply(path + "_layer_1.png"))
                .leggings(source.apply(path + "_layer_2.png")).wings(source.apply(path + "_wings.png")).build();
    }

    /** 갑옷 텍스처 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private TextureSource body;
        private TextureSource leggings;
        private TextureSource wings;

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * 투구, 흉갑, 신발에 쓰는 이미지(바닐라의 layer 1)를 지정합니다.
         *
         * @param value PNG source
         * @return fluent builder
         */
        public Builder body(TextureSource value) {
            body = value;
            return this;
        }

        /**
         * 레깅스에 쓰는 이미지(바닐라의 layer 2)를 지정합니다.
         *
         * @param value PNG source
         * @return fluent builder
         */
        public Builder leggings(TextureSource value) {
            leggings = value;
            return this;
        }

        /**
         * 겉날개에 쓰는 이미지를 지정합니다.
         *
         * @param value PNG source
         * @return fluent builder
         */
        public Builder wings(TextureSource value) {
            wings = value;
            return this;
        }

        /**
         * 텍스처를 서버 팩에 등록합니다.
         *
         * @return 등록된 텍스처
         * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있거나 아무 이미지도 지정하지 않은 경우
         */
        public ArmorTexture build() {
            return new ArmorTexture(SnowProvider.get().pack().registerArmor(plugin, name, body, leggings, wings));
        }
    }
}
