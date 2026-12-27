package io.github.lumpq.snowlib.content;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 플레이어가 가구를 부수기 직전에 호출됩니다. 나올 아이템을 바꾸거나 취소할 수 있습니다. */
@SuppressWarnings("unused")
public final class FurnitureBreakEvent extends EntityEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final Furniture furniture;
    private final List<ItemStack> drops;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param entity 가구의 클릭할 수 있는 엔티티
     * @param player 플레이어
     * @param furniture 가구의 종류
     * @param drops 나올 아이템
     */
    public FurnitureBreakEvent(Entity entity, Player player, Furniture furniture, List<ItemStack> drops) {
        super(entity);
        this.player = player;
        this.furniture = furniture;
        this.drops = drops;
    }

    /** {@return 플레이어} */
    public Player getPlayer() { return player; }

    /** {@return 가구의 종류} */
    public Furniture getFurniture() { return furniture; }

    /** {@return 나올 아이템; 직접 바꿀 수 있으며 크리에이티브이면 비어 있음} */
    public List<ItemStack> getDrops() { return drops; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
