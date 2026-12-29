package io.github.lumpq.snowexample;

import io.github.lumpq.snowlib.ai.Mind;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.system.Ability;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.system.Status;
import io.github.lumpq.snowlib.test.SnowTest;
import io.github.lumpq.snowlib.text.SnowLang;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** snowlib-test로 플러그인을 시험하는 예. 서버를 켜지 않고 몇 초 안에 끝남 */
class SnowExampleTest {
    private SnowTest test;
    private SnowExample plugin;
    private PlayerMock player;

    @BeforeEach
    void start() {
        test = SnowTest.start();
        plugin = test.load(SnowExample.class);
        player = test.player("Snow");
    }

    @AfterEach
    void stop() { test.close(); }

    /** 서버에서 /example check로 하는 점검도 그대로 돌아감 */
    @Test
    void sameChecksAsOnTheServer() {

        List<String> failed = new ArrayList<>(ExampleChecks.run(plugin, player));
        failed.removeIf(line -> line.startsWith("아이템 옵션과 저장")); // MockBukkit이 아이템을 글로 저장하지 못함
        assertEquals(List.of(), failed);
    }

    @Test
    void ymlHasNoMistakes() {
        assertEquals(List.of(), test.warnings().stream().filter(line -> !line.startsWith("유적의 방")).toList()); // MockBukkit은 구조물 파일을 읽지 못함
    }


    @Test
    void menuGivesGold() {
        assertTrue(test.command(player, "example"));
        assertEquals("SnowExample 시험 메뉴", test.title(player));
        double before = Currency.fromId("gold").balance(player);
        test.click(player, SnowGui.slot(2, 8));
        assertEquals(before + 500, Currency.fromId("gold").balance(player), 0.01);
    }

    @Test
    void shockwaveHitsAndCoolsDown() {
        Zombie zombie = test.spawn(Zombie.class, 0, 3);
        Ability wave = Ability.fromId("shockwave");
        wave.learn(player, 1);
        assertEquals(Ability.Result.SUCCESS, wave.cast(player));
        test.tick(2);
        assertTrue(zombie.getHealth() < 20);
        assertTrue(Status.fromId("stunned").stacks(zombie) > 0);
        assertNotEquals(Ability.Result.SUCCESS, wave.cast(player)); // 대기시간
        test.pass(Duration.ofSeconds(7)); // 실제로 기다리지 않음
        assertEquals(0, Status.fromId("stunned").stacks(zombie));
        assertEquals(Ability.Result.SUCCESS, wave.cast(player));
    }

    @Test
    void soldierFightsBack() {
        Mob soldier = (Mob) CustomMob.fromId("snowexample:soldier").spawn(test.at(0, 10));
        test.hit(player, soldier, 1); // 스스로 발견하는 때는 순찰하는 방향에 따라 다르므로 먼저 때림
        assertTrue(test.until(Duration.ofSeconds(1), () -> Mind.of(soldier).state().equals("chase")));
        assertTrue(test.until(Duration.ofSeconds(10), () -> player.getHealth() < 20));
        test.pass(Duration.ofSeconds(1));
        assertTrue(test.actionBars(player).contains("순찰병에게 들켰습니다!"));
    }

    @Test
    void textFollowsTheLanguage() {
        SnowLang.locale(player, "en_us");
        plugin.smart().lang().send(player, "apples", "count", 1);
        test.assertMessage(player, "You got one apple");
        SnowLang.locale(player, "ko_kr");
        plugin.smart().lang().send(player, "apples", "count", 1);
        test.assertMessage(player, "사과 1개");
        plugin.smart().language(player);
        test.tick(2);
        assertEquals("언어 시험", test.title(player));
        test.click(player, 15);
        test.tick(2);
        assertEquals("Language test", test.title(player));
        assertTrue(plugin.smart().lang().missing("en_us").isEmpty());
    }

    /** 큰 서버 메뉴: 사고, 기록을 보고, 눌러서 되돌림 */
    @Test
    void buyAndUndo() {
        Currency gold = Currency.fromId("snowexample:gold");
        gold.set(player, 500, "test");
        test.command(player, "example");
        test.click(player, SnowGui.slot(6, 5));
        test.tick(3);
        assertEquals("큰 서버", test.title(player));
        test.click(player, 7); // 골드 100으로 다이아 3개 사기
        test.tick(10);
        assertEquals(400, gold.balance(player));
        plugin.network().open(player);
        test.tick(3);
        test.click(player, 8); // 내 기록
        assertTrue(test.until(Duration.ofMinutes(2), () -> test.title(player).equals("내 기록")));
        test.click(player, 0);
        assertTrue(test.until(Duration.ofMinutes(2), () -> gold.balance(player) == 500));
        assertFalse(player.getInventory().contains(org.bukkit.Material.DIAMOND));
    }
}
