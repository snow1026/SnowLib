package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

import java.util.Map;

/**
 * 클라이언트 언어 설정에 따라 다르게 보이는 문장을 서버 리소스팩에 추가합니다.
 *
 * <p>MiniMessage에서 {@code <lang:key>}로 사용합니다. Paper와 Folia에서만 보이며, 팩을 적용하지 않은 플레이어에게는
 * key가 그대로 표시됩니다. 바닐라 key를 사용하면 바닐라 문장이 바뀝니다.
 */
@SuppressWarnings("unused")
public final class PackLanguage {
    private PackLanguage() {}

    /**
     * 한 언어의 문장을 등록합니다. 같은 플러그인이 같은 언어를 다시 등록하면 이전 내용을 대체합니다.
     *
     * @param plugin 문장을 소유할 플러그인
     * @param locale {@code ko_kr} 형식의 언어 코드
     * @param texts key와 문장
     * @throws IllegalArgumentException 언어 코드의 형식이 잘못된 경우
     */
    public static void register(Plugin plugin, String locale, Map<String, String> texts) {
        SnowProvider.get().pack().registerLanguage(plugin, locale, texts);
    }
}
