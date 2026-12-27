package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;

/** 추가 장비 칸의 아이템이 바뀐 뒤에 호출됩니다. */
public final class EquipmentChangeEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final EquipSlot slot;
    private final int index;
    private final ItemStack item;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param slot 칸의 종류
     * @param index 0부터 시작하는 칸
     * @param item 새 아이템; 비었으면 {@code null}
     */
    public EquipmentChangeEvent(Player player, EquipSlot slot, int index, ItemStack item) {
        super(player);
        this.slot = slot;
        this.index = index;
        this.item = item;
    }

    /** {@return 칸의 종류} */
    public EquipSlot getSlot() { return slot; }

    /** {@return 0부터 시작하는 칸} */
    public int getIndex() { return index; }

    /** {@return 새 아이템; 비었으면 {@code null}} */
    public ItemStack getItem() { return item; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
