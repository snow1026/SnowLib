package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 장비, 상태 효과, 프로필처럼 여러 곳에서 더해지는 숫자입니다. yml에서는 {@code content/stats}에 정의합니다.
 *
 * <p>계산 순서는 (기본값 + 더하기) × (1 + 퍼센트의 합) × 곱하기이고, 마지막에 최솟값과 최댓값으로 자릅니다. 기본값은 수식이라 다른 능력치로 정할 수 있습니다.
 *
 * <p>설정: {@code name}, {@code base}, {@code min}, {@code max}, {@code decimals}, {@code suffix}, {@code attribute}(연결할 바닐라 속성), {@code attribute-value}(속성에 더할 수식)
 */
public interface Stat extends SnowEntry {
    /**
     * ID로 능력치를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 능력치
     */
    static Stat fromId(String id) { return SnowProvider.get().systems().entry(Stat.class, id); }

    /** {@return 정의된 모든 능력치} */
    static List<Stat> all() { return SnowProvider.get().systems().entries(Stat.class); }

    /**
     * 코드로 능력치를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static EntryBuilder<Stat> builder(Plugin plugin, String name) { return new EntryBuilder<>(plugin, Stat.class, name); }

    /**
     * 최종 값을 구합니다.
     *
     * @param entity 엔티티
     * @return 모든 증감을 적용한 값
     */
    double value(LivingEntity entity);

    /**
     * 지금 적용된 증감을 봅니다.
     *
     * @param entity 엔티티
     * @return 장비, 상태 효과 등 모든 곳에서 온 증감
     */
    List<StatModifier> modifiers(LivingEntity entity);

    /**
     * 증감을 추가합니다. 같은 출처의 증감이 있으면 바꿉니다.
     *
     * @param entity 엔티티
     * @param modifier 증감
     */
    void add(LivingEntity entity, StatModifier modifier);

    /**
     * {@link #add}로 추가한 증감을 지웁니다.
     *
     * @param entity 엔티티
     * @param source 출처
     */
    void remove(LivingEntity entity, String source);

    /**
     * 소수점과 단위를 붙여 글로 바꿉니다.
     *
     * @param value 값
     * @return 표시할 글
     */
    String format(double value);
}
