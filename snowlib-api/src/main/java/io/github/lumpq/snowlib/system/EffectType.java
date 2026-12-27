package io.github.lumpq.snowlib.system;

/** yml 설정으로 효과를 만드는 함수입니다. {@link SnowSystems#effectType}으로 등록합니다. */
@FunctionalInterface
public interface EffectType {
    /**
     * 설정을 읽어 효과를 만듭니다. 설정은 여기서 한 번만 읽고, 효과 안에서는 읽은 값을 쓰세요.
     *
     * @param settings yml에 적은 설정
     * @return 효과
     */
    Effect create(Settings settings);
}
