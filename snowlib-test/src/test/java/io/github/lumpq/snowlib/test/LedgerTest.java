package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.SnowKit;
import io.github.lumpq.snowlib.ledger.*;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.trade.Price;
import io.github.lumpq.snowlib.trade.Shop;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(20)
class LedgerTest {
    private SnowTest test;
    private Plugin plugin;
    private Currency gold;
    private PlayerMock kim;
    private PlayerMock lee;

    @BeforeEach
    void start() {
        test = SnowTest.start();
        plugin = MockBukkit.createMockPlugin("Mine");
        gold = SnowKit.of(plugin).currency("gold").register();
        kim = test.player("Kim");
        lee = test.player("Lee");
    }

    @AfterEach
    void stop() {
        try {
            test.assertNoWarnings();
        } finally {
            test.close();
        }
    }

    private <T> T wait(CompletableFuture<T> future) {
        assertTrue(test.until(Duration.ofMinutes(8), future::isDone));
        return future.join();
    }

    private int diamonds(PlayerMock player) { return Items.count(player.getInventory(), Items.is("diamond")); }

    @Test
    void records() {
        for (int i = 0; i < 5; i++) gold.give(kim, 10, "mob"); // 이어진 같은 기록은 합침
        gold.take(kim, 20, "door");
        gold.transfer(kim, lee, 10);
        Ledger.write(lee, "point", "vote", 3, "투표");
        List<LedgerEntry> all = wait(Ledger.find().player(kim.getUniqueId()).list());
        assertEquals(List.of("transfer", "door", "mob"), all.stream().map(LedgerEntry::reason).toList());
        assertEquals(50, all.getLast().amount());
        assertEquals(50, all.getLast().balance());
        assertEquals(lee.getUniqueId(), all.getFirst().other());
        assertEquals("Kim", all.getFirst().name());
        assertEquals(2, wait(Ledger.find().group(all.getFirst().group()).list()).size());
        assertEquals(1, wait(Ledger.find().player(kim.getUniqueId()).gains().list()).size());
        assertEquals(1, wait(Ledger.find().player(kim.getUniqueId()).key("gold").reason("oo").list()).size());
        assertEquals(0, wait(Ledger.find().reason("%").list()).size(), "찾는 글의 %는 글자 그대로");
        assertEquals(20, wait(Ledger.find().player(kim.getUniqueId()).kind("currency").total()).amount());
        List<LedgerTotal> top = wait(Ledger.find().key("gold").gains().top(5));
        assertEquals(List.of("Kim", "Lee"), top.stream().map(LedgerTotal::name).toList());
        assertEquals(1, wait(Ledger.find().kind("point").list()).size());
    }

    @Test
    void undoShop() {
        gold.set(kim, 100, "start");
        Shop shop = Shop.of(plugin, "<gold>가게").buy("diamond", 2, Price.currency("mine:gold", 30));
        shop.open(kim);
        test.tick(5);
        test.click(kim, 0);
        test.tick(5);
        assertEquals(2, diamonds(kim));
        List<LedgerEntry> bought = wait(Ledger.find().player(kim.getUniqueId()).reason("shop 가게").list());
        assertEquals(2, bought.size());
        LedgerUndo undo = wait(Ledger.undoGroup(bought.getFirst().group()));
        assertEquals(2, undo.done().size(), String.valueOf(undo));
        assertEquals(0, diamonds(kim));
        assertEquals(100, gold.balance(kim));
        assertEquals(0, wait(Ledger.undoGroup(bought.getFirst().group())).done().size(), "두 번 되돌리지 않음");
        assertEquals(0, wait(Ledger.find().player(kim.getUniqueId()).reason("undo #").undo()).done().size(), "되돌린 기록은 되돌리지 않음");
    }

    @Test
    void undoWhatIsGone() {
        Ledger.item(kim, new ItemStack(Material.DIAMOND), 5, "gift"); // 받았지만 이미 없음
        gold.give(kim, 50, "gift");
        gold.take(kim, 40, "spent");
        LedgerUndo undo = wait(Ledger.find().player(kim.getUniqueId()).reason("gift").undo());
        assertEquals(2, undo.failed().size());
        assertTrue(undo.failed().values().containsAll(List.of("아이템이 인벤토리에 없음", "잔액이 부족함")), String.valueOf(undo.failed()));
        kim.getInventory().addItem(new ItemStack(Material.DIAMOND, 5));
        gold.give(kim, 40, "back");
        assertEquals(2, wait(Ledger.find().player(kim.getUniqueId()).reason("gift").undo()).done().size(), "나중에 다시 할 수 있음");
        assertEquals(0, gold.balance(kim));
    }

    /** 나간 사람의 아이템은 다음에 접속할 때 */
    @Test
    void undoOffline() {
        lee.getInventory().addItem(new ItemStack(Material.DIAMOND, 3));
        Ledger.group("trade", kim, lee, () -> {
            Ledger.item(kim, new ItemStack(Material.DIAMOND), -3, "trade");
            Ledger.item(lee, new ItemStack(Material.DIAMOND), 3, "trade");
        });
        String group = wait(Ledger.find().player(kim.getUniqueId()).list()).getFirst().group();
        lee.disconnect();
        test.tick(3);
        LedgerUndo undo = wait(Ledger.undoGroup(group));
        assertEquals(1, undo.done().size());
        assertEquals(1, undo.waiting().size());
        assertEquals(3, diamonds(kim));
        lee.reconnect();
        assertTrue(test.until(Duration.ofMinutes(5), () -> diamonds(lee) == 0));
    }

    /** 명령어를 치고 답이 올 때까지 기다림 */
    private void says(String command, String... parts) {
        test.messages(kim);
        StringBuilder all = new StringBuilder();
        assertTrue(test.command(kim, command));
        assertTrue(test.until(Duration.ofMinutes(2), () -> {
            test.messages(kim).forEach(line -> all.append(line).append('\n'));
            return List.of(parts).stream().allMatch(part -> all.indexOf(part) >= 0);
        }), () -> "받은 글: " + all);
    }

    @Test
    void commands() {
        kim.setOp(true);
        gold.give(kim, 70, "quest");
        says("snowlib ledger log Kim 1h", "기록 1개", "+70", "quest");
        says("snowlib ledger rollback Kim 1h quest", "기록 1개를 되돌립니다");
        assertEquals(70, gold.balance(kim), "한 번으로는 되돌리지 않음");
        says("snowlib ledger rollback Kim 1h quest", "되돌림 1");
        assertEquals(0, gold.balance(kim));
        says("snowlib ledger log Kim 1h quest", "되돌림");
        says("snowlib ledger top gold", "얻은 순서");
        says("snowlib ledger log Nobody", "기록에 없는 플레이어");
        says("snowlib network", "꺼져 있습니다");
    }
}
