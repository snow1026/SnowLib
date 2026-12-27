package io.github.lumpq.snowlib.text;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.component.SnowComponent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Map;

/**
 * MiniMessage 템플릿과 치환 변수를 보관하고 다양한 출력 형식으로 변환하는 텍스트 builder입니다.
 *
 * <p>{@link #build(CommandSender)} 결과는 SnowLibrary placeholder, 템플릿 변수 및 사용 가능한
 * PlaceholderAPI 변환을 적용한 MiniMessage 문자열입니다. {@link #with(String, Object)}는 일반 텍스트를
 * 안전하게 삽입하고, {@link #raw(String, String)}은 값 자체를 MiniMessage로 해석합니다.
 *
 * <pre>{@code
 * SnowText.of("<green>환영합니다, <name>!")
 *         .with("name", player.getName())
 *         .send(player);
 * }</pre>
 *
 * <p>불변 객체입니다. {@code with}와 {@code raw}는 새 객체를 반환하므로 반환값을 사용해야 합니다. 상수로 두고 공유해도 안전합니다.
 *
 * <p>Spigot에서는 legacy 색 코드로 변환해 출력하므로 click, hover, gradient 등은 제거되고 텍스트만 남습니다.
 *
 * <p>PlaceholderAPI의 {@code %...%}는 템플릿과 {@code raw} 값에서만 변환하며, {@code with}로 넣은 값은 그대로 표시합니다.
 * 변환 결과는 일반 텍스트로 취급하고 {@code §} 색 코드만 반영하므로 결과 안의 MiniMessage 태그는 해석하지 않습니다.
 */
@SuppressWarnings("unused")
public interface SnowText extends SnowComponent<SnowText, String> {
    /**
     * MiniMessage 템플릿으로 텍스트 builder를 생성합니다.
     *
     * @param mini MiniMessage 템플릿
     * @return 텍스트 builder
     */
    static SnowText of(String mini) {
        return SnowProvider.get().text(mini);
    }

    /**
     * {@code &a}, {@code &l}, {@code &#rrggbb}, {@code §} 형식의 legacy 문자열을 변환해 builder를 생성합니다.
     *
     * <p>변환 과정에서 기존 색·서식 문자는 MiniMessage 태그로 바뀌고 일반 꺾쇠괄호 문자는 escape됩니다.
     *
     * @param legacy legacy 색 코드가 포함된 입력
     * @return 변환된 MiniMessage 템플릿 builder
     */
    static SnowText ofLegacy(String legacy) {
        return of(LegacyColors.toMini(legacy));
    }

    /**
     * 문자열의 backslash와 {@code <}를 escape하여 MiniMessage tag로 해석되지 않게 합니다.
     *
     * @param value escape할 문자열
     * @return MiniMessage 템플릿에 안전하게 삽입할 수 있는 문자열
     */
    static String escape(String value) {
        return value.replace("\\", "\\\\").replace("<", "\\<");
    }

    /**
     * 비율만큼 채운 막대를 만듭니다. 예: {@code bar(0.3, 10, "<red>|", "<gray>|")}.
     *
     * @param ratio 0부터 1까지의 비율
     * @param size 전체 칸 수
     * @param full 채운 칸의 글
     * @param empty 빈 칸의 글
     * @return 이어진 글
     */
    static String bar(double ratio, int size, String full, String empty) {
        int filled = Math.clamp(Math.round((Double.isFinite(ratio) ? ratio : 0) * size), 0, size);
        return full.repeat(filled) + empty.repeat(size - filled);
    }

    /**
     * 이 builder가 보관하는 치환 전 MiniMessage template을 반환합니다.
     *
     * @return 원본 template 문자열
     */
    String template();

    /**
     * 여러 변수를 한 번에 설정한 텍스트 builder를 반환합니다. 기존 builder는 변경되지 않습니다.
     *
     * @param values 변수 이름과 일반 텍스트 값의 맵
     * @return 변수가 병합된 builder
     */
    SnowText with(Map<String, ?> values);

    /**
     * sender context를 사용해 MiniMessage placeholder와 변수를 적용한 문자열을 반환합니다.
     *
     * @param context sender별 placeholder 처리에 사용할 sender
     * @return 처리된 MiniMessage 문자열
     */
    default String mini(CommandSender context) { return build(context); }

    /**
     * sender context 없이 MiniMessage 문자열을 반환합니다.
     *
     * @return 처리된 MiniMessage 문자열
     */
    default String mini() { return build(); }

    /**
     * 지정 sender에게 MiniMessage 형식 텍스트를 보냅니다.
     *
     * @param sender 메시지 수신자
     */
    void send(CommandSender sender);

    /**
     * 플레이어에게 action bar 텍스트를 보냅니다.
     *
     * @param player 메시지 수신 플레이어
     */
    void actionBar(Player player);

    /**
     * 플레이어에게 제목과 선택적 부제목을 표시합니다.
     *
     * @param player 대상 플레이어
     * @param subtitle 부제목; 표시하지 않을 경우 {@code null}
     * @param fadeIn 시작 fade 시간(틱)
     * @param stay 유지 시간(틱)
     * @param fadeOut 종료 fade 시간(틱)
     */
    void title(Player player, SnowText subtitle, int fadeIn, int stay, int fadeOut);

    /**
     * 10 tick fade-in, 70 tick 표시, 20 tick fade-out의 기본 시간으로 제목을 보냅니다.
     *
     * @param player 제목 수신 플레이어
     * @param subtitle 제목과 함께 표시할 부제목 텍스트
     */
    default void title(Player player, SnowText subtitle) {
        title(player, subtitle, 10, 70, 20);
    }

    /** 온라인 플레이어 전원과 콘솔에 보냅니다. placeholder는 수신자마다 따로 적용됩니다. */
    void broadcast();

    /**
     * 처리된 텍스트를 Bukkit legacy 색 코드 문자열로 반환합니다.
     *
     * @param context sender별 placeholder와 PlaceholderAPI에 사용할 context
     * @return legacy 색 코드가 포함될 수 있는 문자열
     */
    String legacy(CommandSender context);

    /**
     * context 없이 legacy 문자열을 반환합니다.
     *
     * @return 변환된 legacy 문자열
     */
    default String legacy() { return legacy(null); }

    /**
     * 색·서식 태그를 제외한 일반 문자열을 반환합니다.
     *
     * @param context sender별 치환에 사용할 context
     * @return 사람이 읽을 수 있는 일반 문자열
     */
    String plain(CommandSender context);

    /**
     * context 없이 일반 문자열을 반환합니다.
     *
     * @return 색·서식 markup이 제거된 문자열
     */
    default String plain() { return plain(null); }
}
