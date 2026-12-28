package io.github.lumpq.snowlib.content;

import java.util.Map;
import org.bukkit.plugin.Plugin;
import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * 확률에 따라 아이템을 고르는 드롭 테이블입니다. {@code plugins/SnowLibrary/content/loot}의 yml로 만듭니다.
 *
 * <p>새 블록, 가구, 커스텀 몹의 드롭에는 {@code loot:이름}으로 적습니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record LootTable(String id) {
    /**
     * ID로 드롭 테이블을 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 테이블
     */
    public static LootTable fromId(String id) { return new LootTable(SnowProvider.get().content().resolve("loot", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("loot", id); }

    /**
     * 등록된 모든 드롭 테이블을 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<LootTable> all() { return SnowProvider.get().content().lootTables(); }

    /**
     * 아이템을 뽑습니다.
     *
     * @param player 조건과 치환자에 쓸 플레이어; {@code null} 가능
     * @param tool 행운, 약탈, 섬세한 손길을 확인할 도구; {@code null} 가능
     * @return 뽑힌 아이템; 없거나 등록되지 않은 테이블이면 빈 목록
     */
    public List<ItemStack> roll(Player player, ItemStack tool) { return SnowProvider.get().content().loot(this, player, tool); }

    /**
     * 코드로 드롭 테이블을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@link LootTable}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    public static final class Builder extends ContentBuilder<LootTable, Builder> {
        private Builder(Plugin plugin, String name) {
            super(plugin, "loot", name, LootTable::new);
        }

        /**
         * 뽑는 횟수를 정합니다.
         *
         * @param min 최소
         * @param max 최대
         * @return 이 builder
         */
        public Builder rolls(int min, int max) { return set("rolls", min + "-" + max); }

        /**
         * 따로따로 확률로 나오는 아이템을 더합니다.
         *
         * @param item 재료, 커스텀 아이템의 ID나 {@code loot:다른테이블}
         * @param min 최소 개수
         * @param max 최대 개수
         * @param percent 확률(%)
         * @return 이 builder
         */
        public Builder chance(String item, int min, int max, double percent) { return add("entries", Map.of("item", item, "amount", min + "-" + max, "chance", percent)); }

        /**
         * 비중으로 겨뤄 하나만 나오는 아이템을 더합니다.
         *
         * @param item 재료, 커스텀 아이템의 ID나 {@code loot:다른테이블}
         * @param min 최소 개수
         * @param max 최대 개수
         * @param weight 비중
         * @return 이 builder
         */
        public Builder weighted(String item, int min, int max, double weight) { return add("entries", Map.of("item", item, "amount", min + "-" + max, "weight", weight)); }

        /**
         * yml의 {@code entries}와 같은 설정으로 더합니다.
         *
         * @param settings {@code item}, {@code amount}, {@code fortune}, {@code if} 같은 설정
         * @return 이 builder
         */
        public Builder entry(Map<String, ?> settings) { return add("entries", settings); }

        /**
         * 경험치를 정합니다.
         *
         * @param min 최소
         * @param max 최대
         * @return 이 builder
         */
        public Builder experience(int min, int max) { return set("experience", min + "-" + max); }

        /**
         * 바닐라 상자나 몹의 드롭에도 더합니다.
         *
         * @param tables {@code chests/simple_dungeon} 같은 바닐라 테이블
         * @return 이 builder
         */
        public Builder vanilla(String... tables) { return add("vanilla", (Object[]) tables); }
    }
}
