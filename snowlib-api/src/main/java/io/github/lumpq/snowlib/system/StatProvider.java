package io.github.lumpq.snowlib.system;

import org.bukkit.entity.LivingEntity;

/** 엔티티에게 능력치와 기술을 주는 곳입니다. 장비, 길드, 지역 효과처럼 상황에 따라 달라지는 값을 직접 계산할 때 씁니다. */
@FunctionalInterface
public interface StatProvider {
    /**
     * 지금 줄 값을 알립니다. 자주 호출되므로 오래 걸리는 일을 하지 마세요.
     *
     * @param entity 엔티티
     * @param output 값을 받는 곳
     */
    void provide(LivingEntity entity, Output output);

    /** 능력치와 기술을 받는 곳입니다. */
    interface Output {
        /**
         * 능력치 증감을 줍니다.
         *
         * @param stat 능력치 ID
         * @param operation 계산 방법
         * @param value 값
         */
        void stat(String stat, StatModifier.Operation operation, double value);

        /**
         * 기술을 줍니다. 여러 곳에서 주면 가장 높은 레벨을 씁니다.
         *
         * @param ability 기술 ID
         * @param level 레벨
         */
        void ability(String ability, int level);
    }
}
