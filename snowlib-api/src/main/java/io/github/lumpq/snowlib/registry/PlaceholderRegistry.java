package io.github.lumpq.snowlib.registry;

import io.github.lumpq.snowlib.text.SnowPlaceholder;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.function.BiFunction;

/** MiniMessage 템플릿에서 사용하는 전역 placeholder를 관리합니다. */
@SuppressWarnings("unused")
public interface PlaceholderRegistry extends SnowRegistry<SnowPlaceholder> {
    /**
     * 결과를 일반 텍스트로 취급하는 placeholder를 등록합니다.
     * 반환된 문자열의 MiniMessage 태그 문자는 자동 이스케이프됩니다.
     *
     * @param owner placeholder 소유 플러그인
     * @param key 태그 이름; 템플릿에서 {@code <key>} 또는 {@code <key:arg>}로 사용
     * @param resolver sender(없으면 {@code null})와 콜론 구분 인자를 받아 결과를 반환
     */
    void register(Plugin owner, String key, BiFunction<CommandSender, List<String>, String> resolver);

    /**
     * 결과 문자열을 MiniMessage 조각으로 해석하는 placeholder를 등록합니다.
     * 결과가 태그로 처리되므로 신뢰할 수 있는 문자열만 반환해야 합니다.
     *
     * @param owner placeholder 소유 플러그인
     * @param key 태그 이름
     * @param resolver sender와 콜론 구분 인자를 받아 MiniMessage 문자열을 반환
     */
    void registerRaw(Plugin owner, String key, BiFunction<CommandSender, List<String>, String> resolver);

    /**
     * 전역 SnowLibrary placeholder를 해석하고 사용 가능한 경우 PlaceholderAPI 변환도 적용합니다.
     * 일반 placeholder와 PlaceholderAPI의 결과는 MiniMessage 태그로 해석되지 않도록 escape합니다.
     *
     * @param template 처리할 문자열
     * @param context 치환자에 전달할 sender; {@code null}일 수 있음
     * @return 치환된 문자열
     */
    String resolve(String template, CommandSender context);
}
