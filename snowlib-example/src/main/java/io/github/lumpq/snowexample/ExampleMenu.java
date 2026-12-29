package io.github.lumpq.snowexample;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.content.Dialogue;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** 기능마다 버튼 하나씩 있는 시험 메뉴 */
final class ExampleMenu {
    private static final List<String> ITEMS = List.of("flame_sword", "warrior_axe", "storm_staff", "shock_hammer", "ruby_helmet", "ruby_chest", "ruby_ring", "guard_necklace", "red_gem", "blue_gem");

    private ExampleMenu() {}

    static void open(SnowExample plugin, Player player) {
        SnowGui.of(plugin, "<dark_aqua>SnowExample 시험 메뉴").rows(6)
                .border(SnowItem.of(Material.CYAN_STAINED_GLASS_PANE).name(" "))
                .set(SnowGui.slot(2, 2), icon(Material.CHEST, "아이템 받기", "무기, 갑옷, 장신구, 보석"), click -> items(plugin, click.player()))
                .set(SnowGui.slot(2, 3), icon(Material.PLAYER_HEAD, "직업", "왼쪽: 전사, 오른쪽: 마법사", "Shift: 해제"), ExampleMenu::job)
                .set(SnowGui.slot(2, 4), icon(Material.ENCHANTED_BOOK, "해금", "기술 점수로 기술을 배웁니다", "Shift: 모두 되돌리고 점수 돌려받기"), click -> {
                    UnlockTree tree = UnlockTree.fromId("combat_tree");
                    if (click.isShift()) tree.reset(click.player());
                    tree.open(click.player());
                })
                .set(SnowGui.slot(2, 5), icon(Material.BLAZE_POWDER, "모든 기술 배우기", "왼쪽: 배우고 기술 칸 1~9에 넣기", "오른쪽: 모두 잊기"), ExampleMenu::learn)
                .set(SnowGui.slot(2, 6), icon(Material.CLOCK, "마나와 대기시간 채우기"), click -> {
                    Gauge.all().forEach(gauge -> gauge.set(click.player(), gauge.max(click.player())));
                    Ability.all().forEach(ability -> ability.cooldown(click.player(), java.time.Duration.ZERO));
                })
                .set(SnowGui.slot(2, 7), icon(Material.EXPERIENCE_BOTTLE, "경험치", "왼쪽: 전투 +200, 오른쪽: 채광 +200"), click ->
                        Track.fromId(click.isLeft() ? "combat" : "mining").addXp(click.player(), 200))
                .set(SnowGui.slot(2, 8), icon(Material.GOLD_INGOT, "재화", "왼쪽: 골드 +500", "오른쪽: 기술 점수 +5"), click ->
                        Currency.fromId(click.isLeft() ? "gold" : "skill_point").give(click.player(), click.isLeft() ? 500 : 5, "menu"))
                .set(SnowGui.slot(3, 2), icon(Material.GOLD_NUGGET, "추가 장비 칸", "반지 2칸과 목걸이"), click -> Snow.get().systems().openEquipment(click.player()))
                .set(SnowGui.slot(3, 3), icon(Material.ANVIL, "강화", "불꽃 검이나 충격 망치를 들고 누르세요", "골드가 듭니다"), click -> {
                    ItemData.UpgradeResult result = ItemData.upgrade(click.player());
                    SnowText.of("<yellow>강화 결과: <white>" + result).send(click.player());
                })
                .set(SnowGui.slot(3, 4), icon(Material.GRINDSTONE, "옵션 다시 뽑기", "무작위 옵션이 있는 아이템을 들고 누르세요"), click -> action(plugin, click.player(), "item-reroll"))
                .set(SnowGui.slot(3, 5), icon(Material.REDSTONE, "보석 끼우기", "오른손에 불꽃 검, 왼손에 보석"), click -> action(plugin, click.player(), "item-socket"))
                .set(SnowGui.slot(3, 6), icon(Material.POTION, "상태 걸기", "왼쪽: 축복, 오른쪽: 연소", "Shift: 기절 2초"), click ->
                        Status.fromId(click.isShift() ? "stunned" : click.isLeft() ? "blessed" : "burning").apply(click.player(), null))
                .set(SnowGui.slot(3, 7), icon(Material.PAINTING, "상태창", "왼쪽: 켜기, 오른쪽: 끄기"), click -> {
                    if (click.isLeft()) Hud.fromId("snowexample:status").show(click.player());
                    else Hud.fromId("snowexample:status").hide(click.player());
                })
                .set(SnowGui.slot(3, 8), icon(Material.WRITABLE_BOOK, "목표 목록", "시작, 보상 받기, 포기"), click -> Snow.get().systems().openObjectives(click.player()))
                .set(SnowGui.slot(4, 2), icon(Material.ZOMBIE_HEAD, "훈련 상대 소환", "움직이지 않고 체력이 많음"), click -> spawn(click, "trainee"))
                .set(SnowGui.slot(4, 3), icon(Material.ROTTEN_FLESH, "좀비 3마리 소환", "첫 사냥 목표용"), click -> {
                    for (int i = 0; i < 3; i++) click.player().getWorld().spawn(ahead(click.player(), 5 + i), org.bukkit.entity.Zombie.class);
                    click.close();
                })
                .set(SnowGui.slot(4, 4), icon(Material.RAVAGER_SPAWN_EGG, "늑대왕 소환", "5레벨. 기술과 보스바"), click -> spawn(click, "wolf_king"))
                .set(SnowGui.slot(4, 5), icon(Material.VILLAGER_SPAWN_EGG, "촌장과 대화", "퀘스트 받기와 보상"), click -> {
                    click.close();
                    SnowScheduler.of(plugin).entity(click.player()).runLater(2, () -> Dialogue.fromId("snowexample:elder").start(click.player()));
                })
                .set(SnowGui.slot(4, 6), icon(Material.IRON_BARS, "투기장", "왼쪽: 혼자, 오른쪽: 파티와 함께"), click -> arena(click))
                .set(SnowGui.slot(4, 7), icon(Material.CAKE, "파티 만들기", "/party invite 이름"), click -> click.player().performCommand("party create"))
                .set(SnowGui.slot(4, 8), icon(Material.WHITE_BANNER, "길드 만들기", "/guild upgrade로 성장"), click -> click.player().performCommand("guild create"))
                .set(SnowGui.slot(5, 2), icon(Material.COMPARATOR, "자동 점검", "API를 하나씩 불러 결과를 채팅에 표시"), click -> {
                    click.close();
                    ExampleChecks.run(plugin, click.player());
                })
                .set(SnowGui.slot(5, 6), icon(Material.LAPIS_LAZULI, "마나와 분노 HUD", "왼쪽: 켜기, 오른쪽: 끄기", "핫바 왼쪽에 막대와 상태 아이콘이 보입니다"), click -> {
                    if (click.isLeft()) Hud.fromId("snowexample:energy").show(click.player());
                    else Hud.fromId("snowexample:energy").hide(click.player());
                    click.close();
                })
                .set(SnowGui.slot(5, 7), icon(Material.NETHER_STAR, "전투 도구", "투사체, 예고 공격, 보스전, 상점, 거래", "막대기를 들고 우-좌-우, 우-우-좌로도 쓸 수 있습니다"), click -> plugin.tools().open(click.player()))
                .set(SnowGui.slot(6, 4), icon(Material.AMETHYST_CLUSTER, "성장과 구조물", "인챈트, 강화 창, 펫, 탈것, 무작위 유적"), click -> plugin.growth().open(click.player()))
                .set(SnowGui.slot(6, 5), icon(Material.END_PORTAL_FRAME, "큰 서버", "여러 서버, 거래 기록과 되돌리기, 성능, 땅 보호"), click -> plugin.network().open(click.player()))
                .set(SnowGui.slot(6, 6), icon(Material.ORANGE_DYE, "Kotlin 예시", "/kotlin"), click -> plugin.kotlin().open(click.player()))
                .set(SnowGui.slot(5, 8), icon(Material.WOLF_SPAWN_EGG, "몹 행동과 언어", "순찰병, 궁수, 동료, 번역, 자동 리로드"), click -> plugin.smart().open(click.player()))
                .set(SnowGui.slot(5, 3), icon(Material.SPYGLASS, "내 정보", "/snowlib inspect"), click -> {
                    click.close();
                    click.player().performCommand("snowlib inspect");
                })
                .set(SnowGui.slot(5, 4), icon(Material.EMERALD, "순위표"), click -> {
                    click.close();
                    click.player().performCommand("example top");
                })
                .set(SnowGui.slot(5, 5), icon(Material.LEVER, "기술 칸 켜고 끄기", "켜면 숫자 키로 기술을 씁니다", "F키로도 켤 수 있습니다"), click -> {
                    click.close();
                    AbilityBar bar = Snow.get().systems().abilityBar();
                    bar.toggle(click.player(), !bar.active(click.player()));
                })
                .open(player);
    }

    private static void items(SnowExample plugin, Player player) {
        SnowGui.<String>list(plugin, "<dark_aqua>아이템", () -> ITEMS, (viewer, id) -> SnowItem.of(item(viewer, id)), (click, id) -> SnowItem.of(item(click.player(), id)).giveOrDrop(click.player())).open(player);
    }

    private static org.bukkit.inventory.ItemStack item(Player player, String id) { return Snow.get().content().item("snowexample:" + id, 1, player).orElseThrow(); }

    private static void job(GuiClick click) {
        Player player = click.player();
        if (click.isShift()) {
            Profile current = Profile.of(player, "class");
            if (current != null) current.deselect(player);
            return;
        }
        Profile.fromId(click.isLeft() ? "warrior" : "mage").select(player);
        click.close();
    }

    private static void learn(GuiClick click) {
        AbilityBar bar = Snow.get().systems().abilityBar();
        List<String> all = List.of("slash", "finisher", "fireball", "arrows", "meteor", "dash", "blink", "heal", "chain", "wolf", "shockwave");
        for (int i = 0; i < all.size(); i++) {
            Ability ability = Ability.fromId(all.get(i));
            ability.learn(click.player(), click.isLeft() ? 1 : 0);
            if (i < 9) bar.bind(click.player(), i + 1, click.isLeft() ? ability : null);
        }
        SnowText.of(click.isLeft() ? "<green>배웠습니다. F키로 기술 칸을 켜세요" : "<gray>잊었습니다").send(click.player());
    }

    private static void spawn(GuiClick click, String mob) {
        CustomMob.fromId("snowexample:" + mob).spawn(ahead(click.player(), 5));
        click.close();
    }

    private static void arena(GuiClick click) {
        Player player = click.player();
        Group party = GroupType.fromId("party").of(player);
        Collection<Player> members = click.isRight() && party != null ? party.online() : List.of(player);
        click.close();
        Consumer<Throwable> failed = error -> SnowText.of("<red>들어갈 수 없습니다: " + SnowText.escape(String.valueOf(error.getMessage()))).send(player);
        InstanceType.fromId("arena").open(members).whenComplete((instance, error) -> {
            if (error != null) failed.accept(error);
        });
    }

    private static void action(SnowExample plugin, Player player, String line) {
        io.github.lumpq.snowlib.registry.SnowRegistry.actions().run(line, new io.github.lumpq.snowlib.action.ActionContext(player, plugin, null));
    }

    static Location ahead(Player player, double distance) {
        Location at = player.getLocation();
        at.setPitch(0);
        at.add(at.getDirection().multiply(distance));
        at.setYaw(at.getYaw() + 180);
        return at;
    }

    private static SnowItem icon(Material material, String name, String... lore) {
        SnowItem item = SnowItem.of(material).name("<yellow>" + name).hideAll();
        for (String line : lore) item.addLore("<gray>" + line);
        return item;
    }
}
