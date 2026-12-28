package io.github.lumpq.snowlib.trade;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 두 사람이 모두 준비해 물건을 바꾸기 직전에 호출됩니다. 취소하면 각자의 물건을 돌려받고 거래가 끝납니다. 기록을 남길 때도 씁니다. */
@SuppressWarnings("unused")
public final class TradeEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player first;
    private final Player second;
    private final List<ItemStack> firstItems;
    private final List<ItemStack> secondItems;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다.
     *
     * @param first 한쪽
     * @param second 다른 쪽
     * @param firstItems first가 내놓은 것
     * @param secondItems second가 내놓은 것
     */
    public TradeEvent(Player first, Player second, List<ItemStack> firstItems, List<ItemStack> secondItems) {
        this.first = first;
        this.second = second;
        this.firstItems = firstItems;
        this.secondItems = secondItems;
    }

    /** {@return 한쪽} */
    public Player getFirst() { return first; }

    /** {@return 다른 쪽} */
    public Player getSecond() { return second; }

    /** {@return first가 내놓은 것의 복사본} */
    public List<ItemStack> getFirstItems() { return firstItems.stream().map(ItemStack::clone).toList(); }

    /** {@return second가 내놓은 것의 복사본} */
    public List<ItemStack> getSecondItems() { return secondItems.stream().map(ItemStack::clone).toList(); }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return Bukkit이 쓰는 핸들러 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
