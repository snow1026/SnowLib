package io.github.lumpq.snowlib.math;

/**
 * 게임에서 자주 쓰는 계산식입니다. 모두 서버 상태를 바꾸지 않는 순수한 계산입니다.
 *
 * <pre>{@code
 * double dealt = Maths.reduce(50, defense, 100);     // 방어력 100이면 절반
 * double haste = Maths.softCap(rawHaste, 40, 0.5);   // 40을 넘는 만큼은 절반만 인정
 * }</pre>
 */
public final class Maths {
    private Maths() {}

    /**
     * 두 값 사이의 중간값을 계산합니다.
     *
     * @param from 시작값
     * @param to 끝값
     * @param progress 0이면 시작값, 1이면 끝값
     * @return 중간값
     */
    public static double lerp(double from, double to, double progress) { return from + (to - from) * progress; }

    /**
     * 한 범위의 값을 다른 범위로 옮깁니다.
     *
     * @param value 옮길 값
     * @param fromMin 원래 범위의 시작
     * @param fromMax 원래 범위의 끝
     * @param toMin 새 범위의 시작
     * @param toMax 새 범위의 끝
     * @return 새 범위의 값. 범위를 벗어나지 않게 제한함
     */
    public static double remap(double value, double fromMin, double fromMax, double toMin, double toMax) {
        if (fromMin == fromMax) return toMin;
        return lerp(toMin, toMax, Math.clamp((value - fromMin) / (fromMax - fromMin), 0, 1));
    }

    /**
     * 목표값으로 정한 폭만큼 다가갑니다.
     *
     * @param value 현재 값
     * @param target 목표값
     * @param step 한 번에 움직일 최대 폭
     * @return 다음 값
     */
    public static double approach(double value, double target, double step) { return value < target ? Math.min(target, value + step) : Math.max(target, value - step); }

    /**
     * 방어력으로 피해를 줄입니다. 방어력이 아무리 높아도 0이 되지는 않습니다. {@code damage * constant / (constant + defense)}
     *
     * @param damage 원래 피해
     * @param defense 방어력. 음수면 피해가 늘어남
     * @param constant 피해가 절반이 되는 방어력
     * @return 줄어든 피해
     */
    public static double reduce(double damage, double defense, double constant) {
        return defense >= 0 ? damage * constant / (constant + defense) : damage * (2 - constant / (constant - defense));
    }

    /**
     * 관통을 적용한 방어력을 계산합니다. 퍼센트를 먼저, 고정값을 나중에 뺍니다.
     *
     * @param defense 상대의 방어력
     * @param percent 무시할 퍼센트
     * @param flat 무시할 고정값
     * @return 남은 방어력. 0보다 작아지지 않음
     */
    public static double penetrate(double defense, double percent, double flat) { return Math.max(0, defense * (1 - Math.clamp(percent, 0, 100) / 100) - flat); }

    /**
     * 기준을 넘는 만큼은 일부만 인정합니다.
     *
     * @param value 원래 값
     * @param cap 기준
     * @param rate 넘는 만큼에 곱할 비율. 0이면 기준에서 멈춤
     * @return 줄어든 값
     */
    public static double softCap(double value, double cap, double rate) { return value <= cap ? value : cap + (value - cap) * rate; }

    /**
     * 중심에서 멀어질수록 약해지는 비율을 계산합니다. 폭발처럼 가까울수록 강한 범위 공격에 씁니다.
     *
     * @param distance 중심에서의 거리
     * @param radius 반지름
     * @param edge 가장자리에서의 비율. 0이면 가장자리에서 0
     * @return 중심에서 1, 가장자리에서 {@code edge}; 반지름 밖이면 0
     */
    public static double falloff(double distance, double radius, double edge) { return distance > radius ? 0 : lerp(1, edge, radius <= 0 ? 0 : distance / radius); }

    /**
     * 여러 감소 효과를 곱으로 합칩니다. 30%와 30%는 60%가 아니라 51%가 됩니다.
     *
     * @param percents 각각의 퍼센트
     * @return 합친 퍼센트. 100을 넘지 않음
     */
    public static double stack(double... percents) {
        double left = 1;
        for (double percent : percents) left *= 1 - Math.clamp(percent, 0, 100) / 100;
        return (1 - left) * 100;
    }

    /**
     * 치명타를 평균으로 계산한 피해입니다. 무기의 초당 피해를 표시할 때 씁니다.
     *
     * @param damage 기본 피해
     * @param chance 치명타 확률(퍼센트)
     * @param multiplier 치명타 배수
     * @return 평균 피해
     */
    public static double expectedCritical(double damage, double chance, double multiplier) { return damage * (1 + Math.clamp(chance, 0, 100) / 100 * (multiplier - 1)); }

    /**
     * 소수점 아래를 반올림합니다.
     *
     * @param value 값
     * @param decimals 남길 소수점 자리
     * @return 반올림한 값
     */
    public static double round(double value, int decimals) {
        double scale = Math.pow(10, decimals);
        return Math.round(value * scale) / scale;
    }
}
