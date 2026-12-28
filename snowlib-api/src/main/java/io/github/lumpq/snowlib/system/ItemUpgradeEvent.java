package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;

/**
 * 커스텀 아이템을 강화하기 직전과 결과가 나온 뒤에 호출됩니다. {@link #getResult()}가 {@code null}이면 직전입니다.
 *
 * <p>직전에는 확률을 바꾸거나 취소할 수 있습니다. 취소하면 비용도 쓰지 않습니다.
 */
@SuppressWarnings("unused")
public final class ItemUpgradeEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final int level;
    private final ItemData.UpgradeResult result;
    private double chance;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다.
     *
     * @param player 플레이어
     * @param item 강화할 아이템; 결과가 나온 뒤에는 새 아이템이고, 파괴되었으면 {@code null}
     * @param level 도전하는 단계
     * @param chance 성공 확률(%)
     * @param result 결과; 직전이면 {@code null}
     */
    public ItemUpgradeEvent(Player player, ItemStack item, int level, double chance, ItemData.UpgradeResult result) {
        super(player);
        this.item = item;
        this.level = level;
        this.chance = chance;
        this.result = result;
    }

    /** {@return 아이템; 파괴되었으면 {@code null}} */
    public ItemStack getItem() { return item; }

    /** {@return 도전하는 단계} */
    public int getLevel() { return level; }

    /** {@return 성공 확률(%)} */
    public double getChance() { return chance; }

    /**
     * 성공 확률을 바꿉니다. 결과가 나온 뒤에는 효과가 없습니다.
     *
     * @param chance 확률(%)
     */
    public void setChance(double chance) { this.chance = chance; }

    /** {@return 결과; 강화하기 직전이면 {@code null}} */
    public ItemData.UpgradeResult getResult() { return result; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return Bukkit이 쓰는 핸들러 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
