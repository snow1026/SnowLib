package io.github.lumpq.snowlib.system;

/** 대상 하나에게 일어나는 일입니다. 기술, 상태 효과, 피해 단계, 보상이 모두 이 타입을 씁니다. */
@FunctionalInterface
public interface Effect {
    /**
     * 효과를 실행합니다. 대상을 소유한 스레드에서 호출됩니다.
     *
     * @param context 시전자, 대상, 위치와 변수
     */
    void apply(EffectContext context);

    /**
     * 이 효과 뒤에 다른 효과를 이어 실행합니다.
     *
     * @param next 다음 효과
     * @return 이어진 효과
     */
    default Effect then(Effect next) {
        return context -> {
            apply(context);
            next.apply(context);
        };
    }
}
