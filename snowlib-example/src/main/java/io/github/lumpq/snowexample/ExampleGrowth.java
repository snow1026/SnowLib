package io.github.lumpq.snowexample;

import io.github.lumpq.snowlib.SnowKit;
import io.github.lumpq.snowlib.ai.Mount;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Find;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.system.CustomEnchant;
import io.github.lumpq.snowlib.system.InstanceType;
import io.github.lumpq.snowlib.system.ItemData;
import io.github.lumpq.snowlib.system.Pet;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.world.Blueprint;
import io.github.lumpq.snowlib.world.Box;
import io.github.lumpq.snowlib.world.RoomLayout;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 인챈트, 강화, 구조물, 펫, 탈것의 예. 메뉴의 '성장과 구조물'에서 눌러 볼 수 있음 */
final class ExampleGrowth {
    private record Tool(Material icon, String name, String hint, Consumer<Player> run) {}

    private static final String TAG = "snowexample_mount";

    private final SnowKit kit;
    private final List<Tool> tools = new ArrayList<>();
    private Supplier<CompletableFuture<Void>> undo;

    ExampleGrowth(SnowExample plugin) {
        kit = SnowKit.of(plugin);
        // 방 구조물은 JAR에 넣어 두고 처음 켤 때 꺼내 놓음
        for (String room : List.of("start", "hall", "corner", "treasure", "boss")) {
            try {
                if (!io.github.lumpq.snowlib.Snow.get().content().structureFile("ruins/" + room).exists()) Blueprint.resource(plugin, "structures/" + room + ".nbt").save("ruins/" + room);
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().warning("유적의 방을 준비하지 못했습니다: " + room + " (" + e.getMessage() + ")");
            }
        }
        items();
        structures();
        pets();
    }

    private void tool(Material icon, String name, String hint, Consumer<Player> run) { tools.add(new Tool(icon, name, hint, run)); }

    void open(Player player) {
        SnowGui.list(kit.plugin(), "<dark_aqua>성장과 구조물", () -> tools, (viewer, tool) -> SnowItem.of(tool.icon()).name("<yellow>" + tool.name()).lore("<gray>" + tool.hint()).hideAll(), (click, tool) -> {
            click.close();
            kit.entity(click.player()).after(Duration.ofMillis(200), () -> tool.run().accept(click.player()));
        }).open(player);
    }

    // ---- 인챈트와 강화 ----
    private void items() {
        tool(Material.ENCHANTED_BOOK, "인챈트 책 받기", "책을 들고 인벤토리의 아이템을 클릭하거나 모루에서 붙입니다", player -> {
            for (CustomEnchant enchant : CustomEnchant.all()) Items.give(player, enchant.book(Math.max(1, enchant.maxLevel() - 1)));
        });
        tool(Material.DIAMOND_SWORD, "흡혈 검 받기", "바닐라 검에 코드로 붙인 예", player ->
                Items.give(player, CustomEnchant.fromId("snowexample:vampire").apply(SnowItem.of(Material.DIAMOND_SWORD).build(player), 5)));
        tool(Material.AMETHYST_SHARD, "룬 검과 재료 받기", "강화할 검, 자수정 64개, 보호 두루마리 5개, 골드 5000", player -> {
            Items.give(player, "snowexample:rune_sword", 1);
            Items.give(player, "amethyst_shard", 64);
            Items.give(player, "snowexample:protect_scroll", 5);
            Currency.fromId("gold").give(player, 5000, "example");
        });
        tool(Material.ANVIL, "강화 창 열기", "룬 검을 손에 들고 누르세요. 확률과 비용이 보입니다", ItemData::openUpgrade);
        tool(Material.SHEARS, "보석 빼기", "손에 든 아이템의 첫 보석을 돌려받기", player ->
                SnowText.of(ItemData.unsocket(player, 0) ? "<aqua>보석을 뺐습니다" : "<red>끼운 보석이 없습니다").actionBar(player));
    }

    // ---- 구조물 ----
    private void structures() {
        tool(Material.BRICKS, "집 저장하고 돌려 붙이기", "앞에 작은 집을 짓고, 담아서 90도 돌린 것을 옆에 붙임", this::house);
        tool(Material.MOSSY_STONE_BRICKS, "유적 만들기", "방을 무작위로 이어 앞에 지음. 누를 때마다 모양이 다름", player -> {
            Location at = ExampleMenu.ahead(player, 12);
            RoomLayout.fromId("snowexample:ruins").perTick(800).build(at).whenComplete((layout, error) -> kit.entity(player).run(() -> {
                if (error != null) {
                    SnowText.of("<red>만들 수 없습니다: " + SnowText.escape(error.getMessage())).send(player);
                    return;
                }
                undo = layout::undo;
                SnowText.of("<green>방 " + layout.rooms().size() + "개를 이었습니다. 몹 자리 " + layout.markers("mob").size() + "곳").send(player);
            }));
        });
        tool(Material.BARRIER, "마지막 건물 되돌리기", "지은 것을 원래 지형으로", player -> {
            if (undo == null) SnowText.of("<gray>되돌릴 것이 없습니다").send(player);
            else undo.get().thenRun(() -> SnowText.of("<green>되돌렸습니다").send(player));
            undo = null;
        });
        tool(Material.IRON_DOOR, "유적 탐험", "매번 모양이 다른 유적에 들어가 늑대왕을 찾기", player -> InstanceType.fromId("snowexample:ruins").open(List.of(player)).exceptionally(error -> {
            SnowText.of("<red>들어갈 수 없습니다: " + SnowText.escape(String.valueOf(error.getMessage()))).send(player);
            return null;
        }));
    }

    private void house(Player player) {
        Location corner = ExampleMenu.ahead(player, 5).getBlock().getLocation();
        Box box = Box.of(corner, corner.clone().add(4, 3, 6));
        kit.edit().walls(box, Material.OAK_PLANKS, true).run().thenAccept(first -> {
            corner.clone().add(2, 1, 0).getBlock().setType(Material.AIR); // 문
            corner.clone().add(2, 2, 0).getBlock().setType(Material.AIR);
            Blueprint house = Blueprint.capture(box, false);
            house.paste(kit.plugin()).rotate(90).swap(Material.OAK_PLANKS, Material.SPRUCE_PLANKS).perTick(40).at(corner.clone().add(8, 0, 0)).thenAccept(placed ->
                    undo = () -> placed.undo().thenCompose(done -> first.run()).thenAccept(done -> {}));
        });
    }

    // ---- 펫과 탈것 ----
    private void pets() {
        tool(Material.BONE, "펫 받고 창 열기", "왼쪽: 부르기, 오른쪽: 타기. 펫을 우클릭해도 탑니다", player -> {
            Pet.all().forEach(pet -> pet.give(player));
            Pet.openMenu(player);
        });
        tool(Material.EXPERIENCE_BOTTLE, "펫 경험치 +100", "데리고 있는 펫이 자람", player -> {
            for (Pet pet : Pet.owned(player)) if (pet.entity(player) != null) pet.addXp(player, 100);
        });
        tool(Material.NAME_TAG, "펫 이름 짓기", "채팅이나 창에 입력", player -> Pet.owned(player).stream().filter(pet -> pet.entity(player) != null).findFirst().ifPresentOrElse(
                pet -> kit.ask(player, "펫의 새 이름을 입력하세요").thenAccept(name -> name.ifPresent(text -> pet.nickname(player, text))),
                () -> SnowText.of("<red>먼저 펫을 부르세요").send(player)));
        tool(Material.PHANTOM_MEMBRANE, "팬텀 타고 날기", "이동 키로 날고, 점프 키를 누르면 앞을 공격. 웅크리면 내림", player -> {
            Phantom phantom = player.getWorld().spawn(player.getLocation().add(0, 1, 0), Phantom.class);
            phantom.addScoreboardTag(TAG);
            phantom.setInvulnerable(true);
            Mount.of(kit.plugin(), phantom).speed(0.7).fly()
                    .onJump(rider -> Combat.beam(rider, 20, 1, io.github.lumpq.snowlib.fx.Brush.of(Particle.FLAME), enemy -> Combat.damage(rider, enemy, 5)))
                    .onEnd(rider -> phantom.remove())
                    .ride(player);
        });
        tool(Material.SADDLE, "바라보는 몹 타기", "10칸 안의 아무 몹이나 탈것으로", player -> {
            Entity target = Find.from(player).looking(10).mobs().first();
            if (!(target instanceof org.bukkit.entity.LivingEntity mob) || !Mount.of(kit.plugin(), mob).speed(0.35).jump(1.5).ride(player)) SnowText.of("<red>탈 수 있는 몹을 바라보세요").send(player);
        });
    }
}
