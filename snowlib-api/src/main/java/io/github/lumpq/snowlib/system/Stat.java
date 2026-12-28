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
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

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

    /** {@link Stat}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<Stat, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, Stat.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 기본값을 정합니다.
         *
         * @param value 숫자나 수식. {@code "level * 2"}처럼 다른 값으로 정할 수 있음
         * @return 이 builder
         */
        public Builder base(Object value) { return set("base", value); }

        /**
         * 최솟값과 최댓값을 정합니다.
         *
         * @param min 최솟값
         * @param max 최댓값
         * @return 이 builder
         */
        public Builder range(double min, double max) { return set("min", min).set("max", max); }

        /**
         * 표시 형식을 정합니다.
         *
         * @param decimals 소수점 자리
         * @param suffix 뒤에 붙일 단위. 예: {@code %}
         * @return 이 builder
         */
        public Builder format(int decimals, String suffix) { return set("decimals", decimals).set("suffix", suffix); }

        /**
         * 바닐라 속성에 연결합니다.
         *
         * @param attribute {@code max_health} 같은 속성 이름
         * @param value 속성에 더할 수식. {@code value}가 능력치의 값
         * @return 이 builder
         */
        public Builder attribute(String attribute, Object value) { return set("attribute", attribute).set("attribute-value", value); }
    }
}
