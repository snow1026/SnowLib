package io.github.lumpq.snowlib.network;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * 플레이어가 다른 서버로 옮겨 가기 직전, 이 서버의 값을 마지막으로 저장하기 전에 호출됩니다. {@link io.github.lumpq.snowlib.data.PlayerData}에 담을 것이 남아 있으면 여기서 담으세요.
 * 이 뒤에 바뀐 값은 저장되지 않으며, 실제로 나갈 때까지 플레이어는 움직이는 것 말고는 아무것도 할 수 없습니다.
 */
public final class NetworkHandoffEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    /**
     * 이벤트를 만듭니다.
     *
     * @param player 옮겨 가는 플레이어
     */
    public NetworkHandoffEvent(Player player) { super(player); }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
