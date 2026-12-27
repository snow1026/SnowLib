package io.github.lumpq.snowlib.content;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityEvent;

/** 커스텀 몹이 기술을 쓰기 직전에 호출됩니다. 취소하면 기술을 쓰지 않고 대기시간도 시작되지 않습니다. */
@SuppressWarnings("unused")
public final class CustomMobSkillEvent extends EntityEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final CustomMob mob;
    private final String skill;
    private final Player target;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param entity 기술을 쓰는 몹
     * @param mob 몹의 종류
     * @param skill 기술 이름
     * @param target 주된 대상; 없으면 {@code null}
     */
    public CustomMobSkillEvent(LivingEntity entity, CustomMob mob, String skill, Player target) {
        super(entity);
        this.mob = mob;
        this.skill = skill;
        this.target = target;
    }

    /** {@return 몹의 종류} */
    public CustomMob getMob() { return mob; }

    /** {@return yml에 적은 기술 이름} */
    public String getSkill() { return skill; }

    /** {@return 주된 대상; 없으면 null} */
    public Player getTarget() { return target; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
