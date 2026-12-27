package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 쓰고 차오르는 숫자입니다. 마나, 기력, 분노, 체온처럼 최댓값이 있는 값에 씁니다. yml에서는 {@code content/gauges}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code max}, {@code start}, {@code regen}(초당 변화량; 음수면 줄어듦), {@code regen-delay}(쓴 뒤 다시 차기까지), {@code reset-on-death},
 * {@code on-empty}, {@code on-full}(효과 목록)
 */
public interface Gauge extends SnowEntry {
    /**
     * ID로 게이지를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 게이지
     */
    static Gauge fromId(String id) { return SnowProvider.get().systems().entry(Gauge.class, id); }

    /** {@return 정의된 모든 게이지} */
    static List<Gauge> all() { return SnowProvider.get().systems().entries(Gauge.class); }

    /**
     * 코드로 게이지를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static EntryBuilder<Gauge> builder(Plugin plugin, String name) { return new EntryBuilder<>(plugin, Gauge.class, name); }

    /**
     * 현재 값을 구합니다.
     *
     * @param entity 엔티티
     * @return 0부터 최댓값까지의 값
     */
    double value(LivingEntity entity);

    /**
     * 최댓값을 구합니다.
     *
     * @param entity 엔티티
     * @return 최댓값
     */
    double max(LivingEntity entity);

    /**
     * 값을 정합니다. 범위를 벗어나면 잘립니다.
     *
     * @param entity 엔티티
     * @param value 새 값
     */
    void set(LivingEntity entity, double value);

    /**
     * 값을 더하거나 뺍니다.
     *
     * @param entity 엔티티
     * @param amount 더할 값; 음수면 뺌
     */
    void add(LivingEntity entity, double amount);

    /**
     * 충분할 때만 뺍니다.
     *
     * @param entity 엔티티
     * @param amount 쓸 양
     * @return 모자라서 빼지 않았으면 {@code false}
     */
    boolean take(LivingEntity entity, double amount);
}
