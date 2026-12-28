package io.github.lumpq.snowlib.math;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 확률과 무작위 값을 다루는 도우미입니다. 확률은 모두 0~100의 퍼센트입니다.
 *
 * <pre>{@code
 * if (Chance.percent(25)) dropRareItem();
 * double damage = Chance.around(20, 10); // 18~22
 * }</pre>
 *
 * <p>가중치로 고르려면 {@link Weighted}, 실패할수록 확률이 오르게 하려면 {@link Pity}를 쓰세요.
 */
public final class Chance {
    private Chance() {}

    /**
     * 정한 확률로 {@code true}를 반환합니다.
     *
     * @param percent 0~100. 0 이하는 항상 실패, 100 이상은 항상 성공
     * @return 성공했는지 여부
     */
    public static boolean percent(double percent) { return percent > 0 && ThreadLocalRandom.current().nextDouble(100) < percent; }

    /**
     * 두 값 사이의 실수를 고릅니다.
     *
     * @param first 한쪽 끝
     * @param second 다른 쪽 끝
     * @return 사이의 값
     */
    public static double between(double first, double second) { return first == second ? first : ThreadLocalRandom.current().nextDouble(Math.min(first, second), Math.max(first, second)); }

    /**
     * 두 값 사이의 정수를 고릅니다. 양쪽 끝을 모두 포함합니다.
     *
     * @param first 한쪽 끝
     * @param second 다른 쪽 끝
     * @return 사이의 값
     */
    public static int between(int first, int second) { return (int) ThreadLocalRandom.current().nextLong(Math.min(first, second), Math.max(first, second) + 1L); }

    /**
     * 값을 위아래로 흔듭니다. 피해량을 조금씩 다르게 할 때 씁니다.
     *
     * @param value 가운데 값
     * @param percent 흔들 폭(퍼센트). 10이면 90%~110%
     * @return 흔들린 값
     */
    public static double around(double value, double percent) { return value * (1 + between(-percent, percent) / 100); }

    /**
     * 평균에 가까운 값이 자주 나오는 정규분포 값을 고릅니다.
     *
     * @param mean 평균
     * @param deviation 표준편차. 값의 약 68%가 평균±표준편차 안에 들어감
     * @return 고른 값
     */
    public static double normal(double mean, double deviation) { return mean + ThreadLocalRandom.current().nextGaussian() * deviation; }

    /**
     * 목록에서 하나를 고릅니다.
     *
     * @param values 비어 있지 않은 목록
     * @param <T> 값의 타입
     * @return 고른 값
     * @throws IllegalArgumentException 목록이 비어 있는 경우
     */
    public static <T> T pick(Collection<T> values) {
        if (values.isEmpty()) throw new IllegalArgumentException("고를 값이 없습니다.");
        List<T> list = values instanceof List<T> already ? already : new ArrayList<>(values);
        return list.get(ThreadLocalRandom.current().nextInt(list.size()));
    }

    /**
     * 여러 값 중 하나를 고릅니다.
     *
     * @param values 후보
     * @param <T> 값의 타입
     * @return 고른 값
     */
    @SafeVarargs
    public static <T> T pick(T... values) { return values[ThreadLocalRandom.current().nextInt(values.length)]; }

    /**
     * 겹치지 않게 여러 개를 고릅니다.
     *
     * @param values 후보
     * @param count 고를 개수. 후보보다 많으면 전부
     * @param <T> 값의 타입
     * @return 순서가 섞인 새 목록
     */
    public static <T> List<T> pick(Collection<T> values, int count) {
        List<T> list = new ArrayList<>(values);
        Collections.shuffle(list, ThreadLocalRandom.current());
        return new ArrayList<>(list.subList(0, Math.clamp(count, 0, list.size())));
    }
}
