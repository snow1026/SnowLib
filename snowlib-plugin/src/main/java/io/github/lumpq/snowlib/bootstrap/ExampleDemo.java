package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.content.Dialogue;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.cutscene.Cutscene;
import io.github.lumpq.snowlib.display.Hologram;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.input.SnowForm;
import io.github.lumpq.snowlib.input.SnowInput;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ArmorTexture;
import io.github.lumpq.snowlib.pack.CustomBlock;
import io.github.lumpq.snowlib.pack.GuiTexture;
import io.github.lumpq.snowlib.pack.ItemTexture;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.pack.PackFont;
import io.github.lumpq.snowlib.pack.PackSound;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
                .set(SnowGui.slot(2, 6), SnowItem.of(ore.item(1)).name("<red>새 블록").lore("<gray>광석은 철 곡괭이 이상으로 캐고, 등불은 빛납니다"), ExampleDemo::blocks)
                .set(SnowGui.slot(2, 8), icon(Material.SPONGE, "모양이 바뀐 바닐라 블록", "스펀지, 젖은 스펀지, 베틀, 그림"), ExampleDemo::vanilla)
                .set(SnowGui.slot(3, 2), icon(Material.WITHER_SKELETON_SKULL, "보스 골렘 소환", "기술, 보스바, 드롭 테이블이 있는 커스텀 몹", "서바이벌에서 싸워 보세요"), ExampleDemo::boss)
                .set(SnowGui.slot(4, 2), icon(Material.IRON_INGOT, "골렘 소환", "idle과 walk는 자동으로 재생됩니다", "몬스터를 때리면 attack, 죽이면 death", "머리를 때리면 피해가 2배입니다"), ExampleDemo::golem)
                .set(SnowGui.slot(4, 3), icon(Material.GOAT_HORN, "골렘 포효", "roar 애니메이션과 소리"), ExampleDemo::roar)
                .set(SnowGui.slot(5, 7), icon(Material.EMERALD, "상점과 대화", "왼쪽: 조건과 대가가 있는 상점 창", "오른쪽: 루비 상인과 대화"), ExampleDemo::shop)
                .set(SnowGui.slot(4, 4), icon(Material.SLIME_BALL, "슬라임 소환", "교체한 몹 텍스처와 뛰는 소리"), ExampleDemo::slime)
                .set(SnowGui.slot(4, 6), icon(Material.PAPER, "텍스트", "글리프, 간격, 글꼴, 언어 파일"), ExampleDemo::text)
                .set(SnowGui.slot(4, 7), icon(Material.JUKEBOX, "소리", "왼쪽: 종소리", "오른쪽: 음악 재생, Shift: 음악 정지"), ExampleDemo::sound)
                .set(SnowGui.slot(4, 8), icon(Material.BLAZE_POWDER, "파티클", "하트(4프레임)와 음표"), ExampleDemo::particles)
                .set(SnowGui.slot(5, 2), icon(Material.NAME_TAG, "홀로그램", "앞에 플레이어마다 다른 글을 띄웁니다", "다시 누르면 사라집니다"), click -> hologram(plugin, click))
                .set(SnowGui.slot(5, 3), icon(Material.PAINTING, "HUD", "왼쪽: 사이드바, 보스바, 액션바 켜기", "오른쪽: 끄기"), ExampleDemo::hud)
                .set(SnowGui.slot(5, 4), icon(Material.APPLE, "이미지 HUD", "왼쪽: 체력 바, 배고픔, 갑옷, 효과 목록 켜기", "오른쪽: 끄기. 서바이벌에서 보입니다", "맞거나 물약을 마셔 보세요"), ExampleDemo::layout)
                .set(SnowGui.slot(5, 5), icon(Material.WRITABLE_BOOK, "입력 창", "왼쪽: 자동 선택, 오른쪽: 표지판", "Shift: 채팅"), click -> input(plugin, click))
                .set(SnowGui.slot(5, 6), icon(Material.KNOWLEDGE_BOOK, "폼", "1.21.7 이상은 한 화면, 그 외에는 채팅으로 묻습니다"), click -> form(plugin, click))
                .set(SnowGui.slot(5, 8), icon(Material.SPYGLASS, "컷신", "주변을 한 바퀴 도는 시점", "웅크리면 건너뜁니다"), click -> cutscene(plugin, click))
                .set(SnowGui.slot(6, 2), icon(Material.CREEPER_HEAD, "셰이더 (26.3 전용)", "/gamemode spectator 후 크리퍼를 클릭하면",
                        "화면이 붉은 색조로 바뀝니다"), null)
                .set(SnowGui.slot(6, 4), icon(Material.CLOCK, "하늘", "/time set noon 후 하늘의 해를 확인하세요"), null)
                .set(SnowGui.slot(6, 5), icon(Material.CRAFTING_TABLE, "커스텀 아이템과 제작법", "루비 검: 우클릭 돌진, 웅크리고 우클릭 회복", "마법 구슬: 우클릭하면 하나 소모",
                        "루비 2개와 막대기로 루비 검을 조합할 수 있습니다"), ExampleDemo::content)
                .set(SnowGui.slot(6, 6), button("example/ruby_chair", "가구", "의자: 바닥에 설치하고 우클릭하면 앉습니다. 램프: 천장에도 설치됩니다"), ExampleDemo::furniture)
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

    private static void content(GuiClick click) {
        for (String name : List.of("ruby_sword", "magic_orb", "ruby")) {
            Snow.get().content().item("snowlib:example/" + name, name.equals("ruby_sword") ? 1 : 16, click.player())
                    .ifPresent(item -> AdminCommand.give(click.player(), item));
        }
    }

    private static void hologram(Plugin plugin, GuiClick click) {
        if (Hologram.fromId("example/demo").remove()) return;
        Hologram.builder(plugin, "example/demo", ahead(click.player()).add(0, 1.6, 0))
                .lines("<glyph:example/heart> <gold><player><white>님, 안녕하세요", "<gray>체력 <red><bar:health:10:■:□>").perPlayer().refresh(Duration.ofMillis(500)).build();
        click.close();
    }

    private static void hud(GuiClick click) {
        for (String name : List.of("info", "health", "food")) {
            Hud hud = Hud.fromId("example/" + name);
            if (click.type().isRightClick()) hud.hide(click.player());
            else hud.show(click.player());
        }
        click.close();
    }

    private static void layout(GuiClick click) {
        for (String name : List.of("status", "top")) {
            Hud hud = Hud.fromId("example/" + name);
            if (click.type().isRightClick()) hud.hide(click.player());
            else hud.show(click.player());
        }
        click.close();
    }

    private static void input(Plugin plugin, GuiClick click) {
        Player player = click.player();
        SnowInput.of(plugin, "<yellow>아무 말이나 입력하세요")
                .type(click.type().isShiftClick() ? SnowInput.Type.CHAT : click.type().isRightClick() ? SnowInput.Type.SIGN : SnowInput.Type.AUTO)
                .validate(text -> text.isBlank() ? "<red>한 글자 이상 입력하세요" : null)
                .ask(player)
                .thenAccept(answer -> SnowText.of(answer.isPresent() ? "<green>입력한 글: <white><text>" : "<gray>취소했습니다").with("text", answer.orElse("")).send(player));
    }

    private static void form(Plugin plugin, GuiClick click) {
        Player player = click.player();
        Map<String, String> colors = new LinkedHashMap<>();
        colors.put("red", "<red>빨강");
        colors.put("blue", "<blue>파랑");
        SnowForm.of(plugin, "<gold>길드 만들기")
                .body("<gray>예시 폼입니다. 실제로 만들지는 않습니다.")
                .text("name", "이름", "", 16)
                .number("size", "최대 인원", 5, 50, 5, 20)
                .choice("color", "색", colors)
                .toggle("open", "누구나 가입", true)
                .validate(result -> result.text("name").isBlank() ? "<red>이름을 입력하세요" : null)
                .open(player)
                .thenAccept(result -> SnowText.of("<green>결과: <white><values>").with("values", result.map(values -> values.values().toString()).orElse("취소")).send(player));
    }

    private static void cutscene(Plugin plugin, GuiClick click) {
        Player player = click.player();
        Location center = player.getEyeLocation();
        Cutscene.Builder scene = Cutscene.builder(plugin, "example/demo");
        for (int i = 0; i <= 8; i++) {
            double angle = Math.toRadians(player.getLocation().getYaw() + 90 + i * 45);
            Location eye = center.clone().add(Math.cos(angle) * 6, 2, Math.sin(angle) * 6);
            eye.setDirection(center.toVector().subtract(eye.toVector()));
            scene.point(Duration.ofSeconds(i), eye);
        }
        scene.at(Duration.ofMillis(500), "title <gold>컷신 예시|<gray>웅크리면 건너뜁니다", "sound snowlib:example.chime")
                .at(Duration.ofSeconds(4), "sound snowlib:example.chime 1 1.4")
                .build().play(player)
                .thenAccept(finished -> SnowText.of(finished ? "<green>끝까지 봤습니다" : "<gray>건너뛰었습니다").send(player));
    }

    private static void furniture(GuiClick click) {
        for (String name : List.of("ruby_chair", "ruby_lamp")) {
            Snow.get().content().item("snowlib:example/" + name, 4, click.player()).ifPresent(item -> AdminCommand.give(click.player(), item));
        }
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

    private static void boss(GuiClick click) {
        CustomMob.fromId("example/ruby_golem").spawn(ahead(click.player())).addScoreboardTag(TAG);
        click.close();
    }

    private static void shop(GuiClick click) {
        if (click.type().isRightClick()) {
            click.close();
            SnowScheduler.of(SnowImpl.get().library()).entity(click.player()).runLater(2, () -> Dialogue.fromId("example/merchant").start(click.player()));
        } else {
            SnowRegistry.guis().get("snowlibrary:example/shop").ifPresent(click::open);
        }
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
