package io.github.lumpq.snowlib.system;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 게이지의 값이 바뀌기 직전에 호출됩니다. 저절로 차오를 때는 호출되지 않습니다. */
public final class GaugeChangeEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity entity;
    private final Gauge gauge;
    private final double from;
    private double to;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param entity 엔티티
     * @param gauge 게이지
     * @param from 이전 값
     * @param to 새 값
     */
    public GaugeChangeEvent(LivingEntity entity, Gauge gauge, double from, double to) {
        super(!org.bukkit.Bukkit.isPrimaryThread());
        this.entity = entity;
        this.gauge = gauge;
        this.from = from;
        this.to = to;
    }

    /** {@return 엔티티} */
    public LivingEntity getEntity() { return entity; }

    /** {@return 게이지} */
    public Gauge getGauge() { return gauge; }

    /** {@return 이전 값} */
    public double getFrom() { return from; }

    /** {@return 새 값} */
    public double getTo() { return to; }

    /**
     * 값을 바꿉니다.
     *
     * @param value 새 값
     */
    public void setTo(double value) { to = value; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
