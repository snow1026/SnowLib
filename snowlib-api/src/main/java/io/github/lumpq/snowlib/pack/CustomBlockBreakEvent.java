package io.github.lumpq.snowlib.pack;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 플레이어가 새 블록을 부수기 직전에 호출됩니다. 나올 아이템을 바꾸거나 취소할 수 있습니다. */
@SuppressWarnings("unused")
public final class CustomBlockBreakEvent extends BlockEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CustomBlock customBlock;
    private final List<ItemStack> drops;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param block 블록의 위치
     * @param player 플레이어
     * @param customBlock 새 블록의 종류
     * @param drops 나올 아이템
     */
    public CustomBlockBreakEvent(Block block, Player player, CustomBlock customBlock, List<ItemStack> drops) {
        super(block);
        this.player = player;
        this.customBlock = customBlock;
        this.drops = drops;
    }

    /** {@return 플레이어} */
    public Player getPlayer() { return player; }

    /** {@return 새 블록의 종류} */
    public CustomBlock getCustomBlock() { return customBlock; }

    /** {@return 나올 아이템; 직접 바꿀 수 있으며 크리에이티브이거나 도구가 맞지 않으면 비어 있음} */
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
