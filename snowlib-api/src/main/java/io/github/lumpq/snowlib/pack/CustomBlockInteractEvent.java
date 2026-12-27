package io.github.lumpq.snowlib.pack;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockEvent;
import org.bukkit.inventory.EquipmentSlot;

/** 플레이어가 새 블록을 오른쪽 클릭했을 때 호출됩니다. 손마다 한 번씩 호출되며, 취소하면 정의된 동작과 손에 든 아이템의 사용을 막습니다. */
@SuppressWarnings("unused")
public final class CustomBlockInteractEvent extends BlockEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CustomBlock customBlock;
    private final EquipmentSlot hand;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param block 블록의 위치
     * @param player 플레이어
     * @param customBlock 새 블록의 종류
     * @param hand 사용한 손
     */
    public CustomBlockInteractEvent(Block block, Player player, CustomBlock customBlock, EquipmentSlot hand) {
        super(block);
        this.player = player;
        this.customBlock = customBlock;
        this.hand = hand;
    }

    /** {@return 플레이어} */
    public Player getPlayer() { return player; }

    /** {@return 새 블록의 종류} */
    public CustomBlock getCustomBlock() { return customBlock; }

    /** {@return 사용한 손} */
    public EquipmentSlot getHand() { return hand; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
