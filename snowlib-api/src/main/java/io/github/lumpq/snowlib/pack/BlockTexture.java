package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Material;
import org.bukkit.plugin.Plugin;

/**
 * 바닐라 블록의 모양을 바꾸는 텍스처 또는 모델입니다.
 *
 * <pre>{@code
 * BlockTexture.builder(plugin, "ruby_block")
 *         .source(TextureSource.file(plugin, "blocks/ruby_block.png"))
 *         .replaces(Material.REDSTONE_BLOCK)
 *         .register();
 * }</pre>
 *
 * <p>서버에 있는 그 블록 전체의 모양이 바뀝니다. 기존 블록을 그대로 둔 채 새 블록을 추가하는 기능은 아닙니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record BlockTexture(String id) implements Texture {
    /**
     * ID로 텍스처를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 텍스처를 뜻함
     * @return 해당 ID의 텍스처
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static BlockTexture fromId(String id) {
        return new BlockTexture(SnowProvider.get().pack().resolveId(id));
    }

    /**
     * 적용할 블록과 변형을 정하는 builder를 만듭니다.
     *
     * @param plugin 텍스처를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) {
        return new Builder(plugin, name);
    }

    /**
     * 블록 모양의 적용 방법입니다.
     *
     * @param blocks 모양을 바꿀 블록
     * @param alternatives 위치마다 무작위로 섞을 다른 텍스처
     * @param states 블록 상태별 회전
     * @param randomRotation 위치마다 가로 방향을 무작위로 돌릴지 여부
     */
    public record Options(List<Material> blocks, List<BlockTexture> alternatives, Map<String, Rotation> states, boolean randomRotation) {}

    /**
     * 블록 모델의 회전입니다. 90도 단위만 사용할 수 있습니다.
     *
     * @param x 위아래로 넘기는 각도
     * @param y 가로로 돌리는 각도
     */
    public record Rotation(int x, int y) {
        /**
         * 90도 단위인지 확인합니다.
         *
         * @throws IllegalArgumentException 90의 배수가 아닌 경우
         */
        public Rotation {
            if (x % 90 != 0 || y % 90 != 0) throw new IllegalArgumentException("블록 회전은 90도 단위여야 합니다: " + x + ", " + y);
        }
    }

    /** 블록 텍스처 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final List<Material> blocks = new ArrayList<>();
        private final List<BlockTexture> alternatives = new ArrayList<>();
        private final Map<String, Rotation> states = new LinkedHashMap<>();
        private TextureSource source;
        private boolean randomRotation;

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * PNG 또는 모델을 읽을 곳을 지정합니다. PNG는 여섯 면에 같은 이미지로 적용됩니다.
         *
         * @param value 텍스처 source
         * @return fluent builder
         */
        public Builder source(TextureSource value) {
            source = value;
            return this;
        }

        /**
         * 모양을 바꿀 블록을 추가합니다.
         *
         * @param values 블록 재료
         * @return fluent builder
         * @throws IllegalArgumentException 블록이 아닌 재료가 있는 경우
         */
        public Builder replaces(Material... values) {
            for (Material value : values) {
                if (!value.isBlock()) throw new IllegalArgumentException("블록이 아닙니다: " + value);
                blocks.add(value);
            }
            return this;
        }

        /**
         * 위치마다 이 텍스처와 무작위로 섞어 보여 줄 텍스처를 추가합니다.
         *
         * @param values 함께 등록한 다른 블록 텍스처
         * @return fluent builder
         */
        public Builder alternatives(BlockTexture... values) {
            alternatives.addAll(Arrays.asList(values));
            return this;
        }

        /**
         * 특정 블록 상태에서의 회전을 지정합니다. 하나라도 지정하면 그 블록이 가질 수 있는 모든 상태를 지정해야 하며,
         * 빠진 상태는 깨진 모델로 보입니다. 지정하지 않으면 모든 상태에 같은 모델을 씁니다.
         *
         * @param state blockstate 조건(예: {@code "facing=north,lit=false"})
         * @param x 위아래로 넘기는 각도(90도 단위)
         * @param y 가로로 돌리는 각도(90도 단위)
         * @return fluent builder
         * @throws IllegalArgumentException 각도가 90의 배수가 아닌 경우
         */
        public Builder state(String state, int x, int y) {
            states.put(state, new Rotation(x, y));
            return this;
        }

        /**
         * 위치마다 가로 방향을 무작위로 돌려 반복되는 무늬를 줄입니다.
         *
         * @return fluent builder
         */
        public Builder randomRotation() {
            randomRotation = true;
            return this;
        }

        /**
         * 텍스처를 서버 팩에 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 텍스처
         * @throws NullPointerException source를 지정하지 않은 경우
         * @throws IllegalStateException {@link #replaces(Material...)}를 호출하지 않은 경우
         */
        public BlockTexture register() {
            Objects.requireNonNull(source, "source(...)를 먼저 지정하세요.");
            if (blocks.isEmpty()) throw new IllegalStateException("replaces(...)로 모양을 바꿀 블록을 지정하세요.");
            Options options = new Options(List.copyOf(blocks), List.copyOf(alternatives), new LinkedHashMap<>(states), randomRotation);
            return new BlockTexture(SnowProvider.get().pack().registerBlock(plugin, name, source, options));
        }
    }
}
