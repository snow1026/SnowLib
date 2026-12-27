package io.github.lumpq.snowlib.system;

/** yml 설정으로 대상을 고르는 함수를 만드는 함수입니다. {@link SnowSystems#targetType}으로 등록합니다. */
@FunctionalInterface
public interface TargetType {
    /**
     * 설정을 읽어 대상을 고르는 함수를 만듭니다.
     *
     * @param settings yml에 적은 설정
     * @return 대상을 고르는 함수
     */
    Targeter create(Settings settings);
}
