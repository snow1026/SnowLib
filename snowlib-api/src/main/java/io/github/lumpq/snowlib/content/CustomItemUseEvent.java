package io.github.lumpq.snowlib.content;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;

/**
 * 플레이어가 {@link CustomItem}을 사용했을 때 호출됩니다. 권한과 대기시간을 확인한 뒤, 정의된 동작을 실행하기 전입니다.
 * 취소하면 동작이 실행되지 않고 대기시간도 시작되지 않습니다.
 */
@SuppressWarnings("unused")
public final class CustomItemUseEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final CustomItem item;
    private final ItemStack stack;
    private final ItemTrigger trigger;
    private final Block block;
    private final Entity target;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 사용한 플레이어
     * @param item 사용한 아이템
     * @param stack 손에 든 스택
     * @param trigger 동작
     * @param block 클릭하거나 부순 블록; 없으면 {@code null}
     * @param target 때리거나 죽인 엔티티; 없으면 {@code null}
     */
    public CustomItemUseEvent(Player player, CustomItem item, ItemStack stack, ItemTrigger trigger, Block block, Entity target) {
        super(player);
        this.item = item;
        this.stack = stack;
        this.trigger = trigger;
        this.block = block;
        this.target = target;
    }

    /** {@return 사용한 아이템} */
    public CustomItem getItem() { return item; }

    /** {@return 손에 든 스택} */
    public ItemStack getStack() { return stack; }

    /** {@return 어떤 동작으로 사용했는지} */
    public ItemTrigger getTrigger() { return trigger; }

    /** {@return 클릭하거나 부순 블록; 없으면 {@code null}} */
    public Block getBlock() { return block; }

    /** {@return 때리거나 죽인 엔티티; 없으면 {@code null}} */
    public Entity getTarget() { return target; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
