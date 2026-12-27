package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 접속 중인 플레이어의 잔액이 바뀌기 직전에 호출됩니다. */
public final class CurrencyChangeEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Currency currency;
    private final double from;
    private double to;
    private final String reason;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param currency 재화
     * @param from 이전 잔액
     * @param to 새 잔액
     * @param reason 이유
     */
    public CurrencyChangeEvent(Player player, Currency currency, double from, double to, String reason) {
        super(player);
        this.currency = currency;
        this.from = from;
        this.to = to;
        this.reason = reason;
    }

    /** {@return 재화} */
    public Currency getCurrency() { return currency; }

    /** {@return 이전 잔액} */
    public double getFrom() { return from; }

    /** {@return 새 잔액} */
    public double getTo() { return to; }

    /**
     * 값을 바꿉니다.
     *
     * @param value 새 값
     */
    public void setTo(double value) { to = value; }

    /** {@return 이유} */
    public String getReason() { return reason; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
