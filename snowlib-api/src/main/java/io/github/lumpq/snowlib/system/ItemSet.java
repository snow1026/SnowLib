package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 함께 착용하면 보너스를 주는 아이템 묶음입니다. yml에서는 {@code content/sets}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code items}(아이템 ID 목록), {@code bonuses}(개수: {@code stats}, {@code abilities}, {@code lore})
 */
public interface ItemSet extends SnowEntry {
    /**
     * ID로 세트를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static ItemSet fromId(String id) { return SnowProvider.get().systems().entry(ItemSet.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<ItemSet> all() { return SnowProvider.get().systems().entries(ItemSet.class); }

    /**
     * 코드로 세트를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static EntryBuilder<ItemSet> builder(Plugin plugin, String name) { return new EntryBuilder<>(plugin, ItemSet.class, name); }

    /** {@return 세트에 드는 아이템의 ID} */
    List<String> items();

    /**
     * 지금 착용한 종류의 수를 셉니다. 같은 아이템은 한 번만 셉니다.
     *
     * @param player 플레이어
     * @return 착용한 수
     */
    int worn(Player player);
}
