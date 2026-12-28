package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 물리, 화염, 독처럼 피해를 구분하는 이름입니다. yml에서는 {@code content/damage_types}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code tags}, {@code causes}(이 종류로 볼 바닐라 피해 원인), {@code ignore-armor}, {@code indicator}(피해 숫자), {@code critical-indicator}
 *
 * <p>종류마다 다른 계산은 {@code content/damage_stages}의 단계나 {@link DamageStage}로 정합니다.
 */
public interface DamageType extends SnowEntry {
    /**
     * ID로 피해 종류를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static DamageType fromId(String id) { return SnowProvider.get().systems().entry(DamageType.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<DamageType> all() { return SnowProvider.get().systems().entries(DamageType.class); }

    /**
     * 코드로 피해 종류를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@return 정의에 적은 태그} */
    List<String> tags();

    /** {@link DamageType}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<DamageType, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, DamageType.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 태그를 정합니다.
         *
         * @param tags {@code magic}처럼 여러 종류를 묶는 이름
         * @return 이 builder
         */
        public Builder tags(String... tags) { return list("tags", (Object[]) tags); }

        /**
         * 이 종류로 볼 바닐라 피해 원인을 정합니다.
         *
         * @param causes 피해 원인
         * @return 이 builder
         */
        public Builder causes(EntityDamageEvent.DamageCause... causes) { return list("causes", java.util.Arrays.stream(causes).map(cause -> (Object) cause.name()).toArray()); }

        /**
         * 갑옷과 저항을 무시합니다.
         *
         * @return 이 builder
         */
        public Builder ignoreArmor() { return set("ignore-armor", true); }

        /**
         * 맞은 자리에 떠오르는 피해 숫자를 정합니다.
         *
         * @param mini {@code <damage>}가 숫자로 바뀌는 글
         * @param critical 치명타일 때의 글
         * @return 이 builder
         */
        public Builder indicator(String mini, String critical) { return set("indicator", mini).set("critical-indicator", critical); }
    }
}
