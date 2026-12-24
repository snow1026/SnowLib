package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.pack.FontTexture;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** 어디서나 쓸 수 있는 기본 치환자: &lt;player&gt;, &lt;uuid&gt;, &lt;world&gt;, &lt;x&gt;, &lt;y&gt;, &lt;z&gt;, &lt;ping&gt;, &lt;online&gt;, &lt;max_players&gt; */
@SuppressWarnings("unused")
final class BuiltinPlaceholders {
    private BuiltinPlaceholders() {}

    static void register(Plugin plugin) {
        SnowRegistry.registerPlaceholder(plugin, "player", (sender, args) -> sender == null ? "" : sender.getName());
        SnowRegistry.registerPlaceholder(plugin, "uuid", (sender, args) -> sender instanceof Player p ? p.getUniqueId().toString() : "");
        SnowRegistry.registerPlaceholder(plugin, "world", (sender, args) -> sender instanceof Player p ? p.getWorld().getName() : "");
        SnowRegistry.registerPlaceholder(plugin, "x", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getLocation().getBlockX()) : "");
        SnowRegistry.registerPlaceholder(plugin, "y", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getLocation().getBlockY()) : "");
        SnowRegistry.registerPlaceholder(plugin, "z", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getLocation().getBlockZ()) : "");
        SnowRegistry.registerPlaceholder(plugin, "ping", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getPing()) : "");
        SnowRegistry.registerPlaceholder(plugin, "online", (sender, args) -> String.valueOf(Bukkit.getOnlinePlayers().size()));
        SnowRegistry.registerPlaceholder(plugin, "max_players", (sender, args) -> String.valueOf(Bukkit.getMaxPlayers()));
        // <glyph:이름>, <glyph:플러그인:이름>: 리소스팩의 글자 이미지
        SnowRegistry.placeholders().registerRaw(plugin, "glyph", (sender, args) ->
                args.isEmpty() ? "" : SnowImpl.get().pack().icon(FontTexture.fromId(String.join(":", args))));
        // <shift:-8>: 다음 글자를 옆으로 옮김
        SnowRegistry.placeholders().registerRaw(plugin, "shift", (sender, args) ->
                args.isEmpty() ? "" : SnowImpl.get().pack().shift(Math.clamp(Integer.parseInt(args.getFirst()), -1024, 1024)));
    }
}
