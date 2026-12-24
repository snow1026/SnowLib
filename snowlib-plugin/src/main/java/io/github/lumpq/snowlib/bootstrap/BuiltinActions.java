package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.command.GameArguments;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.pack.PackSound;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Locale;

/** yml의 actions에서 쓸 수 있는 기본 액션 */
@SuppressWarnings("unused")
final class BuiltinActions {
    private BuiltinActions() {}

    static void register(Plugin plugin) {
        var actions = SnowRegistry.actions();

        actions.register(plugin, "close", (ctx, args) -> {
            if (ctx.click() != null) ctx.click().close();
            else ctx.player().closeInventory();
        });
        actions.register(plugin, "back", (ctx, args) -> {
            if (ctx.click() != null) ctx.click().back();
        });
        actions.register(plugin, "refresh", (ctx, args) -> {
            if (ctx.click() != null) ctx.click().refresh();
        });
        actions.register(plugin, "next-page", (ctx, args) -> {
            if (ctx.click() != null) ctx.click().nextPage();
        });
        actions.register(plugin, "prev-page", (ctx, args) -> {
            if (ctx.click() != null) ctx.click().prevPage();
        });
        // open 이름  또는  open 플러그인:이름
        actions.register(plugin, "open", (ctx, args) -> {
            String name = args.trim().toLowerCase(Locale.ROOT);
            String key = name.contains(":") ? name : ctx.owner().getName().toLowerCase(Locale.ROOT) + ":" + name;
            SnowRegistry.guis().get(key).ifPresentOrElse(
                    gui -> {
                        if (ctx.click() != null) ctx.click().open(gui);
                        else gui.open(ctx.player());
                    },
                    () -> ctx.owner().getLogger().warning("GUI를 찾을 수 없음: " + key));
        });
        actions.register(plugin, "command", (ctx, args) ->
                ctx.player().performCommand(resolve(args, ctx.player())));
        actions.register(plugin, "console", (ctx, args) -> {
            String command = resolve(args, ctx.player());
            SnowScheduler.of(plugin).global().run(() ->
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command));
        });
        actions.register(plugin, "message", (ctx, args) -> SnowText.of(args).send(ctx.player()));
        actions.register(plugin, "actionbar", (ctx, args) -> SnowText.of(args).actionBar(ctx.player()));
        // title 제목|부제목
        actions.register(plugin, "title", (ctx, args) -> {
            String[] parts = args.split("\\|", 2);
            SnowText subtitle = parts.length > 1 ? SnowText.of(parts[1].trim()) : null;
            SnowText.of(parts[0].trim()).title(ctx.player(), subtitle);
        });
        // sound 이름 [볼륨] [피치]
        actions.register(plugin, "sound", (ctx, args) -> {
            String[] parts = args.split("\\s+");
            float volume = parts.length > 1 ? Float.parseFloat(parts[1]) : 1f;
            float pitch = parts.length > 2 ? Float.parseFloat(parts[2]) : 1f;
            Sound sound = GameArguments.findSound(parts[0]);
            if (sound == null && parts[0].contains(":") && !parts[0].startsWith("minecraft:")) {
                PackSound.fromId(parts[0]).play(ctx.player(), volume, pitch); // 리소스팩의 소리
                return;
            }
            if (sound == null) {
                ctx.owner().getLogger().warning("알 수 없는 소리: " + parts[0]);
                return;
            }
            ctx.player().playSound(ctx.player().getLocation(), sound, volume, pitch);
        });
    }

    private static String resolve(String args, Player player) {
        String text = SnowImpl.get().placeholders().resolvePlain(args, player);
        return text.startsWith("/") ? text.substring(1) : text;
    }
}
