package io.github.lumpq.snowlib.system;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 모든 단계를 계산한 뒤 피해를 주기 직전에 호출됩니다. {@link #getDamage()}로 값을 바꾸거나 막을 수 있습니다. */
public final class SnowDamageEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Damage damage;

    /**
     * 라이브러리가 만드는 이벤트입니다.
     *
     * @param damage 계산한 피해
     */
    public SnowDamageEvent(Damage damage) {
        super(!org.bukkit.Bukkit.isPrimaryThread());
        this.damage = damage;
    }

    /** {@return 계산한 피해} */
    public Damage getDamage() { return damage; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    /** {@return 이벤트 handler 목록} */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
