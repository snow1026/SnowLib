package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.action.Variables;
import io.github.lumpq.snowlib.hook.Bedrock;
import io.github.lumpq.snowlib.network.Network;
import io.github.lumpq.snowlib.network.NetworkServer;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.pack.FontTexture;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** 어디서나 쓸 수 있는 기본 치환자: &lt;player&gt;, &lt;uuid&gt;, &lt;world&gt;, &lt;x&gt;, &lt;y&gt;, &lt;z&gt;, &lt;ping&gt;, &lt;online&gt;, &lt;max_players&gt; 등 */
@SuppressWarnings("unused")
final class BuiltinPlaceholders {
    private BuiltinPlaceholders() {}

    static void register(Plugin plugin) {
        SnowRegistry.registerPlaceholder(plugin, "player", (sender, args) -> sender == null ? "" : sender.getName());
        // <t:글 이름>: 보는 사람의 언어로. 보통은 SnowText가 먼저 바꾸고, 다른 치환자의 값에 들어 있던 것만 여기서 처리함
        SnowRegistry.placeholders().registerRaw(plugin, "t", (sender, args) -> args.isEmpty() ? "" : SnowImpl.get().languages().resolve(sender, args));
        SnowRegistry.registerPlaceholder(plugin, "locale", (sender, args) -> SnowLang.localeOf(sender));
        SnowRegistry.registerPlaceholder(plugin, "uuid", (sender, args) -> sender instanceof Player p ? p.getUniqueId().toString() : "");
        SnowRegistry.registerPlaceholder(plugin, "world", (sender, args) -> sender instanceof Player p ? p.getWorld().getName() : "");
        SnowRegistry.registerPlaceholder(plugin, "x", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getLocation().getBlockX()) : "");
        SnowRegistry.registerPlaceholder(plugin, "y", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getLocation().getBlockY()) : "");
        SnowRegistry.registerPlaceholder(plugin, "z", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getLocation().getBlockZ()) : "");
        SnowRegistry.registerPlaceholder(plugin, "ping", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getPing()) : "");
        // java 또는 bedrock
        SnowRegistry.registerPlaceholder(plugin, "client", (sender, args) -> sender instanceof Player p ? Bedrock.is(p) ? "bedrock" : "java" : "");
        // <server>, <network_online>, <network_online:서버나 묶음>: 여러 서버를 이었을 때
        SnowRegistry.registerPlaceholder(plugin, "server", (sender, args) -> Network.server().name());
        SnowRegistry.registerPlaceholder(plugin, "network_online", (sender, args) -> String.valueOf(args.isEmpty() ? Network.online()
                : Network.servers().stream().filter(server -> server.name().equalsIgnoreCase(args.getFirst()) || server.group().equalsIgnoreCase(args.getFirst())).mapToInt(NetworkServer::players).sum()));
        SnowRegistry.registerPlaceholder(plugin, "tps", (sender, args) -> String.format(Locale.ROOT, "%.1f", Perf.tps()));
        SnowRegistry.registerPlaceholder(plugin, "online", (sender, args) -> String.valueOf(Bukkit.getOnlinePlayers().size()));
        SnowRegistry.registerPlaceholder(plugin, "max_players", (sender, args) -> String.valueOf(Bukkit.getMaxPlayers()));
        SnowRegistry.registerPlaceholder(plugin, "health", (sender, args) -> sender instanceof Player p ? whole(p.getHealth()) : "");
        SnowRegistry.registerPlaceholder(plugin, "max_health", (sender, args) -> sender instanceof Player p ? whole(maxHealth(p)) : "");
        SnowRegistry.registerPlaceholder(plugin, "shield", (sender, args) -> sender instanceof Player p ? whole(Combat.shield(p)) : "");
        SnowRegistry.registerPlaceholder(plugin, "combo", (sender, args) -> sender instanceof Player p ? String.valueOf(Combat.combo(p, Duration.ofSeconds(3))) : "");
        // <fighting> 또는 <fighting:15>: 전투로 볼 시간 중 남은 초
        SnowRegistry.registerPlaceholder(plugin, "fighting", (sender, args) -> {
            if (!(sender instanceof Player p)) return "";
            long left = (args.isEmpty() ? 10 : Long.parseLong(args.getFirst())) * 1000 - Snow.get().combat().sinceFight(p).toMillis();
            return String.valueOf(Math.max(0, (left + 999) / 1000));
        });
        SnowRegistry.registerPlaceholder(plugin, "food", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getFoodLevel()) : "");
        SnowRegistry.registerPlaceholder(plugin, "armor", (sender, args) -> sender instanceof Player p ? whole(attribute(p, "armor", 0)) : "");
        SnowRegistry.registerPlaceholder(plugin, "level", (sender, args) -> sender instanceof Player p ? String.valueOf(p.getLevel()) : "");
        SnowRegistry.registerPlaceholder(plugin, "exp", (sender, args) -> sender instanceof Player p ? String.valueOf((int) (p.getExp() * 100)) : "");
        SnowRegistry.registerPlaceholder(plugin, "absorption", (sender, args) -> sender instanceof Player p ? whole(p.getAbsorptionAmount()) : "");
        SnowRegistry.registerPlaceholder(plugin, "air", (sender, args) -> sender instanceof Player p ? String.valueOf(Math.clamp(p.getRemainingAir() * 100L / Math.max(1, p.getMaximumAir()), 0, 100)) : "");
        SnowRegistry.registerPlaceholder(plugin, "gamemode", (sender, args) -> sender instanceof Player p ? p.getGameMode().name().toLowerCase(Locale.ROOT) : "");
        // day 또는 night, 그리고 게임 안의 시각
        SnowRegistry.registerPlaceholder(plugin, "day_time", (sender, args) -> sender instanceof Player p ? p.getWorld().getTime() < 13000 ? "day" : "night" : "");
        SnowRegistry.registerPlaceholder(plugin, "clock", (sender, args) -> sender instanceof Player p ? clock(p.getWorld().getTime()) : "");
        // n, ne, e, se, s, sw, w, nw
        SnowRegistry.registerPlaceholder(plugin, "facing", (sender, args) -> sender instanceof Player p ? FACING.get(Math.floorMod(Math.round(p.getLocation().getYaw() / 45), 8)) : "");
        // <bar:health:10:■:□>: 값의 비율만큼 앞의 글자로 채움. 글자 대신 @이름을 적으면 글리프
        SnowRegistry.placeholders().registerRaw(plugin, "bar", (sender, args) -> sender instanceof Player p && args.size() == 4 ? bar(p, args) : "");
        // <var:이름>, <var:이름:기본값>: set과 add 액션으로 바꾼 값
        SnowRegistry.registerPlaceholder(plugin, "var", (sender, args) -> {
            String value = sender instanceof Player p && !args.isEmpty() ? Variables.get(p, args.getFirst()) : null;
            return value != null ? value : args.size() > 1 ? args.get(1) : "0";
        });
        // <random:1:10>: 실행할 때마다 다른 정수
        SnowRegistry.registerPlaceholder(plugin, "random", (sender, args) -> args.size() != 2 ? "" : String.valueOf(
                ThreadLocalRandom.current().nextInt(Integer.parseInt(args.get(0)), Integer.parseInt(args.get(1)) + 1)));
        SnowRegistry.registerPlaceholder(plugin, "region", (sender, args) -> sender instanceof Player p ? SnowImpl.get().content().regionName(p.getLocation()) : "");
        // <glyph:이름>, <glyph:플러그인:이름>: 리소스팩의 글자 이미지
        SnowRegistry.placeholders().registerRaw(plugin, "glyph", (sender, args) ->
                args.isEmpty() || bedrock(sender) ? "" : SnowImpl.get().pack().icon(FontTexture.fromId(String.join(":", args))));
        // <shift:-8>: 다음 글자를 옆으로 옮김
        SnowRegistry.placeholders().registerRaw(plugin, "shift", (sender, args) ->
                args.isEmpty() || bedrock(sender) ? "" : SnowImpl.get().pack().shift(Math.clamp(Integer.parseInt(args.getFirst()), -1024, 1024)));
    }

    /** 리소스팩의 글자가 네모로 보이는 플레이어 */
    private static boolean bedrock(org.bukkit.command.CommandSender sender) { return sender instanceof Player player && Bedrock.is(player); }

    private static final List<String> FACING = List.of("s", "sw", "w", "nw", "n", "ne", "e", "se");

    private static String clock(long time) {
        long minutes = (time + 6000) % 24000 * 60 / 1000;
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private static String bar(Player player, List<String> args) {
        double ratio = switch (args.getFirst()) {
            case "health" -> player.getHealth() / maxHealth(player);
            case "food" -> player.getFoodLevel() / 20.0;
            case "armor" -> attribute(player, "armor", 0) / 20;
            case "exp" -> player.getExp();
            case "air" -> (double) player.getRemainingAir() / player.getMaximumAir();
            default -> throw new IllegalArgumentException("bar에는 health, food, armor, exp, air만 쓸 수 있습니다: " + args.getFirst());
        };
        int size = Math.clamp(Integer.parseInt(args.get(1)), 1, 200);
        int filled = Math.clamp(Math.round(ratio * size), 0, size);
        return piece(args.get(2)).repeat(filled) + piece(args.get(3)).repeat(size - filled);
    }

    private static String piece(String text) {
        return text.startsWith("@") ? SnowImpl.get().pack().icon(FontTexture.fromId(text.substring(1))) : SnowText.escape(text);
    }

    private static double maxHealth(Player player) { return attribute(player, "max_health", 20); }

    private static double attribute(Player player, String name, double def) {
        AttributeInstance found = SnowImpl.get().lookup().attribute(name).map(player::getAttribute).orElse(null);
        return found == null ? def : found.getValue();
    }

    /** 반 칸만 남았을 때 0으로 보이지 않게 올림 */
    private static String whole(double value) { return String.valueOf((int) Math.ceil(value)); }
}
