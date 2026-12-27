package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 인스턴스가 진행될 때 호출됩니다. */
public final class InstanceEvent extends Event {
    /** 무슨 일이 일어났는지 나타냅니다. */
    public enum Type {
        /** 플레이어가 들어온 뒤 시작함 */
        START,
        /** 단계가 바뀜 */
        STAGE,
        /** 플레이어가 죽음 */
        DEATH,
        /** 플레이어가 나감 */
        LEAVE,
        /** 성공함 */
        SUCCESS,
        /** 실패함 */
        FAIL,
        /** 공간이 사라짐 */
        CLOSE
    }

    private static final HandlerList HANDLERS = new HandlerList();

    private final Instance instance;
    private final Type type;
    private final Player player;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param instance 인스턴스
     * @param type 무슨 일인지
     * @param player 관련된 플레이어; 없으면 {@code null}
     */
    public InstanceEvent(Instance instance, Type type, Player player) {
        super(!org.bukkit.Bukkit.isPrimaryThread());
        this.instance = instance;
        this.type = type;
        this.player = player;
    }

    /** {@return 인스턴스} */
    public Instance getInstance() { return instance; }

    /** {@return 무슨 일인지} */
    public Type getType() { return type; }

    /** {@return 관련된 플레이어; 없으면 {@code null}} */
    public Player getPlayer() { return player; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
