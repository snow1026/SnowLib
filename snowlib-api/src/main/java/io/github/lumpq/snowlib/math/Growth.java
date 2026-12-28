package io.github.lumpq.snowlib.math;

import java.util.Arrays;

/**
 * 레벨에 따라 커지는 값입니다. 필요 경험치, 능력치, 가격, 몹의 체력에 씁니다.
 *
 * <pre>{@code
 * Growth xp = Growth.power(100, 1.5);          // 100 * 레벨^1.5
 * double need = xp.at(10);                       // 10레벨에서 11레벨까지
 * int level = xp.levelOf(player.getTotalExperience(), 100);
 * }</pre>
 */
@FunctionalInterface
public interface Growth {
    /**
     * 그 레벨의 값을 계산합니다.
     *
     * @param level 1부터 시작하는 레벨
     * @return 값
     */
    double at(int level);

    /**
     * 일정하게 커집니다. {@code first + step * (레벨 - 1)}
     *
     * @param first 1레벨의 값
     * @param step 레벨마다 더할 값
     * @return 성장 방식
     */
    static Growth linear(double first, double step) { return level -> first + step * (level - 1); }

    /**
     * 갈수록 많이 커집니다. {@code base * 레벨^exponent}
     *
     * @param base 1레벨의 값
     * @param exponent 1이면 일정, 2면 제곱
     * @return 성장 방식
     */
    static Growth power(double base, double exponent) { return level -> base * Math.pow(Math.max(0, level), exponent); }

    /**
     * 레벨마다 같은 비율로 커집니다. {@code base * (1 + percent / 100)^(레벨 - 1)}
     *
     * @param base 1레벨의 값
     * @param percent 레벨마다 늘어나는 퍼센트
     * @return 성장 방식
     */
    static Growth compound(double base, double percent) { return level -> base * Math.pow(1 + percent / 100, level - 1); }

    /**
     * 처음에는 빠르게, 갈수록 느리게 최댓값에 가까워집니다.
     *
     * @param max 다가갈 값
     * @param half 최댓값의 절반이 되는 레벨
     * @return 성장 방식
     */
    static Growth saturating(double max, double half) { return level -> max * level / (level + half); }

    /**
     * 레벨마다 정한 값을 씁니다. 표보다 높은 레벨은 마지막 값을 씁니다.
     *
     * @param values 1레벨부터의 값
     * @return 성장 방식
     */
    static Growth table(double... values) {
        if (values.length == 0) throw new IllegalArgumentException("값을 하나 이상 적으세요.");
        double[] copy = Arrays.copyOf(values, values.length);
        return level -> copy[Math.clamp(level - 1, 0, copy.length - 1)];
    }

    /**
     * 결과를 정한 범위 안으로 제한합니다.
     *
     * @param min 최솟값
     * @param max 최댓값
     * @return 새 성장 방식
     */
    default Growth clamp(double min, double max) { return level -> Math.clamp(at(level), min, max); }

    /**
     * 결과를 정수로 내립니다.
     *
     * @return 새 성장 방식
     */
    default Growth floor() { return level -> Math.floor(at(level)); }

    /**
     * 1레벨에서 그 레벨이 될 때까지 필요한 값을 모두 더합니다.
     *
     * @param level 목표 레벨
     * @return 1레벨부터 {@code level - 1}레벨까지의 합
     */
    default double total(int level) {
        double sum = 0;
        for (int i = 1; i < level; i++) sum += at(i);
        return sum;
    }

    /**
     * 모은 경험치로 도달한 레벨을 계산합니다.
     *
     * @param total 지금까지 모은 값
     * @param max 최고 레벨
     * @return 1 이상 {@code max} 이하의 레벨
     */
    default int levelOf(double total, int max) {
        int level = 1;
        while (level < max && total >= at(level)) total -= at(level++);
        return level;
    }

    /**
     * 다음 레벨까지의 진행도를 계산합니다.
     *
     * @param total 지금까지 모은 값
     * @param max 최고 레벨
     * @return 0~1. 최고 레벨이면 1
     */
    default double progress(double total, int max) {
        int level = levelOf(total, max);
        return level >= max ? 1 : Math.clamp((total - total(level)) / at(level), 0, 1);
    }
}
