package io.github.lumpq.snowlib.content;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 플레이어가 NPC를 클릭했을 때 호출됩니다. 취소하면 대화와 액션이 실행되지 않습니다. */
@SuppressWarnings("unused")
public final class NpcInteractEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Npc npc;
    private final Entity entity;
    private final boolean leftClick;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param npc 클릭한 NPC
     * @param entity NPC 엔티티
     * @param leftClick 왼쪽 클릭인지 여부
     */
    public NpcInteractEvent(Player player, Npc npc, Entity entity, boolean leftClick) {
        super(player);
        this.npc = npc;
        this.entity = entity;
        this.leftClick = leftClick;
    }

    /** {@return 클릭한 NPC} */
    public Npc getNpc() { return npc; }

    /** {@return NPC 엔티티} */
    public Entity getEntity() { return entity; }

    /** {@return 왼쪽 클릭이면 true, 오른쪽 클릭이면 false} */
    public boolean isLeftClick() { return leftClick; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
