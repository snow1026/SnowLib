package io.github.lumpq.snowexample;

import io.github.lumpq.snowlib.SnowKit;
import io.github.lumpq.snowlib.ai.Behavior;
import io.github.lumpq.snowlib.ai.Mind;
import io.github.lumpq.snowlib.ai.MobBrain;
import io.github.lumpq.snowlib.ai.MobStateEvent;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** 몹의 행동, 번역, 자동 리로드의 예. 메뉴의 '몹 행동과 언어'에서 눌러 볼 수 있음 */
final class ExampleSmart {
    private record Tool(Material icon, String name, String hint, BiConsumer<Player, Boolean> run) {}

    private static final Map<String, String> STATES = Map.of("idle", "쉬는 중", "patrol", "순찰", "chase", "추격", "search", "수색", "flee", "도망", "return", "돌아가는 중", "follow", "따라가는 중", "sleep", "자는 중");
    private static final String TAG = "snowexample_smart";

    private final SnowKit kit;
    private final SnowLang lang;
    private boolean showStates;
    private final List<Tool> tools = List.of(
            new Tool(Material.IRON_SWORD, "순찰병 2명", "yml: 순찰, 추격, 수색, 돌아가기. 뒤로 다가가 보세요", (player, right) -> {
                yml(player, "soldier", 12);
                yml(player, "soldier", 16);
            }),
            new Tool(Material.BOW, "궁수", "yml: 거리를 두고 쏘고 체력이 적으면 도망", (player, right) -> yml(player, "archer", 14)),
            new Tool(Material.WHEAT, "겁 많은 사슴", "yml: 8칸 안으로 다가가면 도망", (player, right) -> yml(player, "deer", 12)),
            new Tool(Material.BONE, "동료 늑대", "코드: 따라다니며 내가 때린 적과 싸움", (player, right) -> companion(player)),
            new Tool(Material.IRON_BLOCK, "길을 도는 골렘", "코드: 네 모서리를 돌고, 밤에는 멈춰서 잠", (player, right) -> golem(player)),
            new Tool(Material.NAME_TAG, "행동 이름 보기", "켜면 몹의 이름이 지금 하는 행동으로 바뀜", (player, right) -> {
                showStates = !showStates;
                SnowText.of(showStates ? "<green>이제 행동이 바뀔 때 이름에 표시합니다" : "<gray>더는 표시하지 않습니다").send(player);
            }),
            new Tool(Material.BARRIER, "모두 치우기", "이 메뉴로 소환한 몹 지우기", (player, right) -> clear(player)),
            new Tool(Material.WRITABLE_BOOK, "언어 시험", "인사, 아이템, GUI가 언어에 따라 바뀜", (player, right) -> language(player)),
            new Tool(Material.REDSTONE_TORCH, "자동 리로드 시험하는 법", "yml을 저장하면 바로 적용", (player, right) -> reload(player)));

    ExampleSmart(SnowExample plugin) {
        kit = SnowKit.of(plugin);
        lang = kit.lang("ko_kr", "en_us");
        kit.on(MobStateEvent.class, event -> {
            if (!showStates || !(event.getEntity() instanceof Mob mob)) return;
            mob.setCustomName(STATES.getOrDefault(event.getTo(), event.getTo()));
            mob.setCustomNameVisible(true);
        });
    }

    SnowLang lang() { return lang; }

    void open(Player player) {
        SnowGui.list(kit.plugin(), "<dark_aqua>몹 행동과 언어", () -> tools, (viewer, tool) -> SnowItem.of(tool.icon()).name("<yellow>" + tool.name()).lore("<gray>" + tool.hint()).hideAll(), (click, tool) -> {
            click.close();
            kit.entity(click.player()).after(Duration.ofMillis(200), () -> tool.run().accept(click.player(), click.isRight()));
        }).open(player);
    }

    private void yml(Player player, String name, double distance) { CustomMob.fromId("snowexample:" + name).spawn(ExampleMenu.ahead(player, distance)).addScoreboardTag(TAG); }

    // ---- 코드로 만드는 행동 ----
    Mind companion(Player player) {
        Wolf wolf = player.getWorld().spawn(ExampleMenu.ahead(player, 2), Wolf.class);
        wolf.addScoreboardTag(TAG);
        lang.send(player, "dog");
        return MobBrain.companion(player).attack(4, Duration.ofSeconds(1)).apply(kit.plugin(), wolf);
    }

    Mind golem(Player player) {
        Location center = ExampleMenu.ahead(player, 10);
        IronGolem golem = player.getWorld().spawn(center, IronGolem.class);
        golem.addScoreboardTag(TAG);
        return MobBrain.builder()
                .route(center.clone().add(5, 0, 5), center.clone().add(-5, 0, 5), center.clone().add(-5, 0, -5), center.clone().add(5, 0, -5))
                .walk(0.7, Duration.ofSeconds(1))
                .behavior(Behavior.of("sleep", 50, mind -> mind.mob().getWorld().getTime() > 13000, Mind::stop)) // 직접 만든 행동
                .chase(1).attack(6, Duration.ofSeconds(2)) // 스스로 찾지는 않지만 맞으면 싸움
                .apply(kit.plugin(), golem);
    }

    private static void clear(Player player) {
        int count = 0;
        for (Entity entity : player.getNearbyEntities(96, 64, 96)) {
            if (!entity.getScoreboardTags().contains(TAG)) continue;
            entity.remove();
            count++;
        }
        SnowText.of("<gray>" + count + "마리를 지웠습니다").send(player);
    }

    // ---- 번역 ----
    /** 번역한 이름과 설명이 있는 아이템. 받는 사람의 언어로 만들어짐 */
    ItemStack sword(Player player) { return SnowItem.of(Material.IRON_SWORD).name("<t:snowexample:sword.name>").lore("<gray><t:snowexample:sword.lore>").build(player); }

    void language(Player player) {
        SnowGui.of(kit.plugin(), "<t:snowexample:menu.title>").rows(3)
                .border(SnowItem.of(Material.LIGHT_BLUE_STAINED_GLASS_PANE).name(" "))
                .set(11, SnowItem.of(Material.PAPER).name("<t:snowexample:menu.hello>"), click -> {
                    lang.send(click.player(), "hello", "name", click.player().getName());
                    int count = click.isShift() ? 1 : 3;
                    lang.send(click.player(), "apples", "count", count);
                })
                .set(13, SnowItem.of(Material.IRON_SWORD).name("<t:snowexample:menu.sword>").hideAll(), click -> SnowItem.of(sword(click.player())).giveOrDrop(click.player()))
                .set(15, SnowItem.of(Material.GLOBE_BANNER_PATTERN).name("<t:snowexample:menu.switch>").lore("<t:snowexample:menu.switch-lore>").hideAll(), click -> {
                    SnowLang.locale(click.player(), SnowLang.localeOf(click.player()).startsWith("ko") ? "en_us" : "ko_kr");
                    lang.send(click.player(), "switched");
                    kit.entity(click.player()).run(() -> language(click.player())); // 제목까지 새 언어로
                })
                .open(player);
    }

    // ---- 자동 리로드 ----
    private void reload(Player player) {
        for (String line : List.of("<yellow><bold>자동 리로드 시험",
                "<white>1. <gray>순찰병을 소환하세요.",
                "<white>2. <gray>메모장으로 <white>plugins/SnowExample/content/smart_mobs.yml</white>을 여세요.",
                "<white>3. <gray>soldier의 <white>chase: 1.2</white>를 <white>2.5</white>로 바꿔 저장하면 2초 안에 빨라집니다.",
                "<white>4. <gray><white>detect</white>를 <white>detct</white>로 바꿔 저장하면 몇 번째 줄이 틀렸는지 알려 줍니다. 그동안 몹은 이전 규칙으로 움직입니다.",
                "<white>5. <gray>lang/ko_kr.yml의 글도 저장하면 바로 바뀝니다.")) SnowText.of(line).send(player);
    }
}
