package io.github.lumpq.snowlib.content;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityEvent;

/** 플레이어가 가구를 오른쪽 클릭했을 때 호출됩니다. 취소하면 앉거나 정의된 동작을 실행하지 않습니다. */
@SuppressWarnings("unused")
public final class FurnitureInteractEvent extends EntityEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final Furniture furniture;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param entity 가구의 클릭할 수 있는 엔티티
     * @param player 플레이어
     * @param furniture 가구의 종류
     */
    public FurnitureInteractEvent(Entity entity, Player player, Furniture furniture) {
        super(entity);
        this.player = player;
        this.furniture = furniture;
    }

    /** {@return 플레이어} */
    public Player getPlayer() { return player; }

    /** {@return 가구의 종류} */
    public Furniture getFurniture() { return furniture; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
