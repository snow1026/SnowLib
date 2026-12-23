package io.github.lumpq.snowlib.core.text;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;

import java.lang.reflect.Method;

/** PlaceholderAPI가 있을 때만 %...% 치환 (리플렉션이라 의존성 없음) */
public final class PapiBridge {
    private Method method;

    public String apply(CommandSender context, String text) {
        if (!(context instanceof OfflinePlayer player) || text.indexOf('%') < 0
                || !Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return text;
        }
        try {
            if (method == null) {
                Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
                method = api.getMethod("setPlaceholders", OfflinePlayer.class, String.class);
            }
            return (String) method.invoke(null, player, text);
        } catch (ReflectiveOperationException e) {
            return text;
        }
    }
}
