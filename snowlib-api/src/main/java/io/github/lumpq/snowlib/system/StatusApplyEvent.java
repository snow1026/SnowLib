package io.github.lumpq.snowlib.system;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 상태가 걸리기 직전에 호출됩니다. */
public final class StatusApplyEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity entity;
    private final Status status;
    private final LivingEntity source;
    private long ticks;
    private int stacks;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param entity 걸리는 엔티티
     * @param status 상태
     * @param source 건 엔티티; 없으면 {@code null}
     * @param ticks 지속 시간(틱)
     * @param stacks 더할 중첩
     */
    public StatusApplyEvent(LivingEntity entity, Status status, LivingEntity source, long ticks, int stacks) {
        super(!org.bukkit.Bukkit.isPrimaryThread());
        this.entity = entity;
        this.status = status;
        this.source = source;
        this.ticks = ticks;
        this.stacks = stacks;
    }

    /** {@return 걸리는 엔티티} */
    public LivingEntity getEntity() { return entity; }

    /** {@return 상태} */
    public Status getStatus() { return status; }

    /** {@return 건 엔티티; 없으면 {@code null}} */
    public LivingEntity getSource() { return source; }

    /** {@return 지속 시간(틱)} */
    public long getTicks() { return ticks; }

    /**
     * 값을 바꿉니다.
     *
     * @param value 새 값
     */
    public void setTicks(long value) { ticks = value; }

    /** {@return 더할 중첩} */
    public int getStacks() { return stacks; }

    /**
     * 값을 바꿉니다.
     *
     * @param value 새 값
     */
    public void setStacks(int value) { stacks = value; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
