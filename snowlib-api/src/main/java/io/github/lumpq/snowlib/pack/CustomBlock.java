package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Objects;

/**
 * 바닐라 블록을 바꾸지 않고 추가하는 새 블록입니다. 노트블록의 쓰이지 않는 상태를 빌려 표시합니다.
 *
 * <pre>{@code
 * CustomBlock ruby = CustomBlock.fromPath(plugin, "custom-blocks/ruby_ore.png");
 * player.getInventory().addItem(ruby.item(16));   // 손에 들고 설치하는 아이템
 * ruby.place(block);                              // 코드로 설치
 * if (ruby.equals(CustomBlock.at(block))) { ... }
 * }</pre>
 *
 * <p>서버 전체에서 350개까지 만들 수 있습니다. 피스톤으로 밀 수 없고, 단단함과 도구를
 * 정하지 않으면 노트블록과 같습니다. 설치, 파괴, 클릭은 {@link CustomBlockPlaceEvent}, {@link CustomBlockBreakEvent},
 * {@link CustomBlockInteractEvent}로 처리합니다.
 * 블록의 종류는 청크에 저장되므로 다른 플러그인이 노트블록 상태만 복사하면 모양은 같아도 새 블록으로 취급되지 않습니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record CustomBlock(String id) {
    /**
     * ID로 블록을 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 블록을 뜻함
     * @return 해당 ID의 블록
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static CustomBlock fromId(String id) {
        return new CustomBlock(SnowProvider.get().pack().resolveId(id));
    }

    /**
     * 플러그인 data folder의 PNG 또는 모델로 블록을 등록합니다. ID는 확장자와 맨 앞의 {@code custom-blocks/}를 뺀 경로이며,
     * 이름, 드롭, 단단함 같은 설정은 같은 이름의 yml을 따릅니다.
     *
     * @param plugin 블록을 소유할 플러그인
     * @param path data folder 기준 경로
     * @return 등록된 블록
     * @throws IllegalArgumentException 지원하지 않는 파일이거나 경로를 ID로 쓸 수 없는 경우
     */
    public static CustomBlock fromPath(Plugin plugin, String path) {
        return register(plugin, TextureNames.strip(path, "custom-blocks/"), TextureSource.file(plugin, path), null);
    }

    /**
     * 플러그인 JAR 안의 PNG 또는 모델로 블록을 등록합니다. 규칙은 {@link #fromPath(Plugin, String)}와 같습니다.
     *
     * @param plugin 블록을 소유할 플러그인
     * @param path JAR 기준 경로
     * @return 등록된 블록
     * @throws IllegalArgumentException 지원하지 않는 파일이거나 경로를 ID로 쓸 수 없는 경우
     */
    public static CustomBlock fromResource(Plugin plugin, String path) {
        return register(plugin, TextureNames.strip(path, "custom-blocks/"), TextureSource.resource(plugin, path), null);
    }

    /**
     * 이름과 드롭을 코드로 정하는 builder를 만듭니다.
     *
     * @param plugin 블록을 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) {
        return new Builder(plugin, name);
    }

    /**
     * 그 자리에 있는 새 블록을 확인합니다. 블록이 있는 위치를 소유한 스레드에서 호출해야 합니다.
     *
     * @param block 확인할 블록
     * @return 새 블록; 바닐라 블록이면 {@code null}
     */
    public static CustomBlock at(Block block) {
        return SnowProvider.get().pack().customBlockAt(block);
    }

    /**
     * 이 블록을 설치하는 아이템을 만듭니다.
     *
     * @param amount 개수
     * @return 설치용 아이템
     */
    public ItemStack item(int amount) {
        return SnowProvider.get().pack().customBlockItem(this, amount);
    }

    /**
     * 그 자리의 블록을 이 블록으로 바꿉니다. 블록이 있는 위치를 소유한 스레드에서 호출해야 합니다.
     *
     * @param block 바꿀 위치
     * @return 설치했으면 {@code true}; 아직 팩에 없는 블록이면 {@code false}
     */
    public boolean place(Block block) {
        return SnowProvider.get().pack().placeCustomBlock(block, this);
    }

    private static CustomBlock register(Plugin plugin, String name, TextureSource source, Options options) {
        return new CustomBlock(SnowProvider.get().pack().registerCustomBlock(plugin, name, source, options));
    }

    /**
     * 블록의 이름, 드롭, 캐기 설정입니다.
     *
     * @param name 아이템 이름(MiniMessage); {@code null}이면 등록 이름
     * @param drop 부수면 나오는 아이템 ID; {@code null}이면 자기 자신, 빈 문자열이면 없음
     * @param amount 나오는 개수
     * @param randomRotation 위치마다 가로 방향을 무작위로 돌릴지 여부
     * @param hardness 바닐라 기준 단단함; {@code null}이면 노트블록과 같음
     * @param tools 빨리 캘 수 있는 도구 종류나 재료 이름; 비면 노트블록과 같음
     * @param tier 드롭에 필요한 도구 등급; {@code null}이면 아무 도구나 됨
     * @param requireTool 알맞은 도구로 캐야만 드롭되는지 여부
     * @param light 밝기 0-15
     */
    public record Options(String name, String drop, int amount, boolean randomRotation, Double hardness, List<String> tools, String tier,
                          boolean requireTool, int light) {}

    /** 새 블록 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private TextureSource source;
        private String display;
        private String drop;
        private int amount = 1;
        private boolean randomRotation;
        private Double hardness;
        private List<String> tools = List.of();
        private String tier;
        private boolean requireTool;
        private int light;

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
         * 아이템 이름을 지정합니다.
         *
         * @param mini MiniMessage 이름
         * @return fluent builder
         */
        public Builder name(String mini) {
            display = mini;
            return this;
        }

        /**
         * 부수었을 때 나올 아이템을 지정합니다. 지정하지 않으면 자기 자신이 나옵니다.
         *
         * @param material 나올 재료; {@link Material#AIR}면 아무것도 나오지 않음
         * @param amount 개수
         * @return fluent builder
         */
        public Builder drops(Material material, int amount) { return drops(material.isAir() ? "" : material.getKey().getKey(), amount); }

        /**
         * 부수었을 때 나올 아이템을 ID로 지정합니다.
         *
         * @param item {@code diamond}나 {@code snowlib:ruby} 형식의 ID; 빈 문자열이면 아무것도 나오지 않음
         * @param amount 개수
         * @return fluent builder
         */
        public Builder drops(String item, int amount) {
            drop = item;
            this.amount = amount;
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
         * 단단함을 지정합니다. 바닐라의 돌은 1.5, 다이아몬드 광석은 3, 흑요석은 50입니다.
         *
         * @param value 0보다 큰 값
         * @return fluent builder
         */
        public Builder hardness(double value) {
            hardness = value;
            return this;
        }

        /**
         * 빨리 캘 수 있는 도구를 지정합니다.
         *
         * @param values {@code pickaxe}, {@code axe}, {@code shovel}, {@code hoe} 같은 종류나 재료 이름
         * @return fluent builder
         */
        public Builder tools(String... values) {
            tools = List.of(values);
            return this;
        }

        /**
         * {@link #tools(String...)}로 지정한 도구로 캐야만 아이템이 나오게 합니다.
         *
         * @param tier 필요한 등급 {@code wooden}, {@code stone}, {@code iron}, {@code diamond}, {@code netherite}; {@code null}이면 등급을 보지 않음
         * @return fluent builder
         */
        public Builder requireTool(String tier) {
            requireTool = true;
            this.tier = tier;
            return this;
        }

        /**
         * 밝기를 지정합니다. 블록에 붙은 빈칸에 보이지 않는 빛 블록을 놓아 밝힙니다.
         *
         * @param value 0부터 15
         * @return fluent builder
         */
        public Builder light(int value) {
            light = value;
            return this;
        }

        /**
         * 블록을 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 블록
         * @throws NullPointerException source를 지정하지 않은 경우
         * @throws IllegalArgumentException 지원하지 않는 파일이거나 이름에 사용할 수 없는 문자가 있는 경우
         */
        public CustomBlock build() {
            Objects.requireNonNull(source, "source(...)를 먼저 지정하세요.");
            return register(plugin, name, source, new Options(display, drop, amount, randomRotation, hardness, tools, tier, requireTool, light));
        }
    }
}
