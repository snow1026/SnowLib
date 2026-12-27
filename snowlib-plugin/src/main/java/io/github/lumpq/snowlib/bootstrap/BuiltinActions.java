package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.command.GameArguments;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.cutscene.Cutscene;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.pack.PackSound;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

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
        // give 아이템 [개수]
        actions.register(plugin, "give", (ctx, args) -> {
            String[] parts = args.split("\\s+");
            int amount = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;
            Snow.get().content().item(parts[0], amount, ctx.player()).ifPresentOrElse(item -> AdminCommand.give(ctx.player(), item),
                    () -> ctx.owner().getLogger().warning("알 수 없는 아이템: " + parts[0]));
        });
        // hud show 이름, hud hide 이름
        actions.register(plugin, "hud", (ctx, args) -> {
            String[] parts = args.split("\\s+");
            if (parts.length != 2 || !Hud.all().contains(Hud.fromId(parts[1]))) {
                ctx.owner().getLogger().warning("hud 액션은 'hud show 이름' 또는 'hud hide 이름' 형식입니다: " + args);
                return;
            }
            Snow.get().content().showHud(Hud.fromId(parts[1]), ctx.player(), !parts[0].equalsIgnoreCase("hide"));
        });
        actions.register(plugin, "cutscene", (ctx, args) -> Cutscene.fromId(args).play(ctx.player()).exceptionally(error -> {
            ctx.owner().getLogger().warning("장면을 재생할 수 없습니다: " + error.getMessage());
            return false;
        }));
        // mob-animation 태그 이름: 근처(64블록)에서 스코어보드 태그가 있는 몹 모델의 움직임을 재생
        actions.register(plugin, "mob-animation", (ctx, args) -> {
            String[] parts = args.split("\\s+");
            if (parts.length != 2) {
                ctx.owner().getLogger().warning("mob-animation 액션은 'mob-animation 태그 움직임' 형식입니다: " + args);
                return;
            }
            for (Entity entity : ctx.player().getNearbyEntities(64, 64, 64)) {
                if (entity.getScoreboardTags().contains(parts[0])) SnowScheduler.of(plugin).runOwned(entity, () -> MobTexture.play(entity, parts[1]));
            }
        });
        // heal 체력
        actions.register(plugin, "heal", (ctx, args) -> {
            Player player = ctx.player();
            double max = SnowImpl.get().lookup().attribute("max_health").map(player::getAttribute).map(AttributeInstance::getValue).orElse(20.0);
            if (!player.isDead()) player.setHealth(Math.clamp(player.getHealth() + Double.parseDouble(args), 0, max));
        });
        // effect 이름 초 [단계]
        actions.register(plugin, "effect", (ctx, args) -> {
            String[] parts = args.split("\\s+");
            NamespacedKey key = NamespacedKey.fromString(parts[0].toLowerCase(Locale.ROOT));
            PotionEffectType type = key == null ? null : PotionEffectType.getByKey(key);
            if (type == null || parts.length < 2) {
                ctx.owner().getLogger().warning("effect 액션은 'effect speed 10 2' 형식입니다: " + args);
                return;
            }
            int level = parts.length > 2 ? Integer.parseInt(parts[2]) : 1;
            ctx.player().addPotionEffect(new PotionEffect(type, (int) (Double.parseDouble(parts[1]) * 20), level - 1));
        });
        // launch 세기 (바라보는 방향으로 날아감)
        actions.register(plugin, "launch", (ctx, args) ->
                ctx.player().setVelocity(ctx.player().getLocation().getDirection().multiply(Double.parseDouble(args))));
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
