package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ArmorTexture;
import io.github.lumpq.snowlib.pack.CustomBlock;
import io.github.lumpq.snowlib.pack.GuiTexture;
import io.github.lumpq.snowlib.pack.ItemTexture;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.pack.PackFont;
import io.github.lumpq.snowlib.pack.PackSound;
import io.github.lumpq.snowlib.text.SnowText;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.plugin.Plugin;

/** 예시 팩의 기능을 하나씩 눌러 보는 메뉴 */
@SuppressWarnings("SameParameterValue")
final class ExampleDemo {
    private static final String TAG = "snowlib_demo";
    private static final double RANGE = 48;

    private ExampleDemo() {}

    /** 예시 팩이 들어 있지 않으면 false */
    static boolean open(Plugin plugin, Player player) {
        CustomBlock ore = CustomBlock.fromId("example/ruby_ore");
        if (!Snow.get().pack().customBlocks().contains(ore)) return false;
        SnowGui.of(plugin, "<gold>리소스팩 데모").rows(6).texture(GuiTexture.fromId("example/menu"))
                .set(SnowGui.slot(2, 2), button("example/ruby", "아이템", "PNG, 3D JSON, bbmodel, 움직이는 텍스처"), ExampleDemo::items)
                .set(SnowGui.slot(2, 4), SnowItem.of(Material.DIAMOND_CHESTPLATE).name("<red>갑옷")
                        .lore("<gray>1.21.3 이상에서 입은 모습이 바뀝니다").armor(ArmorTexture.fromId("example/ruby")).hideAll(), ExampleDemo::armor)
                .set(SnowGui.slot(2, 6), SnowItem.of(ore.item(1)).name("<red>새 블록").lore("<gray>노트블록으로 만든 블록 3종"), ExampleDemo::blocks)
                .set(SnowGui.slot(2, 8), icon(Material.SPONGE, "모양이 바뀐 바닐라 블록", "스펀지, 젖은 스펀지, 베틀, 그림"), ExampleDemo::vanilla)
                .set(SnowGui.slot(4, 2), icon(Material.IRON_INGOT, "골렘 소환", "idle과 walk는 자동으로 재생됩니다", "몬스터를 때리면 attack"), ExampleDemo::golem)
                .set(SnowGui.slot(4, 3), icon(Material.GOAT_HORN, "골렘 포효", "roar 애니메이션과 소리"), ExampleDemo::roar)
                .set(SnowGui.slot(4, 4), icon(Material.SLIME_BALL, "슬라임 소환", "교체한 몹 텍스처와 뛰는 소리"), ExampleDemo::slime)
                .set(SnowGui.slot(4, 6), icon(Material.PAPER, "텍스트", "글리프, 간격, 글꼴, 언어 파일"), ExampleDemo::text)
                .set(SnowGui.slot(4, 7), icon(Material.JUKEBOX, "소리", "왼쪽: 종소리", "오른쪽: 음악 재생, Shift: 음악 정지"), ExampleDemo::sound)
                .set(SnowGui.slot(4, 8), icon(Material.BLAZE_POWDER, "파티클", "하트(4프레임)와 음표"), ExampleDemo::particles)
                .set(SnowGui.slot(6, 2), icon(Material.CREEPER_HEAD, "셰이더 (26.3 전용)", "/gamemode spectator 후 크리퍼를 클릭하면",
                        "화면이 붉은 색조로 바뀝니다"), null)
                .set(SnowGui.slot(6, 4), icon(Material.CLOCK, "하늘", "/time set noon 후 하늘의 해를 확인하세요"), null)
                .set(SnowGui.slot(6, 8), icon(Material.BARRIER, "소환한 몹 지우기", "주변 48블록"), ExampleDemo::clear)
                .open(player);
        return true;
    }

    // ---- 버튼 ----
    private static void items(GuiClick click) {
        Player player = click.player();
        for (String name : List.of("ruby", "ruby_hammer", "crystal_staff", "magic_orb")) {
            SnowItem.of(Material.PAPER).itemName(name).texture(ItemTexture.fromId("example/" + name)).giveOrDrop(player);
        }
        SnowItem.of(Material.DIAMOND_SWORD).name("<red>루비 검").texture(ItemTexture.fromId("example/ruby_sword")).giveOrDrop(player);
    }

    private static void armor(GuiClick click) {
        ArmorTexture ruby = ArmorTexture.fromId("example/ruby");
        for (Material material : List.of(Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.DIAMOND_LEGGINGS,
                Material.DIAMOND_BOOTS, Material.ELYTRA)) {
            SnowItem.of(material).armor(ruby).giveOrDrop(click.player());
        }
    }

    private static void blocks(GuiClick click) {
        for (String name : List.of("ruby_ore", "ruby_block", "lantern")) {
            SnowItem.of(CustomBlock.fromId("example/" + name).item(16)).giveOrDrop(click.player());
        }
    }

    private static void vanilla(GuiClick click) {
        for (Material material : List.of(Material.SPONGE, Material.WET_SPONGE, Material.LOOM, Material.DEAD_TUBE_CORAL_BLOCK, Material.PAINTING)) {
            SnowItem.of(material).amount(material == Material.WET_SPONGE ? 32 : 4).giveOrDrop(click.player());
        }
    }

    private static void golem(GuiClick click) {
        IronGolem golem = click.player().getWorld().spawn(ahead(click.player()), IronGolem.class);
        golem.setPlayerCreated(true); // 플레이어를 공격하지 않음
        golem.addScoreboardTag(TAG);
        MobTexture.fromId("example/golem").apply(golem);
        click.close();
    }

    private static void roar(GuiClick click) {
        PackSound sound = PackSound.fromId("example/roar");
        nearby(click.player(), entity -> {
            if (MobTexture.play(entity, "roar")) sound.play(entity.getLocation(), 1f, 1f);
        });
        click.close();
    }

    private static void slime(GuiClick click) {
        Slime slime = click.player().getWorld().spawn(ahead(click.player()), Slime.class);
        slime.setSize(2);
        slime.addScoreboardTag(TAG);
        click.close();
    }

    private static void text(GuiClick click) {
        Player player = click.player();
        SnowText.of("<glyph:example/coin> <gold>100</gold><shift:12><glyph:example/heart> <red>20").send(player);
        SnowText.of("<aqua>" + PackFont.fromId("example/pixel").wrap("Snow Library 0123456789!")).send(player);
        SnowText.of("<green><lang:example.hello>").send(player);
        SnowText.of("<gray>raw: <lang:example.raw>").send(player);
        SnowText.of("<gray>merge: <lang:example.merge>").send(player);
        SnowText.of("<glyph:example/heart>").title(player, SnowText.of("<glyph:example/coin> <yellow>제목에도 넣을 수 있습니다"));
        click.close();
    }

    private static void sound(GuiClick click) {
        PackSound melody = PackSound.fromId("example/melody");
        if (click.isShift()) melody.stop(click.player());
        else if (click.isRight()) melody.play(click.player(), 0.8f, 1f);
        else PackSound.fromId("example/chime").play(click.player(), 1f, 1f);
    }

    private static void particles(GuiClick click) {
        Location center = ahead(click.player()).add(0, 1.2, 0);
        click.player().spawnParticle(Particle.HEART, center, 12, 0.8, 0.6, 0.8);
        click.player().spawnParticle(Particle.NOTE, center, 12, 0.8, 0.6, 0.8);
        click.close();
    }

    private static void clear(GuiClick click) {
        nearby(click.player(), entity -> {
            MobTexture.clear(entity);
            entity.remove();
        });
    }

    // ---- 도우미 ----
    private static void nearby(Player player, Consumer<Entity> action) {
        for (Entity entity : player.getNearbyEntities(RANGE, RANGE, RANGE)) {
            if (entity.getScoreboardTags().contains(TAG)) action.accept(entity);
        }
    }

    private static Location ahead(Player player) {
        Location location = player.getLocation();
        location.setPitch(0);
        location.add(location.getDirection().multiply(3));
        location.setYaw(location.getYaw() + 180); // 플레이어를 바라보게 함
        return location;
    }

    private static SnowItem button(String texture, String name, String lore) {
        return SnowItem.of(Material.PAPER).name("<red>" + name).lore("<gray>" + lore).texture(ItemTexture.fromId(texture));
    }

    private static SnowItem icon(Material material, String name, String... lore) {
        SnowItem item = SnowItem.of(material).name("<yellow>" + name).hideAll();
        for (String line : lore) item.addLore("<gray>" + line);
        return item;
    }
}
