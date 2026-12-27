package io.github.lumpq.snowlib.system;

/** 피해를 계산하는 단계 하나입니다. {@link SnowSystems#damageStage}로 추가합니다. */
@FunctionalInterface
public interface DamageStage {
    /**
     * 피해를 계산합니다. {@link Damage#amount(double)}로 값을 바꾸거나 {@link Damage#cancel()}로 막습니다.
     *
     * @param damage 계산 중인 피해
     */
    void apply(Damage damage);
}
