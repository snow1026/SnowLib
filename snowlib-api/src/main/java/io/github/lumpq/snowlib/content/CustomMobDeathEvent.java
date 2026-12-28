package io.github.lumpq.snowlib.content;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 커스텀 몹이 죽어 떨어뜨릴 것이 정해진 뒤에 호출됩니다. 목록을 고치면 그대로 떨어집니다. */
@SuppressWarnings("unused")
public final class CustomMobDeathEvent extends EntityEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final CustomMob mob;
    private final Player killer;
    private final List<ItemStack> drops;

    /**
     * 이벤트를 만듭니다.
     *
     * @param entity 엔티티
     * @param mob 몹의 종류
     * @param killer 처치한 플레이어; 없으면 {@code null}
     * @param drops 떨어뜨릴 아이템; 바꿀 수 있음
     */
    public CustomMobDeathEvent(LivingEntity entity, CustomMob mob, Player killer, List<ItemStack> drops) {
        super(entity);
        this.mob = mob;
        this.killer = killer;
        this.drops = drops;
    }

    /** {@return 몹의 종류} */
    public CustomMob getMob() { return mob; }

    /** {@return 처치한 플레이어; 없으면 {@code null}} */
    public Player getKiller() { return killer; }

    /** {@return 떨어뜨릴 아이템; 바꿀 수 있음} */
    public List<ItemStack> getDrops() { return drops; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return Bukkit이 쓰는 핸들러 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
