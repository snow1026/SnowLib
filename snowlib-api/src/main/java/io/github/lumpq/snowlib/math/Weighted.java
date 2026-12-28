package io.github.lumpq.snowlib.math;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * 가중치가 클수록 자주 나오는 추첨입니다. 뽑기, 전리품, 보스 패턴 고르기에 씁니다.
 *
 * <pre>{@code
 * Weighted<String> box = Weighted.<String>of().add("일반", 90).add("희귀", 9).add("전설", 1);
 * String prize = box.pick();
 * double percent = box.chance("전설"); // 1.0
 * }</pre>
 *
 * @param <T> 뽑을 값의 타입
 */
public final class Weighted<T> {
    private final Map<T, Double> entries = new LinkedHashMap<>();

    private Weighted() {}

    /**
     * 빈 추첨을 만듭니다.
     *
     * @param <T> 뽑을 값의 타입
     * @return 새 추첨
     */
    public static <T> Weighted<T> of() { return new Weighted<>(); }

    /**
     * 값과 가중치로 추첨을 만듭니다.
     *
     * @param weights 값마다의 가중치
     * @param <T> 뽑을 값의 타입
     * @return 새 추첨
     */
    public static <T> Weighted<T> of(Map<T, ? extends Number> weights) {
        Weighted<T> result = new Weighted<>();
        weights.forEach((value, weight) -> result.add(value, weight.doubleValue()));
        return result;
    }

    /**
     * 후보를 추가합니다. 이미 있으면 가중치를 더합니다.
     *
     * @param value 후보
     * @param weight 0 이상의 가중치. 합이 100일 필요는 없음
     * @return 이 추첨
     */
    public Weighted<T> add(T value, double weight) {
        if (!(weight >= 0) || Double.isInfinite(weight)) throw new IllegalArgumentException("가중치는 0 이상의 숫자여야 합니다: " + weight);
        entries.merge(value, weight, Double::sum);
        return this;
    }

    /**
     * 조건에 맞는 후보의 가중치를 몇 배로 바꾼 새 추첨을 만듭니다. 행운 능력치처럼 특정 등급만 잘 나오게 할 때 씁니다.
     *
     * @param who 바꿀 후보
     * @param times 곱할 값
     * @return 새 추첨; 이 추첨은 바뀌지 않음
     */
    public Weighted<T> boost(Predicate<T> who, double times) {
        Weighted<T> result = new Weighted<>();
        entries.forEach((value, weight) -> result.add(value, who.test(value) ? weight * times : weight));
        return result;
    }

    /**
     * 하나를 뽑습니다.
     *
     * @return 뽑힌 값; 후보가 없거나 가중치가 모두 0이면 {@code null}
     */
    public T pick() { return pick(value -> true); }

    /**
     * 조건에 맞는 후보 중에서 하나를 뽑습니다.
     *
     * @param filter 뽑을 수 있는 후보
     * @return 뽑힌 값; 맞는 후보가 없으면 {@code null}
     */
    public T pick(Predicate<T> filter) {
        double total = 0;
        for (Map.Entry<T, Double> entry : entries.entrySet()) if (filter.test(entry.getKey())) total += entry.getValue();
        if (total <= 0) return null;
        double left = ThreadLocalRandom.current().nextDouble(total);
        T last = null;
        for (Map.Entry<T, Double> entry : entries.entrySet()) {
            if (entry.getValue() <= 0 || !filter.test(entry.getKey())) continue;
            last = entry.getKey();
            if ((left -= entry.getValue()) < 0) break;
        }
        return last;
    }

    /**
     * 여러 번 뽑습니다.
     *
     * @param count 뽑을 횟수
     * @param distinct 같은 값이 두 번 나오지 않게 할지 여부
     * @return 뽑힌 순서의 목록. 후보가 모자라면 더 짧을 수 있음
     */
    public List<T> pick(int count, boolean distinct) {
        List<T> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            T value = pick(candidate -> !distinct || !result.contains(candidate));
            if (value == null) break;
            result.add(value);
        }
        return result;
    }

    /**
     * 한 번 뽑을 때 그 값이 나올 확률을 계산합니다. 확률표를 보여 줄 때 씁니다.
     *
     * @param value 후보
     * @return 0~100의 퍼센트
     */
    public double chance(T value) {
        double total = entries.values().stream().mapToDouble(Double::doubleValue).sum();
        return total <= 0 ? 0 : entries.getOrDefault(value, 0.0) / total * 100;
    }

    /**
     * 후보와 가중치를 반환합니다.
     *
     * @return 추가한 순서의 복사본
     */
    public Map<T, Double> entries() { return new LinkedHashMap<>(entries); }
}
