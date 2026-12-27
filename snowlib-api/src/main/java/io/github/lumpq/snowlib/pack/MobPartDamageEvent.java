package io.github.lumpq.snowlib.pack;

import org.bukkit.entity.Entity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityEvent;

/** 공격이 몹 모델의 히트박스에 맞았을 때, 배율을 적용한 피해를 주기 직전에 호출됩니다. 취소하면 피해를 주지 않습니다. */
@SuppressWarnings("unused")
public final class MobPartDamageEvent extends EntityEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Entity damager;
    private final String part;
    private double damage;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param entity 맞은 몹
     * @param damager 공격한 플레이어나 화살
     * @param part 맞은 부위
     * @param damage 배율을 적용한 피해
     */
    public MobPartDamageEvent(Entity entity, Entity damager, String part, double damage) {
        super(entity);
        this.damager = damager;
        this.part = part;
        this.damage = damage;
    }

    /** {@return 공격한 플레이어나 화살} */
    public Entity getDamager() { return damager; }

    /** {@return 맞은 부위; {@code hitbox_head} 그룹이면 {@code head}} */
    public String getPart() { return part; }

    /** {@return 방어력을 적용하기 전의 피해} */
    public double getDamage() { return damage; }

    /**
     * 피해를 바꿉니다.
     *
     * @param value 방어력을 적용하기 전의 피해
     */
    public void setDamage(double value) { damage = value; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
