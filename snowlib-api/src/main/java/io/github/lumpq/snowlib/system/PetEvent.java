package io.github.lumpq.snowlib.system;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 펫을 부르거나, 돌려보내거나, 펫이 자라거나 쓰러졌을 때 호출됩니다. {@link Type#SUMMON}과 {@link Type#RIDE}만 취소할 수 있습니다. */
@SuppressWarnings("unused")
public final class PetEvent extends PlayerEvent implements Cancellable {
    /** 일어난 일입니다. */
    public enum Type {
        /** 부르기 직전. 아직 엔티티가 없음 */
        SUMMON,
        /** 돌려보냄 */
        DISMISS,
        /** 쓰러짐 */
        DEATH,
        /** 레벨이 오름 */
        LEVEL_UP,
        /** 타기 직전 */
        RIDE
    }

    private static final HandlerList HANDLERS = new HandlerList();
    private final Pet pet;
    private final Type type;
    private final LivingEntity entity;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다.
     *
     * @param player 주인
     * @param pet 펫
     * @param type 일어난 일
     * @param entity 펫의 엔티티; 없으면 {@code null}
     */
    public PetEvent(Player player, Pet pet, Type type, LivingEntity entity) {
        super(player);
        this.pet = pet;
        this.type = type;
        this.entity = entity;
    }

    /** {@return 펫} */
    public Pet getPet() { return pet; }

    /** {@return 일어난 일} */
    public Type getType() { return type; }

    /** {@return 펫의 엔티티; 부르기 직전이면 {@code null}} */
    public LivingEntity getEntity() { return entity; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return Bukkit이 쓰는 핸들러 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
