package io.github.lumpq.snowlib.system;

import java.util.List;

/** 효과를 받을 대상을 고르는 함수입니다. */
@FunctionalInterface
public interface Targeter {
    /**
     * 대상을 고릅니다.
     *
     * @param context 시전자와 기준 위치
     * @return 대상마다 하나씩; {@link EffectContext#at(org.bukkit.entity.LivingEntity)}와 {@link EffectContext#at(org.bukkit.Location)}로 만듦
     */
    List<EffectContext> find(EffectContext context);
}
