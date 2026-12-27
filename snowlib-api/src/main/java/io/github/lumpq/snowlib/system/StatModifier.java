package io.github.lumpq.snowlib.system;

import java.time.Duration;

/**
 * 능력치 하나의 증감입니다.
 *
 * @param source 어디에서 온 값인지 구분하는 이름
 * @param operation 계산 방법
 * @param value 값; 퍼센트는 10%이면 10
 * @param duration 지속 시간; {@code null}이면 지울 때까지
 * @param saved 플레이어 데이터에 저장해 다시 접속해도 유지할지 여부; 몹에게는 의미가 없음
 */
public record StatModifier(String source, Operation operation, double value, Duration duration, boolean saved) {
    /** 계산 방법입니다. */
    public enum Operation {
        /** 기본값에 더함 */
        ADD,
        /** 같은 종류를 모두 합친 뒤 한 번 곱함 */
        PERCENT,
        /** 하나씩 따로 곱함 */
        MULTIPLY
    }

    /**
     * 지울 때까지 유지되고 저장하지 않는 더하기 증감을 만듭니다.
     *
     * @param source 출처
     * @param value 더할 값
     * @return 증감
     */
    public static StatModifier add(String source, double value) { return new StatModifier(source, Operation.ADD, value, null, false); }

    /**
     * 퍼센트 증감을 만듭니다.
     *
     * @param source 출처
     * @param value 10%이면 10
     * @return 증감
     */
    public static StatModifier percent(String source, double value) { return new StatModifier(source, Operation.PERCENT, value, null, false); }

    /**
     * 곱하기 증감을 만듭니다.
     *
     * @param source 출처
     * @param value 곱할 값
     * @return 증감
     */
    public static StatModifier multiply(String source, double value) { return new StatModifier(source, Operation.MULTIPLY, value, null, false); }

    /**
     * 지속 시간을 정합니다.
     *
     * @param time 지속 시간
     * @return 바뀐 증감
     */
    public StatModifier lasting(Duration time) { return new StatModifier(source, operation, value, time, saved); }

    /** {@return 다시 접속해도 유지되는 증감} */
    public StatModifier keep() { return new StatModifier(source, operation, value, duration, true); }
}
