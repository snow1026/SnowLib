package io.github.lumpq.snowlib.system;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 상태가 끝난 뒤에 호출됩니다. */
public final class StatusEndEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity entity;
    private final Status status;
    private final boolean expired;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param entity 엔티티
     * @param status 상태
     * @param expired 시간이 다 되어 끝났는지; 중간에 풀렸으면 {@code false}
     */
    public StatusEndEvent(LivingEntity entity, Status status, boolean expired) {
        super(!org.bukkit.Bukkit.isPrimaryThread());
        this.entity = entity;
        this.status = status;
        this.expired = expired;
    }

    /** {@return 엔티티} */
    public LivingEntity getEntity() { return entity; }

    /** {@return 상태} */
    public Status getStatus() { return status; }

    /** {@return 시간이 다 되어 끝났는지; 중간에 풀렸으면 {@code false}} */
    public boolean isExpired() { return expired; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
