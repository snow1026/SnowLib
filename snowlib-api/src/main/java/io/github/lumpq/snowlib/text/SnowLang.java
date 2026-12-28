package io.github.lumpq.snowlib.text;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Set;

/**
 * 플레이어의 언어에 맞는 글을 보여 줍니다. 번역은 데이터 폴더의 {@code lang/ko_kr.yml}, {@code lang/en_us.yml}에 적습니다.
 *
 * <pre>{@code
 * SnowLang lang = SnowLang.load(this, "ko_kr", "en_us"); // 처음 것이 기본 언어
 * lang.send(player, "shop.bought", "item", "빵", "count", 3);
 * }</pre>
 *
 * <pre>{@code
 * # lang/ko_kr.yml
 * shop:
 *   bought: "<green><item>을(를) <count>개 샀습니다"
 * }</pre>
 *
 * <p>GUI, 아이템, HUD, 홀로그램, yml처럼 {@link SnowText}를 쓰는 모든 곳에서는 {@code <t:shop.title>}이라고 적으면 보는 사람의
 * 언어로 바뀝니다. 다른 플러그인과 이름이 겹치면 {@code <t:myplugin:shop.title>}처럼 플러그인 이름을 붙이세요. 뒤에 붙인 값은
 * 번역 안의 {@code <arg1>}, {@code <arg2>}에 들어갑니다.
 *
 * <p>언어는 {@code en_gb}가 없으면 {@code en_us}처럼 같은 말, 그다음 기본 언어 순서로 찾습니다. 이미 만든 아이템은 만들 때의 언어를
 * 그대로 유지합니다.
 */
@SuppressWarnings("unused")
public interface SnowLang {
    /**
     * 번역 파일을 읽습니다. 파일이 없으면 JAR의 {@code lang} 폴더에서 복사하고, {@code lang} 폴더에 사용자가 추가한 다른 언어도 함께
     * 읽습니다. 파일에 없는 글은 JAR의 내용을 쓰므로 버전이 올라가도 새 글이 빠지지 않습니다.
     *
     * @param plugin 플러그인
     * @param standard 기본 언어; 예: {@code ko_kr}
     * @param more JAR에 함께 넣은 다른 언어
     * @return 번역
     */
    static SnowLang load(Plugin plugin, String standard, String... more) { return SnowProvider.get().lang(plugin, standard, List.of(more)); }

    /**
     * 플레이어가 보는 언어를 구합니다.
     *
     * @param viewer 볼 사람
     * @return {@code ko_kr} 형식; 콘솔이면 SnowLibrary의 {@code language.default}
     */
    static String localeOf(CommandSender viewer) { return SnowProvider.get().localeOf(viewer); }

    /**
     * 클라이언트 설정 대신 쓸 언어를 정합니다. 플레이어에게 저장되어 다시 접속해도 유지됩니다.
     *
     * @param player 플레이어
     * @param locale 언어; {@code null}이면 클라이언트 설정을 따름
     */
    static void locale(Player player, String locale) { SnowProvider.get().locale(player, locale); }

    /**
     * 보는 사람의 언어로 바뀌는 글을 만듭니다. GUI와 아이템에도 그대로 쓸 수 있습니다.
     *
     * @param key 글 이름; 예: {@code shop.title}
     * @param values 이름과 값을 번갈아; 번역의 {@code <이름>}에 들어감
     * @return 글
     * @throws IllegalArgumentException 이름과 값의 짝이 맞지 않는 경우
     */
    SnowText text(String key, Object... values);

    /**
     * 채팅으로 보냅니다.
     *
     * @param viewer 받을 사람
     * @param key 글 이름
     * @param values 이름과 값을 번갈아
     */
    default void send(CommandSender viewer, String key, Object... values) { text(key, values).send(viewer); }

    /**
     * 액션바에 표시합니다.
     *
     * @param player 플레이어
     * @param key 글 이름
     * @param values 이름과 값을 번갈아
     */
    default void actionBar(Player player, String key, Object... values) { text(key, values).actionBar(player); }

    /**
     * 화면 가운데에 표시합니다. 작은 글은 {@code key} 뒤에 {@code -sub}를 붙인 이름이 있으면 함께 표시합니다.
     *
     * @param player 플레이어
     * @param key 글 이름
     * @param values 이름과 값을 번갈아
     */
    default void title(Player player, String key, Object... values) { text(key, values).title(player, has(key + "-sub") ? text(key + "-sub", values) : null); }

    /**
     * 모두에게 각자의 언어로 보냅니다.
     *
     * @param key 글 이름
     * @param values 이름과 값을 번갈아
     */
    default void broadcast(String key, Object... values) { text(key, values).broadcast(); }

    /**
     * 기본 언어에 글이 있는지 확인합니다.
     *
     * @param key 글 이름
     * @return 있으면 {@code true}
     */
    boolean has(String key);

    /**
     * 읽은 언어를 반환합니다.
     *
     * @return {@code ko_kr} 형식의 이름
     */
    Set<String> locales();

    /**
     * 기본 언어에는 있지만 이 언어에는 없는 글을 찾습니다.
     *
     * @param locale 언어
     * @return 글 이름
     */
    List<String> missing(String locale);
}
