package io.github.lumpq.snowlib.content;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 플레이어가 구역에서 나가기 직전에 호출됩니다. 취소하면 나갈 수 없습니다. 접속을 끊거나 탈것을 타고 나간 경우에는 취소할 수 없습니다. */
@SuppressWarnings("unused")
public final class RegionLeaveEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Region region;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param region 구역
     */
    public RegionLeaveEvent(Player player, Region region) {
        super(player);
        this.region = region;
    }

    /** {@return 구역} */
    public Region getRegion() { return region; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
