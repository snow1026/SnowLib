package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.combat.Modifier;
import io.github.lumpq.snowlib.command.GameArguments;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.content.Dialogue;
import io.github.lumpq.snowlib.content.LootTable;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.action.Variables;
import io.github.lumpq.snowlib.cutscene.Cutscene;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.fx.Screen;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.pack.PackSound;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.time.Duration;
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
        // language en_us  또는  language auto(클라이언트 설정)
        actions.register(plugin, "language", (ctx, args) -> {
            String locale = args.trim();
            if (!locale.equals("auto") && !locale.matches("[a-zA-Z]{2,3}([_-][a-zA-Z0-9]{2,4})?")) throw new IllegalArgumentException("ko_kr 같은 언어나 auto를 적으세요: " + locale);
            SnowLang.locale(ctx.player(), locale.equals("auto") ? null : locale);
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
        // broadcast 글: 접속한 모두에게. schedules처럼 플레이어가 없는 곳에서도 쓸 수 있음
        actions.register(plugin, "broadcast", (ctx, args) -> {
            String text = SnowImpl.get().placeholders().resolve(args, ctx.player());
            for (Player online : Bukkit.getOnlinePlayers()) SnowText.of(text).send(online);
        });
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
        // damage 피해, ignite 초
        actions.register(plugin, "damage", (ctx, args) -> {
            Snow.get().combat().strike(ctx.player(), Double.parseDouble(args), ctx.self() instanceof LivingEntity source ? source : null);
        });
        actions.register(plugin, "ignite", (ctx, args) -> ctx.player().setFireTicks((int) (Double.parseDouble(args) * 20)));
        // set 이름 값, add 이름 숫자, unset 이름: <var:이름>으로 읽음
        actions.register(plugin, "set", (ctx, args) -> {
            String[] parts = args.split("\\s+", 2);
            Variables.set(ctx.player(), parts[0], parts.length > 1 ? SnowImpl.get().placeholders().resolvePlain(parts[1], ctx.player()) : "");
        });
        actions.register(plugin, "add", (ctx, args) -> {
            String[] parts = args.split("\\s+", 2);
            double amount = Double.parseDouble(parts.length > 1 ? SnowImpl.get().placeholders().resolvePlain(parts[1], ctx.player()) : "1");
            Variables.set(ctx.player(), parts[0], Variables.format(Variables.number(ctx.player(), parts[0]) + amount));
        });
        actions.register(plugin, "unset", (ctx, args) -> Variables.set(ctx.player(), args.trim(), null));
        // loot 이름: 드롭 테이블에서 뽑아 줌
        actions.register(plugin, "loot", (ctx, args) -> {
            LootTable table = LootTable.fromId(args.trim());
            if (!LootTable.all().contains(table)) ctx.owner().getLogger().warning("없는 드롭 테이블: " + args);
            table.roll(ctx.player(), ctx.player().getInventory().getItemInMainHand()).forEach(item -> AdminCommand.give(ctx.player(), item));
        });
        actions.register(plugin, "dialogue", (ctx, args) -> {
            if (!Snow.get().content().startDialogue(Dialogue.fromId(args.trim()), ctx.player(), ctx.self())) ctx.owner().getLogger().warning("없는 대화: " + args);
        });
        // spawn-mob 이름: 플레이어 앞에 소환
        actions.register(plugin, "spawn-mob", (ctx, args) -> {
            Location at = ctx.player().getLocation();
            at.setPitch(0);
            CustomMob.fromId(args.trim()).spawn(at.add(at.getDirection().multiply(3)));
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
        // heal 체력. 음수면 줄임
        actions.register(plugin, "heal", (ctx, args) -> {
            double amount = Double.parseDouble(args);
            if (amount >= 0) Combat.heal(ctx.player(), amount);
            else if (!ctx.player().isDead()) ctx.player().setHealth(Math.max(0, ctx.player().getHealth() + amount));
        });
        // control 효과 초, cleanse
        actions.register(plugin, "control", (ctx, args) -> {
            String[] parts = args.split("\\s+");
            Combat.control(ctx.player(), Control.valueOf(parts[0].toUpperCase(Locale.ROOT)), seconds(parts, 1, 1), null);
        });
        actions.register(plugin, "cleanse", (ctx, args) -> Combat.cleanse(ctx.player()));
        // shield 양 초, modify 수치 퍼센트 초, protect 초
        actions.register(plugin, "shield", (ctx, args) -> {
            String[] parts = args.split("\\s+");
            Combat.shield(ctx.player(), "action", Double.parseDouble(parts[0]), seconds(parts, 1, 10));
        });
        actions.register(plugin, "modify", (ctx, args) -> {
            String[] parts = args.split("\\s+");
            Combat.modify(ctx.player(), Modifier.valueOf(parts[0].toUpperCase(Locale.ROOT)), "action", Double.parseDouble(parts[1]), seconds(parts, 2, 10));
        });
        actions.register(plugin, "protect", (ctx, args) -> Combat.protect(ctx.player(), seconds(args.split("\\s+"), 0, 1)));
        // shake 초, vignette 진하기 초
        actions.register(plugin, "shake", (ctx, args) -> Screen.shake(plugin, ctx.player(), seconds(args.split("\\s+"), 0, 0.4)));
        actions.register(plugin, "vignette", (ctx, args) -> {
            String[] parts = args.split("\\s+");
            Screen.vignette(plugin, ctx.player(), Double.parseDouble(parts[0]), seconds(parts, 1, 1));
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

    private static Duration seconds(String[] parts, int index, double def) {
        return Duration.ofMillis((long) ((parts.length > index && !parts[index].isEmpty() ? Double.parseDouble(parts[index]) : def) * 1000));
    }

    private static String resolve(String args, Player player) {
        String text = SnowImpl.get().placeholders().resolvePlain(args, player);
        return text.startsWith("/") ? text.substring(1) : text;
    }
}
