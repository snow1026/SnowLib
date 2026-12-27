package io.github.lumpq.snowlib.system;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 조건과 대가를 확인한 뒤 기술이 발동하기 직전에 호출됩니다. */
public final class AbilityCastEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity caster;
    private final Ability ability;
    private int level;
    private boolean cancelled;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param caster 시전자
     * @param ability 기술
     * @param level 레벨
     */
    public AbilityCastEvent(LivingEntity caster, Ability ability, int level) {
        super(!org.bukkit.Bukkit.isPrimaryThread());
        this.caster = caster;
        this.ability = ability;
        this.level = level;
    }

    /** {@return 시전자} */
    public LivingEntity getCaster() { return caster; }

    /** {@return 기술} */
    public Ability getAbility() { return ability; }

    /** {@return 레벨} */
    public int getLevel() { return level; }

    /**
     * 값을 바꿉니다.
     *
     * @param value 새 값
     */
    public void setLevel(int value) { level = value; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
