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
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@return 세트에 드는 아이템의 ID} */
    List<String> items();

    /**
     * 지금 착용한 종류의 수를 셉니다. 같은 아이템은 한 번만 셉니다.
     *
     * @param player 플레이어
     * @return 착용한 수
     */
    int worn(Player player);

    /** {@link ItemSet}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<ItemSet, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, ItemSet.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 세트에 속하는 아이템을 정합니다.
         *
         * @param ids 커스텀 아이템 ID
         * @return 이 builder
         */
        public Builder items(String... ids) { return list("items", (Object[]) ids); }

        /**
         * 갖춘 개수마다의 보너스를 정합니다.
         *
         * @param count 갖춘 개수
         * @param stats 능력치의 이름과 값
         * @param lore 아이템에 표시할 설명
         * @return 이 builder
         */
        public Builder bonus(int count, java.util.Map<String, ?> stats, String... lore) { return set("bonuses." + count + ".stats", stats).list("bonuses." + count + ".lore", (Object[]) lore); }
    }
}
