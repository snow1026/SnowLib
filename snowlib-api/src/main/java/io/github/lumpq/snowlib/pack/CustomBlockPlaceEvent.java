package io.github.lumpq.snowlib.pack;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockEvent;

/** 플레이어가 새 블록을 설치하기 직전에 호출됩니다. 취소하면 설치되지 않습니다. */
@SuppressWarnings("unused")
public final class CustomBlockPlaceEvent extends BlockEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CustomBlock customBlock;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param block 블록의 위치
     * @param player 플레이어
     * @param customBlock 새 블록의 종류
     */
    public CustomBlockPlaceEvent(Block block, Player player, CustomBlock customBlock) {
        super(block);
        this.player = player;
        this.customBlock = customBlock;
    }

    /** {@return 플레이어} */
    public Player getPlayer() { return player; }

    /** {@return 새 블록의 종류} */
    public CustomBlock getCustomBlock() { return customBlock; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
