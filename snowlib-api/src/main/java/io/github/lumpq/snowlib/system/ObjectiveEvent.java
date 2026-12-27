package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 목표의 상태나 진행도가 바뀔 때 호출됩니다. {@link Type#START}만 취소할 수 있습니다. */
public final class ObjectiveEvent extends PlayerEvent implements Cancellable {
    /** 무슨 일이 일어났는지 나타냅니다. */
    public enum Type {
        /** 시작 */
        START,
        /** 진행도가 바뀜 */
        PROGRESS,
        /** 모두 채움 */
        READY,
        /** 끝냄 */
        COMPLETE,
        /** 그만둠 */
        ABANDON,
        /** 시간이 지나 실패함 */
        FAIL
    }

    private static final HandlerList HANDLERS = new HandlerList();

    private final Objective objective;
    private final Type type;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param player 플레이어
     * @param objective 목표
     * @param type 무슨 일인지
     */
    public ObjectiveEvent(Player player, Objective objective, Type type) {
        super(player);
        this.objective = objective;
        this.type = type;
    }

    /** {@return 목표} */
    public Objective getObjective() { return objective; }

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
