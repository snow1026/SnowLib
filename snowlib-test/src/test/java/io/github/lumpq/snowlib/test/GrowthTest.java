package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.SnowKit;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.content.CustomItem;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.content.Dialogue;
import io.github.lumpq.snowlib.content.LootTable;
import io.github.lumpq.snowlib.content.Region;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.math.Pity;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.trade.Price;
import io.github.lumpq.snowlib.trade.Shop;
import io.github.lumpq.snowlib.trade.ShopEvent;
import io.github.lumpq.snowlib.util.Cooldowns;
import io.github.lumpq.snowlib.world.Box;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Fox;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 인챈트, 강화, 펫과 보강한 기존 기능 */
class GrowthTest {
    private SnowTest test;
    private Plugin plugin;
    private SnowKit kit;
    private PlayerMock player;

    @BeforeEach
    void start() {
        test = SnowTest.start();
        plugin = MockBukkit.createMockPlugin("Mine");
        kit = SnowKit.of(plugin);
        player = test.player("Kim");
    }

    @AfterEach
    void stop() {
        try {
            test.assertNoWarnings();
        } finally {
            test.close();
        }
    }

    private static List<String> lore(ItemStack item) { return item.lore() == null ? List.of() : item.lore().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList(); }

    @Test
    void enchantOnVanillaItem() {
        CustomEnchant vampire = CustomEnchant.builder(plugin, "vampire").name("<red>흡혈").maxLevel(5).items("sword").conflicts("fire_aspect").onHit(Effects.of("heal", Map.of("amount", "level", "target", "self"))).cooldown(Duration.ofSeconds(2)).register();
        CustomEnchant other = CustomEnchant.builder(plugin, "holy").name("신성").conflicts("vampire").stat("nothing", 0).register();
        ItemStack sword = SnowItem.of(Material.IRON_SWORD).lore("원래 설명").build();
        ItemStack one = vampire.apply(sword, 3);
        assertEquals(List.of("흡혈 III", "원래 설명"), lore(one));
        assertEquals(3, vampire.level(one));
        ItemStack two = vampire.apply(one, 4);
        assertEquals(List.of("흡혈 IV", "원래 설명"), lore(two)); // 줄이 쌓이지 않음
        assertEquals(sword, vampire.apply(two, 0)); // 지우면 처음과 같아 겹쳐짐
        assertTrue(vampire.fits(sword));
        assertFalse(vampire.fits(new ItemStack(Material.BOW)));
        assertFalse(other.fits(one)); // 한쪽만 적어도 서로 충돌
        ItemStack burning = sword.clone();
        burning.addEnchantment(Enchantment.FIRE_ASPECT, 1);
        assertFalse(vampire.fits(burning));

        player.getInventory().setItemInMainHand(two);
        player.setHealth(10);
        Zombie zombie = test.spawn(Zombie.class, 0, 2);
        test.hit(player, zombie, 1);
        assertEquals(14, player.getHealth(), 0.01);
        test.hit(player, zombie, 1); // 대기시간
        assertEquals(14, player.getHealth(), 0.01);
        test.pass(Duration.ofSeconds(3));
        test.hit(player, zombie, 1);
        assertEquals(18, player.getHealth(), 0.01);
        assertEquals(Map.of(vampire, 2), CustomEnchant.of(vampire.book(2)));
    }

    @Test
    void upgradeRules() {
        Currency gold = Currency.builder(plugin, "gold").start(1000).register();
        CustomItem scroll = CustomItem.builder(plugin, "scroll").item(SnowItem.of(Material.PAPER)).build();
        CustomItem sword = CustomItem.builder(plugin, "blade").item(SnowItem.of(Material.IRON_SWORD).itemName("칼"))
                .set("upgrade.max", 12).set("upgrade.cost.gold", "10 * level").set("upgrade.items.iron_ingot", "level").set("upgrade.chance", 0).set("upgrade.bonus", 5).set("upgrade.guaranteed", 4)
                .set("upgrade.fail", Map.of("2", "down", "5", "destroy")).set("upgrade.protect", "mine:scroll").build();
        player.getInventory().setItemInMainHand(sword.item(1));
        assertEquals(ItemData.UpgradeResult.COST, ItemData.upgrade(player)); // 재료가 없음
        assertEquals(1000, gold.balance(player));
        Items.give(player, new ItemStack(Material.IRON_INGOT, 64), scroll.item(3));
        for (int i = 0; i < 3; i++) assertEquals(ItemData.UpgradeResult.FAILED, forced(0));
        ItemData.UpgradeInfo info = ItemData.upgradeInfo(player, hand());
        assertEquals(100, info.chance());
        assertEquals(3, info.fails());
        assertEquals(ItemData.UpgradeResult.SUCCESS, ItemData.upgrade(player)); // 네 번째는 확정
        assertEquals(1, ItemData.of(hand()).level());
        assertEquals(960, gold.balance(player));
        assertEquals(60, Items.count(player.getInventory(), Items.is("iron_ingot")));
        assertEquals(ItemData.UpgradeResult.PROTECTED, ItemData.upgrade(player, true));
        assertEquals(1, ItemData.of(hand()).level());
        assertEquals(2, Items.count(player.getInventory(), Items.is("mine:scroll")));
        assertEquals(ItemData.UpgradeResult.DOWNGRADED, forced(0));
        assertEquals(0, ItemData.of(hand()).level());
        player.getInventory().setItemInMainHand(ItemData.of(hand()).level(4).apply(hand()));
        assertEquals(ItemData.UpgradeResult.DESTROYED, forced(0));
        assertTrue(hand().getType().isAir());
    }

    private ItemStack hand() { return player.getInventory().getItemInMainHand(); }

    /** 확률을 이벤트로 바꿔 결과를 정함 */
    private ItemData.UpgradeResult forced(double chance) {
        var subscription = kit.on(ItemUpgradeEvent.class, event -> event.setChance(chance));
        try {
            return ItemData.upgrade(player);
        } finally {
            subscription.unsubscribe();
        }
    }

    @Test
    void pets() {
        Stat luck = Stat.builder(plugin, "luck").register();
        Pet fox = Pet.builder(plugin, "fox").name("여우").type("fox").stat("luck", "level * 2").levels(5, 10).xp("kill", 10).attack("2 + level", Duration.ofSeconds(1)).mortal(Duration.ofSeconds(10)).register();
        assertEquals(Pet.Result.NOT_OWNED, fox.summon(player));
        assertTrue(fox.give(player));
        assertEquals(Pet.Result.SUCCESS, fox.summon(player));
        Fox entity = assertInstanceOf(Fox.class, fox.entity(player));
        assertEquals(fox, Pet.of(entity));
        assertEquals(player, Pet.owner(entity));
        assertEquals(2, luck.value(player), 0.01);
        assertEquals(1, fox.addXp(player, 15));
        assertEquals(0.5, fox.progress(player), 0.01);
        assertEquals(4, luck.value(player), 0.01);
        assertEquals(0, test.hit(player, entity, 5)); // 주인은 때릴 수 없음
        Zombie enemy = test.spawn(Zombie.class, 0, 4);
        test.hit(player, enemy, 1);
        assertTrue(test.until(Duration.ofSeconds(6), () -> enemy.getHealth() <= 15), "함께 싸움 " + enemy.getHealth());
        enemy.remove();
        entity.setHealth(0);
        test.tick(1);
        assertEquals(Pet.Result.RESTING, fox.summon(player));
        assertEquals(0, luck.value(player), 0.01);
        test.pass(Duration.ofSeconds(14)); // 회복하면 저절로 돌아옴
        assertNotNull(fox.entity(player));
        fox.nickname(player, "<red>콩이");
        assertEquals("\\<red>콩이", fox.nickname(player));
        fox.dismiss(player);
        test.pass(Duration.ofSeconds(4));
        assertNull(fox.entity(player));
        fox.take(player);
        assertFalse(fox.has(player));
    }

    @Test
    void contentBuilders() {
        CustomMob mob = CustomMob.builder(plugin, "orc", "zombie").name("오크").attribute("max_health", 40).brain(io.github.lumpq.snowlib.ai.MobBrain.guard(5).build()).drops("diamond 2").register();
        assertTrue(mob.exists());
        assertEquals(mob, CustomMob.fromId("orc")); // 다른 플러그인의 것도 하나뿐이면 짧은 이름으로
        assertFalse(CustomMob.fromId("nobody").exists());
        assertNotNull(io.github.lumpq.snowlib.ai.Mind.of((Zombie) mob.spawn(test.at(5, 5))));
        LootTable loot = LootTable.builder(plugin, "box").rolls(1, 1).chance("diamond", 2, 2, 100).chance("dirt", 1, 1, 0).register();
        assertEquals(List.of(new ItemStack(Material.DIAMOND, 2)), loot.roll(player, null));
        Region region = Region.builder(plugin, "town", Box.around(test.at(0, 0), 5, 5)).flag("pvp", false).register();
        assertTrue(region.contains(player.getLocation()));
        assertEquals(List.of(player), region.players());
        Dialogue talk = Dialogue.builder(plugin, "talk").speaker("안내원").page("a", page -> page.text("안녕").choice("다음", "b").choice("끝", null)).page("b", page -> page.text("잘 가")).register();
        assertTrue(talk.start(player));
        test.tick(2);
        assertEquals("안내원", test.title(player));
    }

    @Test
    void shopLimitsAndSafety() {
        Currency gold = Currency.builder(plugin, "gold").start(100).register();
        Shop shop = Shop.of(plugin, "상점").buy("bread", 1, Price.currency("gold", 10)).limit("bread", 2, Duration.ofHours(1)).sell("diamond_sword", 1, Price.currency("gold", 5));
        shop.open(player);
        test.tick(2);
        for (int i = 0; i < 4; i++) {
            test.click(player, first());
            test.tick(4);
        }
        assertEquals(2, Items.count(player.getInventory(), Items.is("bread")));
        assertEquals(80, gold.balance(player));
        assertEquals(0, shop.left(player, "bread"));
        test.pass(Duration.ofMinutes(61));
        assertEquals(2, shop.left(player, "bread"));
        // 인챈트한 검은 팔리지 않음
        ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
        sword.addEnchantment(Enchantment.SHARPNESS, 1);
        assertFalse(Items.plain("diamond_sword").test(sword));
        assertTrue(Items.plain("diamond_sword").test(new ItemStack(Material.DIAMOND_SWORD)));
        kit.on(ShopEvent.class, event -> event.setCancelled(true));
        shop.open(player);
        test.tick(2);
        test.click(player, first());
        assertEquals(80, gold.balance(player));
        assertThrows(IllegalArgumentException.class, () -> gold.give(player, Double.NaN, "x"));
        assertEquals(80, gold.balance(player));
    }

    /** 물건이 놓인 첫 칸 */
    private int first() {
        for (int slot = 0; slot < 54; slot++) if (test.item(player, slot) != null && test.item(player, slot).getType() == Material.BREAD) return slot;
        return fail("상점에 빵이 없습니다");
    }

    enum Mode { EASY, HARD }

    record Reward(double gold, Material item) {}

    record Arena(int maxPlayers, Duration time, Mode mode, List<String> maps, Reward reward, Map<String, Integer> limits) {}

    @Test
    void recordsAndSaved() {
        SnowConfig config = SnowConfig.of(plugin, "arena.yml").load();
        Arena standard = new Arena(8, Duration.ofMinutes(5), Mode.HARD, List.of("desert"), new Reward(1.5, Material.DIAMOND), Map.of("a", 1));
        assertEquals(standard, config.record("arena", standard));
        assertEquals(8, config.getInt("arena.max-players", 0)); // 파일에도 적힘
        assertEquals("5m", config.getString("arena.time", ""));
        config.reload();
        assertEquals(standard, config.record("arena", standard));
        config.set("arena.max-players", 20);
        config.set("arena.reward.gold", "많이");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> config.record("arena", standard)).getMessage().contains("arena.reward.gold"));
        config.set("arena.reward.gold", 3);
        assertEquals(20, config.record("arena", standard).maxPlayers());

        Cooldowns daily = Cooldowns.saved(plugin, "daily");
        assertTrue(daily.tryUse(player.getUniqueId(), Duration.ofHours(24)));
        assertFalse(daily.isReady(player.getUniqueId()));
        test.pass(Duration.ofSeconds(1));
        assertEquals(86399, daily.remaining(player.getUniqueId()).toSeconds());
        Pity pity = Pity.of(0).guaranteed(3).saved(plugin, "box");
        assertFalse(pity.roll(player.getUniqueId()));
        assertFalse(pity.roll(player.getUniqueId()));
        assertTrue(pity.roll(player.getUniqueId()));
        assertEquals(0, pity.count(player.getUniqueId()));

        int done = kit.database("m.db").migrate("t", "CREATE TABLE a (id INT)", "ALTER TABLE a ADD COLUMN b INT").join();
        assertEquals(2, done);
        assertEquals(1, kit.database("m.db").migrate("t", "CREATE TABLE a (id INT)", "ALTER TABLE a ADD COLUMN b INT", "ALTER TABLE a ADD COLUMN c INT").join());
        assertEquals(3, kit.database("m.db").batch("INSERT INTO a (id, b) VALUES (?, ?)", List.of(new Object[] {1, 2}, new Object[] {3, 4}, new Object[] {5, 6})).join());
    }
}
