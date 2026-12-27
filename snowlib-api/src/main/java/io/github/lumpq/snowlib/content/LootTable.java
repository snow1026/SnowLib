package io.github.lumpq.snowlib.content;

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
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 테이블을 뜻함
     * @return 해당 ID의 테이블
     */
    public static LootTable fromId(String id) { return new LootTable(SnowProvider.get().pack().resolveId(id)); }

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
}
