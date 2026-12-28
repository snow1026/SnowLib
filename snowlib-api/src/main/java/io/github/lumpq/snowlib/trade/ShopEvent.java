package io.github.lumpq.snowlib.trade;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 상점에서 사거나 팔기 직전에 한 번의 거래마다 호출됩니다. 취소하면 아무것도 오가지 않습니다. */
@SuppressWarnings("unused")
public final class ShopEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Shop shop;
    private final Shop.Offer offer;
    private final boolean buying;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다.
     *
     * @param player 플레이어
     * @param shop 상점
     * @param offer 물건
     * @param buying 사는 것이면 {@code true}, 파는 것이면 {@code false}
     */
    public ShopEvent(Player player, Shop shop, Shop.Offer offer, boolean buying) {
        super(player);
        this.shop = shop;
        this.offer = offer;
        this.buying = buying;
    }

    /** {@return 상점} */
    public Shop getShop() { return shop; }

    /** {@return 물건} */
    public Shop.Offer getOffer() { return offer; }

    /** {@return 사는 것이면 {@code true}, 파는 것이면 {@code false}} */
    public boolean isBuying() { return buying; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return Bukkit이 쓰는 핸들러 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
