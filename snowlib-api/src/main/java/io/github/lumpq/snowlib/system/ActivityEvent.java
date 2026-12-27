package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 플레이어가 한 일을 목표와 트랙에 알리기 직전에 호출됩니다. 취소하면 세지 않습니다. */
public final class ActivityEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final String activity;
    private final String subject;
    private double amount;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param activity 한 일의 종류
     * @param subject 대상의 ID
     * @param amount 양
     */
    public ActivityEvent(Player player, String activity, String subject, double amount) {
        super(player);
        this.activity = activity;
        this.subject = subject;
        this.amount = amount;
    }

    /** {@return 한 일의 종류} */
    public String getActivity() { return activity; }

    /** {@return 대상의 ID} */
    public String getSubject() { return subject; }

    /** {@return 양} */
    public double getAmount() { return amount; }

    /**
     * 값을 바꿉니다.
     *
     * @param value 새 값
     */
    public void setAmount(double value) { amount = value; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
