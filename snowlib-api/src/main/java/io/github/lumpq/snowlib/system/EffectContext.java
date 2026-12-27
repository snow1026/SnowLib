package io.github.lumpq.snowlib.system;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

import java.util.Map;

/** 효과를 실행할 때의 상황입니다. 값을 바꾸지 않으며, 바뀐 상황은 새로 만듭니다. */
public interface EffectContext {
    /** {@return 효과를 일으킨 엔티티; 없으면 {@code null}} */
    LivingEntity caster();

    /** {@return 효과를 받는 엔티티; 위치만 있는 효과에서는 {@code null}} */
    LivingEntity target();

    /** {@return 효과가 일어나는 위치} */
    Location location();

    /** {@return 효과를 정의한 플러그인} */
    Plugin owner();

    /** {@return {@code level}, {@code damage}처럼 수식에서 쓰는 변수} */
    Map<String, Double> values();

    /**
     * 시전자를 기준으로 수식을 계산합니다. {@code target.}으로 대상의 값을 쓸 수 있습니다.
     *
     * @param formula 수식
     * @return 결과
     */
    double number(Formula formula);

    /**
     * 대상을 바꿉니다. 위치도 대상의 위치가 됩니다.
     *
     * @param target 새 대상
     * @return 바뀐 상황
     */
    EffectContext at(LivingEntity target);

    /**
     * 위치를 바꾸고 대상을 비웁니다.
     *
     * @param location 새 위치
     * @return 바뀐 상황
     */
    EffectContext at(Location location);

    /**
     * 변수를 추가하거나 바꿉니다.
     *
     * @param name 이름
     * @param value 값
     * @return 바뀐 상황
     */
    EffectContext with(String name, double value);

    /**
     * 잠시 뒤에 실행합니다. 시전자가 사라지면 실행하지 않습니다.
     *
     * @param ticks 기다릴 틱
     * @param task 실행할 일
     */
    void later(long ticks, Runnable task);
}
