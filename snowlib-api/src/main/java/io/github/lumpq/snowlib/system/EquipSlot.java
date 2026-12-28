package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 반지, 목걸이, 룬처럼 바닐라에 없는 장비 칸입니다. yml에서는 {@code content/slots}에 정의하고, 아이템에는 {@code equip: 이름}을 적습니다.
 *
 * <p>설정: {@code name}, {@code count}(칸 수), {@code icon}(비었을 때의 모양), {@code drop-on-death}
 */
public interface EquipSlot extends SnowEntry {
    /**
     * ID로 장비 칸을 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static EquipSlot fromId(String id) { return SnowProvider.get().systems().entry(EquipSlot.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<EquipSlot> all() { return SnowProvider.get().systems().entries(EquipSlot.class); }

    /**
     * 코드로 장비 칸을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@return 칸 수} */
    int count();

    /**
     * 끼운 아이템을 가져옵니다.
     *
     * @param player 플레이어
     * @return 칸 수만큼의 목록; 빈 칸은 {@code null}
     */
    List<ItemStack> items(Player player);

    /**
     * 칸에 아이템을 넣습니다. 원래 있던 아이템은 사라지므로 먼저 {@link #items}로 확인하세요.
     *
     * @param player 플레이어
     * @param index 0부터 시작하는 칸
     * @param item 아이템; {@code null}이면 비움
     */
    void set(Player player, int index, ItemStack item);

    /**
     * 이 칸에 넣을 수 있는 아이템인지 확인합니다.
     *
     * @param item 아이템
     * @return 아이템의 {@code equip}에 이 칸이 있으면 {@code true}
     */
    boolean accepts(ItemStack item);

    /** {@link EquipSlot}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<EquipSlot, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, EquipSlot.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 칸의 개수를 정합니다.
         *
         * @param count 칸의 개수
         * @return 이 builder
         */
        public Builder count(int count) { return set("count", count); }

        /**
         * 비었을 때 보일 아이템을 정합니다.
         *
         * @param item 바닐라 이름이나 커스텀 아이템 ID
         * @return 이 builder
         */
        public Builder icon(String item) { return set("icon", item); }

        /**
         * 죽으면 떨어뜨립니다.
         *
         * @return 이 builder
         */
        public Builder dropOnDeath() { return set("drop-on-death", true); }
    }
}
