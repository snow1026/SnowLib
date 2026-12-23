package io.github.lumpq.snowlib.text;

import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.function.BiFunction;

/**
 * 텍스트 태그 이름과 sender별 치환 callback의 정의입니다.
 *
 * @param key 대소문자를 구분하지 않는 태그 이름
 * @param resolver sender와 tag 인자 목록을 받아 대체 문자열을 반환; sender와 결과는 {@code null}일 수 있음
 * @param raw {@code true}이면 결과를 MiniMessage로 해석하고, 아니면 일반 텍스트로 escape
 */
public record SnowPlaceholder(
        String key,
        BiFunction<CommandSender, List<String>, String> resolver,
        boolean raw) {

    /**
     * resolver 결과를 일반 텍스트로 취급하는 placeholder를 만듭니다.
     *
     * @param key 태그 이름
     * @param resolver sender 및 콜론 구분 인자를 받는 callback
     * @return 소문자 key가 적용된 일반 텍스트 placeholder
     */
    public static SnowPlaceholder plain(String key, BiFunction<CommandSender, List<String>, String> resolver) {
        return new SnowPlaceholder(key.toLowerCase(java.util.Locale.ROOT), resolver, false);
    }

    /**
     * resolver 결과를 MiniMessage로 해석하는 placeholder를 만듭니다.
     *
     * <p>결과가 태그로 해석되므로 사용자 입력 등 신뢰할 수 없는 문자열을 그대로 반환하지 마세요.
     *
     * @param key 태그 이름
     * @param resolver sender 및 콜론 구분 인자를 받는 callback
     * @return 소문자 key가 적용된 raw placeholder
     */
    public static SnowPlaceholder raw(String key, BiFunction<CommandSender, List<String>, String> resolver) {
        return new SnowPlaceholder(key.toLowerCase(java.util.Locale.ROOT), resolver, true);
    }
}
