package io.github.lumpq.snowlib.content;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ItemTexture;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 블록 칸에 얽매이지 않는 3D 장식입니다. 방향을 돌려 설치하고, 앉거나 빛나게 할 수 있습니다.
 * {@code plugins/SnowLibrary/content/furniture}의 yml이나 코드로 만듭니다.
 *
 * <pre>{@code
 * Furniture chair = Furniture.builder(plugin, "chair")
 *         .item(SnowItem.of(Material.PAPER).name("의자").texture(model))
 *         .model(model)
 *         .seat(0, 0.5, 0)
 *         .build();
 * chair.place(block, 180);
 * }</pre>
 *
 * <p>모델은 Item Display, 클릭하는 부분은 Interaction 엔티티이며 둘 다 월드에 저장됩니다. 하나마다 엔티티가 두 개씩 생기므로
 * 수백 개를 한곳에 모으는 용도로는 {@link io.github.lumpq.snowlib.pack.CustomBlock}이 알맞습니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record Furniture(String id) {
    /** 설치할 수 있는 면입니다. */
    public enum Surface {
        /** 블록의 윗면 */
        FLOOR,
        /** 블록의 옆면. 벽을 등지고 설치됨 */
        WALL,
        /** 블록의 아랫면 */
        CEILING
    }

    /**
     * ID로 가구를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 가구
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static Furniture fromId(String id) { return new Furniture(SnowProvider.get().content().resolve("furniture", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("furniture", id); }

    /**
     * 엔티티가 어떤 가구의 일부인지 확인합니다.
     *
     * @param entity 확인할 엔티티
     * @return 가구; 가구가 아니면 {@code null}
     */
    public static Furniture of(Entity entity) { return SnowProvider.get().content().furnitureOf(entity); }

    /**
     * 등록된 모든 가구를 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<Furniture> all() { return SnowProvider.get().content().furniture(); }

    /**
     * 설치된 가구를 드롭 없이 없앱니다. 엔티티를 소유한 스레드에서 호출해야 합니다.
     *
     * @param entity 가구에 속한 엔티티
     * @return 없앴으면 {@code true}; 가구가 아니면 {@code false}
     */
    public static boolean remove(Entity entity) { return SnowProvider.get().content().removeFurniture(entity); }

    /**
     * 코드로 가구를 정의하는 builder를 만듭니다.
     *
     * @param plugin 가구를 소유할 플러그인; 비활성화되면 등록이 해제됨
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /**
     * 설치용 아이템을 만듭니다.
     *
     * @param amount 개수
     * @return 새 아이템
     * @throws IllegalArgumentException 등록되지 않은 가구인 경우
     */
    public ItemStack item(int amount) {
        return SnowProvider.get().content().item(id, amount, null)
                .orElseThrow(() -> new IllegalArgumentException("등록되지 않은 가구: " + id));
    }

    /**
     * 가구를 설치합니다. 블록이 있는 위치를 소유한 스레드에서 호출해야 합니다.
     *
     * @param block 가구가 놓일 칸
     * @param yaw 앞면이 향할 방향(도); 남쪽이 0, 정의된 방향 수에 맞춰 반올림됨
     * @return 클릭할 수 있는 엔티티; 등록되지 않았거나 막는 블록을 놓을 자리가 없으면 {@code null}
     */
    public Entity place(Block block, float yaw) { return SnowProvider.get().content().placeFurniture(this, block, yaw); }

    /**
     * 가구 정의입니다. 보통 {@link #builder(Plugin, String)}를 사용하세요.
     *
     * @param item 설치용 아이템
     * @param model 설치했을 때 보이는 모델
     * @param scale 모델 배율
     * @param offset 모델을 옮길 거리(블록)
     * @param width 클릭할 수 있는 폭(블록)
     * @param height 클릭할 수 있는 높이(블록)
     * @param solid 지나갈 수 없게 막을 칸; 앞면이 북쪽일 때의 상대 좌표
     * @param directions 방향의 수 (4, 8, 16)
     * @param surfaces 설치할 수 있는 면
     * @param seats 앉는 위치; 앞면이 북쪽일 때 칸 바닥 가운데 기준
     * @param light 밝기 0-15
     * @param drop 부수면 나오는 아이템 ID; {@code null}이면 자기 자신, 빈 문자열이면 없음
     * @param amount 나오는 개수
     * @param actions {@code right-click}, {@code place}, {@code break}마다 실행할 액션
     */
    public record Definition(SnowItem item, ItemTexture model, double scale, Vector offset, double width, double height, List<Vector> solid,
                             int directions, Set<Surface> surfaces, List<Vector> seats, int light, String drop, int amount,
                             Map<String, List<String>> actions) {
        /**
         * 내용을 검사합니다.
         *
         * @throws IllegalArgumentException 크기, 방향 수, 밝기가 범위를 벗어난 경우
         */
        public Definition {
            if (!(scale > 0 && scale <= 16)) throw new IllegalArgumentException("scale은 0보다 크고 16 이하여야 합니다: " + scale);
            if (!(width > 0 && width <= 16 && height > 0 && height <= 16)) throw new IllegalArgumentException("클릭할 수 있는 크기는 0보다 크고 16 이하여야 합니다.");
            if (directions != 4 && directions != 8 && directions != 16) throw new IllegalArgumentException("방향 수는 4, 8, 16 중 하나입니다: " + directions);
            if (light < 0 || light > 15) throw new IllegalArgumentException("light는 0부터 15까지입니다: " + light);
            if (surfaces.isEmpty()) throw new IllegalArgumentException("설치할 수 있는 면을 하나 이상 지정하세요.");
        }
    }

    /** 가구 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final List<Vector> solid = new ArrayList<>();
        private final List<Vector> seats = new ArrayList<>();
        private Set<Surface> surfaces = EnumSet.of(Surface.FLOOR);
        private SnowItem item;
        private ItemTexture model;
        private double scale = 1;
        private Vector offset = new Vector();
        private double width = 1;
        private double height = 1;
        private int directions = 8;
        private int light;
        private String drop;
        private int amount = 1;

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * 설치용 아이템을 지정합니다.
         *
         * @param value 아이템 builder
         * @return fluent builder
         */
        public Builder item(SnowItem value) {
            item = value;
            return this;
        }

        /**
         * 설치했을 때 보이는 모델을 지정합니다.
         *
         * @param value 아이템 텍스처나 모델
         * @return fluent builder
         */
        public Builder model(ItemTexture value) {
            model = value;
            return this;
        }

        /**
         * 모델의 배율을 지정합니다. 바닥 가운데를 기준으로 커집니다.
         *
         * @param value 배율
         * @return fluent builder
         */
        public Builder scale(double value) {
            scale = value;
            return this;
        }

        /**
         * 모델을 옮깁니다. 앞면이 북쪽일 때의 방향을 기준으로 합니다.
         *
         * @param x 오른쪽(동쪽) 거리
         * @param y 위쪽 거리
         * @param z 뒤쪽(남쪽) 거리
         * @return fluent builder
         */
        public Builder offset(double x, double y, double z) {
            offset = new Vector(x, y, z);
            return this;
        }

        /**
         * 클릭하고 부술 수 있는 크기를 지정합니다.
         *
         * @param width 폭
         * @param height 높이
         * @return fluent builder
         */
        public Builder hitbox(double width, double height) {
            this.width = width;
            this.height = height;
            return this;
        }

        /**
         * 투명한 방벽으로 막을 칸을 추가합니다. 원점이 아닌 칸을 추가하면 방향이 네 방향으로 제한됩니다.
         *
         * @param x 오른쪽(동쪽) 칸
         * @param y 위쪽 칸
         * @param z 뒤쪽(남쪽) 칸
         * @return fluent builder
         */
        public Builder solid(int x, int y, int z) {
            solid.add(new Vector(x, y, z));
            return this;
        }

        /**
         * 앉을 자리를 추가합니다. 오른쪽 클릭하면 빈자리에 앉습니다.
         *
         * @param x 오른쪽(동쪽) 거리
         * @param y 칸 바닥에서 앉는 면까지의 높이
         * @param z 뒤쪽(남쪽) 거리
         * @return fluent builder
         */
        public Builder seat(double x, double y, double z) {
            seats.add(new Vector(x, y, z));
            return this;
        }

        /**
         * 돌릴 수 있는 방향의 수를 지정합니다.
         *
         * @param value 4, 8 또는 16
         * @return fluent builder
         */
        public Builder directions(int value) {
            directions = value;
            return this;
        }

        /**
         * 설치할 수 있는 면을 지정합니다. 지정하지 않으면 바닥에만 설치됩니다.
         *
         * @param first 설치할 수 있는 면
         * @param more 추가할 면
         * @return fluent builder
         */
        public Builder surfaces(Surface first, Surface... more) {
            surfaces = EnumSet.of(first, more);
            return this;
        }

        /**
         * 밝기를 지정합니다.
         *
         * @param value 0부터 15
         * @return fluent builder
         */
        public Builder light(int value) {
            light = value;
            return this;
        }

        /**
         * 부수면 나오는 아이템을 지정합니다. 지정하지 않으면 자기 자신이 나옵니다.
         *
         * @param item 아이템 ID; 빈 문자열이면 나오지 않음
         * @param amount 개수
         * @return fluent builder
         */
        public Builder drops(String item, int amount) {
            drop = item;
            this.amount = amount;
            return this;
        }

        /**
         * 가구를 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 가구
         * @throws NullPointerException item이나 model을 지정하지 않은 경우
         * @throws IllegalArgumentException 설정이 범위를 벗어나거나 이름에 사용할 수 없는 문자가 있는 경우
         */
        public Furniture build() {
            Objects.requireNonNull(item, "item(...)을 먼저 지정하세요.");
            Objects.requireNonNull(model, "model(...)을 먼저 지정하세요.");
            return SnowProvider.get().content().registerFurniture(plugin, name, new Definition(item, model, scale, offset, width, height,
                    List.copyOf(solid), directions, Set.copyOf(surfaces), List.copyOf(seats), light, drop, amount, Map.of()));
        }
    }
}
