package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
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
    static EntryBuilder<DamageType> builder(Plugin plugin, String name) { return new EntryBuilder<>(plugin, DamageType.class, name); }

    /** {@return 정의에 적은 태그} */
    List<String> tags();
}
