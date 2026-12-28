package io.github.lumpq.snowlib.network;

import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 어느 서버에서든 플레이어가 들어오거나, 옮기거나, 나갔을 때 모든 서버에서 호출됩니다. 친구 접속 알림에 씁니다. */
public final class NetworkPlayerEvent extends Event {
    /** 무슨 일이 일어났는지 나타냅니다. */
    public enum Type {
        /** 네트워크에 들어옴 */
        JOIN,
        /** 다른 서버로 옮김 */
        SWITCH,
        /** 네트워크에서 나감. 옮기는 중인지 알 수 없어 몇 초 늦게 호출됨 */
        QUIT
    }

    private static final HandlerList HANDLERS = new HandlerList();

    private final NetworkPlayer player;
    private final Type type;
    private final String from;

    /**
     * 이벤트를 만듭니다.
     *
     * @param player 플레이어; 나갔으면 마지막에 있던 서버
     * @param type 무슨 일인지
     * @param from 옮기기 전 서버; {@link Type#SWITCH}가 아니면 {@code null}
     */
    public NetworkPlayerEvent(NetworkPlayer player, Type type, String from) {
        super(!Bukkit.isPrimaryThread());
        this.player = player;
        this.type = type;
        this.from = from;
    }

    /** {@return 플레이어} */
    public NetworkPlayer getPlayer() { return player; }

    /** {@return 무슨 일인지} */
    public Type getType() { return type; }

    /** {@return 옮기기 전 서버; 옮긴 것이 아니면 {@code null}} */
    public String getFrom() { return from; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
