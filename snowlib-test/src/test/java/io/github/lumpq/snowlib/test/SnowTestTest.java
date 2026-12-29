package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.text.SnowText;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SnowTestTest {
    @Test
    void combat() {
        try (SnowTest test = SnowTest.start()) {
            PlayerMock player = test.player("Kim");
            Zombie zombie = test.spawn(Zombie.class, 0, 3);
            assertEquals(5, test.hit(player, zombie, 5), 0.01);
            Combat.control(zombie, Control.STUN, Duration.ofSeconds(2), player);
            assertTrue(Combat.controlled(zombie, Control.STUN));
            test.pass(Duration.ofSeconds(3));
            assertFalse(Combat.controlled(zombie, Control.STUN));
            test.assertNoWarnings();
        }
    }

    @Test
    void addLoreKeepsTheLoreOfAnExistingItem() {
        try (SnowTest test = SnowTest.start()) {
            ItemStack item = SnowItem.of(Material.STICK).lore("하나").addLore("둘").build();
            SnowItem more = SnowItem.of(item).addLore("셋");
            assertEquals(List.of("하나", "둘", "셋"), lore(more.build()));
            assertEquals(List.of("하나", "둘", "셋"), lore(more.build())); // 다시 만들어도 쌓이지 않음
            assertEquals(List.of("하나", "둘", "셋"), lore(more.copy().build()));
            assertEquals(List.of("하나", "둘"), lore(item));
            assertEquals(List.of("새것", "더함"), lore(SnowItem.of(item).lore("새것").addLore("더함").build()));
            assertEquals(List.of("더함"), lore(SnowItem.of(item).clearLore().addLore("더함").build()));
            assertEquals(List.of("하나", "둘"), lore(SnowItem.of(item).name("이름").build()));
            test.assertNoWarnings();
        }
    }

    private static List<String> lore(ItemStack item) { return item.lore() == null ? List.of() : item.lore().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList(); }

    @Test
    void language() throws IOException {
        try (SnowTest test = SnowTest.start()) {
            Plugin plugin = MockBukkit.createMockPlugin("Mine");
            Path folder = Files.createDirectories(plugin.getDataFolder().toPath().resolve("lang"));
            Files.writeString(folder.resolve("ko_kr.yml"), """
                    hello: "<name>님 안녕하세요"
                    shop:
                      title: 상점
                      lore: [첫 줄, 둘째 줄]
                      bought: "<item> <count>개"
                    price: "<arg1>원"
                    only: 한국어만
                    outer: "[<t:shop.title>]"
                    loop: "<t:loop>"
                    """);
            Files.writeString(folder.resolve("en_us.yml"), """
                    hello: "Hello <name>"
                    shop:
                      title: Shop
                      lore: [Line one, Line two]
                      bought:
                        one: "one <item>"
                        other: "<count> <item>s"
                    price: "$<arg1>"
                    outer: "[<t:shop.title>]"
                    """);
            SnowLang lang = SnowLang.load(plugin, "ko_kr");
            assertEquals(Set.of("ko_kr", "en_us"), lang.locales());
            assertEquals(List.of("loop", "only"), lang.missing("en_us"));
            PlayerMock player = test.player("Kim");
            SnowLang.locale(player, "ko_kr");
            lang.send(player, "hello", "name", "<red>김");
            test.assertMessage(player, "<red>김님 안녕하세요"); // 값 안의 태그는 글로 취급
            SnowLang.locale(player, "en_GB"); // en_us로 대신함
            lang.send(player, "hello", "name", "Kim");
            test.assertMessage(player, "Hello Kim");
            lang.send(player, "shop.bought", "item", "apple", "count", 1);
            test.assertMessage(player, "one apple");
            lang.send(player, "shop.bought", "item", "apple", "count", 3);
            test.assertMessage(player, "3 apples");
            lang.send(player, "only");
            test.assertMessage(player, "한국어만");
            SnowText.of("<t:price:500> <t:outer> <t:mine:shop.title>").send(player);
            test.assertMessage(player, "$500 [Shop] Shop");
            SnowText.of("<t:loop>").send(player); // 자기를 부르는 번역에서 멈춤
            test.messages(player);
            SnowLang.locale(player, null);

            SnowGui gui = SnowGui.of(plugin, "<t:shop.title>").rows(1).set(0, SnowItem.of(Material.APPLE).name("<t:shop.title>").lore("<gray><t:shop.lore>"));
            SnowLang.locale(player, "en_us");
            gui.open(player);
            test.tick(2);
            assertEquals("Shop", test.title(player));
            assertEquals(List.of("Line one", "Line two"), test.item(player, 0).lore().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList());
            test.assertNoWarnings();
            SnowText.of("<t:none>").send(player);
            test.assertMessage(player, "none");
            assertEquals(1, test.warnings().size());
        }
    }

    @Test
    void guiAndCommand() {
        try (SnowTest test = SnowTest.start()) {
            Plugin plugin = MockBukkit.createMockPlugin("Mine");
            PlayerMock player = test.player("Kim");
            int[] clicks = {0};
            SnowGui.of(plugin, "메뉴").rows(3).set(13, SnowItem.of(Material.STONE), click -> {
                clicks[0]++;
                SnowText.of("눌렀습니다").send(click.player());
            }).open(player);
            test.tick(2);
            assertTrue(test.click(player, 13).isCancelled());
            assertEquals(1, clicks[0]);
            test.assertMessage(player, "눌렀습니다");
            player.setOp(true);
            assertTrue(test.command(player, "snowlib lang"));
            test.assertMessage(player, "내 언어");
            AssertionError error = assertThrows(AssertionError.class, () -> test.assertMessage(player, "없는 글"));
            assertTrue(error.getMessage().contains("없는 글"));
        }
    }

    /** 고치다 틀려도 이전 내용을 유지하고 줄 번호를 알림 */
    @Test
    void reloadKeepsLastGood() throws IOException {
        try (SnowTest test = SnowTest.start()) {
            Plugin plugin = MockBukkit.createMockPlugin("Mine");
            Path file = plugin.getDataFolder().toPath().resolve("mobs.yml");
            Files.createDirectories(file.getParent());
            Files.writeString(file, "a:\n  type: zombie\nb:\n  type: cow\n");
            SnowConfig config = SnowConfig.of(plugin, "mobs.yml").load();
            Snow.get().content().define(config, "mobs");
            assertEquals(2, CustomMob.all().size());
            Files.writeString(file, "a:\n  type: zombi\nb:\n  type: cow\n");
            config.reload();
            assertEquals(2, CustomMob.all().size());
            String warning = test.warnings().getLast();
            assertTrue(warning.contains("2번째 줄") && warning.contains("'zombie'") && warning.contains("이전 내용"), warning);
            Files.writeString(file, "a:\n  type: zombie\n\tname: x\n");
            config.reload();
            assertEquals(2, CustomMob.all().size());
            assertTrue(test.warnings().getLast().contains("3번째 줄"), test.warnings().getLast());
            Files.writeString(file, "a:\n  type: zombie\n");
            config.reload();
            assertEquals(1, CustomMob.all().size());
        }
    }
}
