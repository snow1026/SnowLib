package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 트랙 경험치를 받기 직전에 호출됩니다. */
public final class TrackXpEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Track track;
    private double amount;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param track 트랙
     * @param amount 양
     */
    public TrackXpEvent(Player player, Track track, double amount) {
        super(player);
        this.track = track;
        this.amount = amount;
    }

    /** {@return 트랙} */
    public Track getTrack() { return track; }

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
