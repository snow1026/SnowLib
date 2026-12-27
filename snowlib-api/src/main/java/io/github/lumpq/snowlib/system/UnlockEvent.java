package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 노드를 해금하기 직전에 호출됩니다. */
public final class UnlockEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final UnlockTree tree;
    private final String node;
    private final int level;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param tree 묶음
     * @param node 노드 이름
     * @param level 새 레벨
     */
    public UnlockEvent(Player player, UnlockTree tree, String node, int level) {
        super(player);
        this.tree = tree;
        this.node = node;
        this.level = level;
    }

    /** {@return 묶음} */
    public UnlockTree getTree() { return tree; }

    /** {@return 노드 이름} */
    public String getNode() { return node; }

    /** {@return 새 레벨} */
    public int getLevel() { return level; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
