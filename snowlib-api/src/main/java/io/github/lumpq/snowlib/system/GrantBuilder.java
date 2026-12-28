package io.github.lumpq.snowlib.system;

import org.bukkit.plugin.Plugin;

/**
 * 능력치와 기술을 함께 주는 항목의 builder입니다.
 *
 * @param <T> 항목의 타입
 * @param <B> builder 자신의 타입
 */
public class GrantBuilder<T extends SnowEntry, B extends GrantBuilder<T, B>> extends EntryBuilder<T, B> {
    /**
     * 각 타입의 {@code builder(...)}로 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param type 항목의 타입
     * @param name 이름
     */
    protected GrantBuilder(Plugin plugin, Class<T> type, String name) { super(plugin, type, name); }

    /**
     * 능력치를 줍니다. 여러 번 부를 수 있습니다.
     *
     * @param stat 능력치의 이름
     * @param value 더할 숫자나 수식. {@code "10%"}는 퍼센트, {@code "x1.5"}는 곱하기
     * @return 이 builder
     */
    public B stat(String stat, Object value) { return set("stats." + stat, value); }

    /**
     * 기술을 줍니다. 여러 번 부를 수 있습니다.
     *
     * @param ability 기술의 이름
     * @param level 레벨인 숫자나 수식
     * @return 이 builder
     */
    public B ability(String ability, Object level) { return set("abilities." + ability, level); }
}
