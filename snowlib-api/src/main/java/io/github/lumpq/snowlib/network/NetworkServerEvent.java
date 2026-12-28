package io.github.lumpq.snowlib.network;

import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 다른 서버가 네트워크에 연결되거나 끊어졌을 때 호출됩니다. */
public final class NetworkServerEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final NetworkServer server;
    private final boolean up;

    /**
     * 이벤트를 만듭니다.
     *
     * @param server 서버
     * @param up 연결되었으면 {@code true}
     */
    public NetworkServerEvent(NetworkServer server, boolean up) {
        super(!Bukkit.isPrimaryThread());
        this.server = server;
        this.up = up;
    }

    /** {@return 서버; 끊어졌으면 마지막 상태} */
    public NetworkServer getServer() { return server; }

    /** {@return 연결되었으면 {@code true}, 끊어졌으면 {@code false}} */
    public boolean isUp() { return up; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
