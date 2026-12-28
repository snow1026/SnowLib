package io.github.lumpq.snowlib.combat;

/** 잠시 바꿀 수 있는 전투 수치입니다. {@link Combat#modify}로 겁니다. 값은 모두 퍼센트이고, 여러 개는 더합니다. */
public enum Modifier {
    /** 주는 피해. 20이면 1.2배 */
    DEALT,
    /** 받는 피해. -30이면 0.7배 */
    TAKEN,
    /** 준 피해의 일부만큼 회복 */
    LIFESTEAL,
    /** 받은 피해의 일부를 공격자에게 돌려줌 */
    REFLECT,
    /** 받는 회복량. -50이면 절반 */
    HEALING
}
