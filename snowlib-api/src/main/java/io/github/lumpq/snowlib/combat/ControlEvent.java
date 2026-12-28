package io.github.lumpq.snowlib.combat;

import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.time.Duration;

/** {@link Combat#control}로 행동을 빼앗기 직전에 호출됩니다. 취소하면 면역이 되고, 시간을 바꿔 저항을 만들 수 있습니다. */
public final class ControlEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity entity;
    private final Control control;
    private final LivingEntity source;
    private Duration duration;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param entity 대상
     * @param control 효과
     * @param source 건 엔티티; 없으면 {@code null}
     * @param duration 지속 시간
     */
    public ControlEvent(LivingEntity entity, Control control, LivingEntity source, Duration duration) {
        super(!Bukkit.isPrimaryThread());
        this.entity = entity;
        this.control = control;
        this.source = source;
        this.duration = duration;
    }

    /** {@return 대상} */
    public LivingEntity getEntity() { return entity; }

    /** {@return 효과} */
    public Control getControl() { return control; }

    /** {@return 건 엔티티; 없으면 {@code null}} */
    public LivingEntity getSource() { return source; }

    /** {@return 지속 시간} */
    public Duration getDuration() { return duration; }

    /**
     * 지속 시간을 바꿉니다.
     *
     * @param value 새 시간. 0이면 걸리지 않음
     */
    public void setDuration(Duration value) { duration = value; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
