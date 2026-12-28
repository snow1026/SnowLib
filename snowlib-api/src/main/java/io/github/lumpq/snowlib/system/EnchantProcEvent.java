package io.github.lumpq.snowlib.system;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** {@link CustomEnchant}의 효과가 발동하기 직전에 호출됩니다. 취소하면 효과와 대기시간이 모두 적용되지 않습니다. */
@SuppressWarnings("unused")
public final class EnchantProcEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final LivingEntity entity;
    private final CustomEnchant enchant;
    private final int level;
    private final String trigger;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다.
     *
     * @param entity 인챈트를 가진 엔티티
     * @param enchant 인챈트
     * @param level 레벨
     * @param trigger {@code hit}, {@code hurt}, {@code kill}, {@code break}
     */
    public EnchantProcEvent(LivingEntity entity, CustomEnchant enchant, int level, String trigger) {
        this.entity = entity;
        this.enchant = enchant;
        this.level = level;
        this.trigger = trigger;
    }

    /** {@return 인챈트를 가진 엔티티} */
    public LivingEntity getEntity() { return entity; }

    /** {@return 인챈트} */
    public CustomEnchant getEnchant() { return enchant; }

    /** {@return 레벨} */
    public int getLevel() { return level; }

    /** {@return {@code hit}, {@code hurt}, {@code kill}, {@code break}} */
    public String getTrigger() { return trigger; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { cancelled = cancel; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return Bukkit이 쓰는 핸들러 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
