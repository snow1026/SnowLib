package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 트랙 레벨이 오른 뒤에 호출됩니다. */
public final class TrackLevelEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Track track;
    private final int from;
    private final int to;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param track 트랙
     * @param from 이전 레벨
     * @param to 새 레벨
     */
    public TrackLevelEvent(Player player, Track track, int from, int to) {
        super(player);
        this.track = track;
        this.from = from;
        this.to = to;
    }

    /** {@return 트랙} */
    public Track getTrack() { return track; }

    /** {@return 이전 레벨} */
    public int getFrom() { return from; }

    /** {@return 새 레벨} */
    public int getTo() { return to; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
