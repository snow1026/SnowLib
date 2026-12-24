package io.github.lumpq.snowlib.core.text;

import io.github.lumpq.snowlib.text.LegacyColors;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;

import java.lang.reflect.Method;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** PlaceholderAPI가 있을 때만 %...% 치환 (리플렉션이라 의존성 없음) */
public final class PapiBridge {
    // 외부에서 들어온 값의 %를 치환이 끝날 때까지 가려 두는 문자 (유니코드 사용자 정의 영역)
    private static final char GUARD = '\uE000';
    private static final char AMPERSAND = '\uE001';
    private static final Pattern PLACEHOLDER = Pattern.compile("%[^%\\s_]+_[^%]*%");
    private static final Pattern LEGACY_HEX = Pattern.compile("§[xX]((?:§[0-9a-fA-F]){6})");

    private Method method;

    /** 값 안의 %...%가 치환자로 해석되지 않게 함. 치환 후 unguard로 되돌려야 함 */
    public static String guard(String value) {
        return value.replace('%', GUARD);
    }

    public static String unguard(String text) {
        return text.replace(GUARD, '%');
    }

    /** mini가 true면 결과를 일반 텍스트로 escape하고 § 색만 MiniMessage로 바꿈 */
    public String apply(CommandSender context, String text, boolean mini) {
        if (!(context instanceof OfflinePlayer player) || text.indexOf('%') < 0
                || !Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return text;
        }
        return replace(text, token -> request(player, token), mini);
    }

    static String replace(String text, UnaryOperator<String> resolver, boolean mini) {
        StringBuilder out = new StringBuilder();
        Matcher matcher = PLACEHOLDER.matcher(text);
        int position = 0;
        while (matcher.find(position)) {
            String token = matcher.group();
            String value = resolver.apply(token);
            out.append(text, position, matcher.start());
            if (value == null || value.equals(token)) {
                out.append('%'); // 치환자가 아님: 닫는 %가 다음 치환자의 시작일 수 있음
                position = matcher.start() + 1;
            } else {
                out.append(mini ? toMini(value) : value);
                position = matcher.end();
            }
        }
        return out.append(text, position, text.length()).toString();
    }

    private static String toMini(String value) {
        String hex = LEGACY_HEX.matcher(value).replaceAll(m -> "§#" + m.group(1).replace("§", ""));
        return LegacyColors.toMini(hex.replace('&', AMPERSAND)).replace(AMPERSAND, '&').replace("§", "");
    }

    private String request(OfflinePlayer player, String token) {
        try {
            if (method == null) {
                Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
                method = api.getMethod("setPlaceholders", OfflinePlayer.class, String.class);
            }
            return (String) method.invoke(null, player, token);
        } catch (ReflectiveOperationException e) {
            return token;
        }
    }
}
