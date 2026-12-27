package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 프로필을 바꾸기 직전에 호출됩니다. */
public final class ProfileChangeEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Profile from;
    private final Profile to;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param from 이전 프로필; 없으면 {@code null}
     * @param to 새 프로필; 해제하면 {@code null}
     */
    public ProfileChangeEvent(Player player, Profile from, Profile to) {
        super(player);
        this.from = from;
        this.to = to;
    }

    /** {@return 이전 프로필; 없으면 {@code null}} */
    public Profile getFrom() { return from; }

    /** {@return 새 프로필; 해제하면 {@code null}} */
    public Profile getTo() { return to; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
