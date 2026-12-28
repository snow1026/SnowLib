package io.github.lumpq.snowlib.content;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityEvent;

/** 커스텀 몹이 소환되어 모델, 장비, 행동 규칙까지 갖춘 뒤에 호출됩니다. 소환을 막으려면 엔티티를 지우세요. */
@SuppressWarnings("unused")
public final class CustomMobSpawnEvent extends EntityEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final CustomMob mob;
    private final int level;

    /**
     * 이벤트를 만듭니다.
     *
     * @param entity 엔티티
     * @param mob 몹의 종류
     * @param level 레벨
     */
    public CustomMobSpawnEvent(LivingEntity entity, CustomMob mob, int level) {
        super(entity);
        this.mob = mob;
        this.level = level;
    }

    /** {@return 몹의 종류} */
    public CustomMob getMob() { return mob; }

    /** {@return 레벨} */
    public int getLevel() { return level; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return Bukkit이 쓰는 핸들러 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
