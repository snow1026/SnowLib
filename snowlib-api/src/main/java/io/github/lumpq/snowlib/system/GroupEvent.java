package io.github.lumpq.snowlib.system;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 그룹이 바뀔 때 호출됩니다. {@link Type#CREATE}, {@link Type#INVITE}, {@link Type#JOIN}만 취소할 수 있습니다. 여러 서버를 이은 경우 일이 일어난 서버에서만 호출됩니다. */
public final class GroupEvent extends Event implements Cancellable {
    /** 무슨 일이 일어났는지 나타냅니다. */
    public enum Type {
        /** 만듦 */
        CREATE,
        /** 초대받음. 초대받은 플레이어가 있는 서버에서 호출됨 */
        INVITE,
        /** 들어옴 */
        JOIN,
        /** 나가거나 내보내짐 */
        LEAVE,
        /** 역할이 바뀜 */
        ROLE,
        /** 해체됨 */
        DISBAND
    }

    private static final HandlerList HANDLERS = new HandlerList();

    private final Group group;
    private final java.util.UUID member;
    private final Type type;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param group 그룹
     * @param member 관련된 플레이어의 UUID; 없으면 {@code null}
     * @param type 무슨 일인지
     */
    public GroupEvent(Group group, java.util.UUID member, Type type) {
        super(!org.bukkit.Bukkit.isPrimaryThread());
        this.group = group;
        this.member = member;
        this.type = type;
    }

    /** {@return 그룹} */
    public Group getGroup() { return group; }

    /** {@return 관련된 플레이어의 UUID; 없으면 {@code null}} */
    public java.util.UUID getMember() { return member; }

    /** {@return 무슨 일인지} */
    public Type getType() { return type; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
