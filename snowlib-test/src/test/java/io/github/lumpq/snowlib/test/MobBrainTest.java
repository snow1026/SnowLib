package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.ai.Behavior;
import io.github.lumpq.snowlib.ai.Mind;
import io.github.lumpq.snowlib.ai.MobBrain;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.content.CustomMob;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MobBrainTest {
    private static final Duration SECOND = Duration.ofSeconds(1);
    private SnowTest test;
    private Plugin plugin;

    @BeforeEach
    void start() {
        test = SnowTest.start();
        plugin = MockBukkit.createMockPlugin("Mine");
    }

    @AfterEach
    void stop() {
        try {
            test.assertNoWarnings();
        } finally {
            test.close();
        }
    }

    @Test
    void chasesAndAttacks() {
        PlayerMock player = test.player("Kim");
        Zombie zombie = test.spawn(Zombie.class, 10, 0);
        List<String> states = new ArrayList<>();
        Mind mind = MobBrain.builder().patrol(3).detect(16).chase(1.2).attack(3, SECOND).onEnter("chase", each -> states.add(each.state())).apply(plugin, zombie);
        assertTrue(test.until(Duration.ofSeconds(15), () -> player.getHealth() < 20), mind.state() + " " + zombie.getLocation());
        assertEquals("chase", mind.state());
        assertEquals(List.of("chase"), states);
        assertEquals(17, player.getHealth(), 0.01);
        assertTrue(mind.distance(player) <= 0.8);
    }

    @Test
    void sightAngleAndSneak() {
        PlayerMock player = test.player("Kim"); // 몹의 앞은 남쪽
        Zombie zombie = test.spawn(Zombie.class, 0, 8);
        zombie.setRotation(0, 0); // 플레이어에게 등을 보임
        Mind mind = MobBrain.builder().detect(12).angle(120).chase(1).apply(plugin, zombie);
        test.pass(Duration.ofSeconds(2));
        assertEquals("idle", mind.state());
        zombie.setRotation(180, 0);
        player.setSneaking(true); // 12칸의 절반인 6칸까지만 보임
        test.pass(SECOND);
        assertEquals("idle", mind.state());
        player.setSneaking(false);
        for (int x = -4; x <= 4; x++) for (int y = 0; y < 4; y++) test.at(x, 4).add(0, 0, 0).getWorld().getBlockAt(x, (int) test.at(20, 20).getY() + y, 4).setType(Material.STONE);
        test.pass(SECOND);
        assertEquals("idle", mind.state()); // 벽
        for (int x = -4; x <= 4; x++) for (int y = 0; y < 4; y++) test.world().getBlockAt(x, (int) test.at(20, 20).getY() + y, 4).setType(Material.AIR);
        test.pass(SECOND);
        assertEquals("chase", mind.state());
    }

    @Test
    void searchesThenGoesHome() {
        PlayerMock player = test.player("Kim");
        Zombie zombie = test.spawn(Zombie.class, 6, 0);
        Mind mind = MobBrain.builder().detect(10).chase(1).attack(1, SECOND).remember(SECOND).apply(plugin, zombie);
        assertTrue(test.until(Duration.ofSeconds(3), () -> mind.state().equals("chase")));
        player.teleport(test.at(-60, -60));
        assertTrue(test.until(Duration.ofSeconds(4), () -> mind.state().equals("search")), mind.state());
        assertTrue(test.until(Duration.ofSeconds(30), () -> mind.state().equals("idle")), mind.state());
        assertTrue(zombie.getLocation().distance(mind.home()) <= 2.1);
    }

    @Test
    void leashAndHeal() {
        PlayerMock player = test.player("Kim");
        Zombie zombie = test.spawn(Zombie.class, 5, 0);
        Mind mind = MobBrain.builder().detect(20).chase(1.5).attack(0.5, SECOND).leash(8).healOnReturn().apply(plugin, zombie);
        zombie.setHealth(5);
        assertTrue(test.until(Duration.ofSeconds(3), () -> mind.state().equals("chase")));
        player.teleport(test.at(-12, 0));
        assertTrue(test.until(Duration.ofSeconds(20), () -> mind.state().equals("return")), mind.state());
        player.teleport(test.at(-60, 0));
        assertTrue(test.until(Duration.ofSeconds(20), () -> mind.state().equals("idle")), mind.state());
        assertEquals(20, zombie.getHealth(), 0.01);
    }

    @Test
    void fleesWhenWeak() {
        PlayerMock player = test.player("Kim");
        Zombie zombie = test.spawn(Zombie.class, 3, 0);
        Mind mind = MobBrain.builder().detect(12).chase(1).attack(0.5, SECOND).flee(30, 1.5).apply(plugin, zombie);
        test.hit(player, zombie, 15);
        test.pass(Duration.ofMillis(500));
        assertEquals("flee", mind.state());
        test.pass(Duration.ofSeconds(4));
        assertTrue(zombie.getLocation().distance(player.getLocation()) > 6, String.valueOf(zombie.getLocation()));
    }

    @Test
    void helpAndRetaliate() {
        PlayerMock player = test.player("Kim");
        Zombie first = test.spawn(Zombie.class, 2, 0);
        Zombie second = test.spawn(Zombie.class, 7, 0);
        Cow cow = test.spawn(Cow.class, 4, 3);
        MobBrain brain = MobBrain.builder().chase(1).attack(1, SECOND).help(10).build(); // 스스로 찾지 않음
        Mind a = brain.apply(plugin, first);
        Mind b = brain.apply(plugin, second);
        Mind other = brain.apply(plugin, cow);
        test.pass(SECOND);
        assertEquals("idle", a.state());
        test.hit(player, first, 1);
        test.pass(Duration.ofMillis(500));
        assertEquals("chase", a.state());
        assertEquals("chase", b.state());
        assertEquals("idle", other.state()); // 다른 종류
        player.setGameMode(org.bukkit.GameMode.CREATIVE);
        test.pass(Duration.ofSeconds(1));
        assertNull(a.target());
    }

    @Test
    void stunCustomAndRemove() {
        PlayerMock player = test.player("Kim");
        Zombie zombie = test.spawn(Zombie.class, 8, 0);
        boolean[] night = {false};
        Mind mind = MobBrain.builder().detect(16).chase(1).attack(1, SECOND)
                .behavior(Behavior.of("sleep", 90, each -> night[0], Mind::stop)).apply(plugin, zombie);
        test.pass(SECOND);
        Combat.control(zombie, Control.STUN, Duration.ofSeconds(2), player);
        test.tick(5);
        double x = zombie.getLocation().getX();
        test.pass(SECOND);
        assertEquals(x, zombie.getLocation().getX(), 1e-6);
        night[0] = true;
        test.pass(Duration.ofSeconds(2));
        assertEquals("sleep", mind.state());
        assertSame(mind, Mind.of(zombie));
        mind.remove();
        assertNull(Mind.of(zombie));
        test.pass(SECOND);
    }

    @Test
    void companion() {
        PlayerMock player = test.player("Kim");
        Zombie enemy = test.spawn(Zombie.class, 6, 6);
        Mob wolf = test.spawn(org.bukkit.entity.Wolf.class, 1, 1);
        Mind mind = MobBrain.companion(player).attack(4, SECOND).apply(plugin, wolf);
        player.teleport(test.at(10, 0));
        assertTrue(test.until(Duration.ofSeconds(8), () -> wolf.getLocation().distance(player.getLocation()) <= 4), mind.state());
        player.teleport(test.at(50, 0));
        test.pass(SECOND);
        assertTrue(wolf.getLocation().distance(player.getLocation()) < 5);
        enemy.teleport(test.at(54, 0));
        test.hit(player, enemy, 1);
        assertTrue(test.until(Duration.ofSeconds(8), () -> enemy.getHealth() < 19), mind.state());
    }

    @Test
    void yaml() {
        PlayerMock player = test.player("Kim");
        Snow.get().content().define(plugin, "mobs", "guard", Map.of("type", "zombie", "brain",
                Map.of("preset", "guard 6", "attack", Map.of("damage", 4, "every", "1s"), "states", Map.of("chase", List.of("message 발견")))));
        Mob mob = (Mob) CustomMob.fromId("mine:guard").spawn(test.at(6, 0));
        assertNotNull(Mind.of(mob));
        assertEquals(18, Mind.of(mob).brain().leash());
        assertTrue(test.until(Duration.ofSeconds(10), () -> player.getHealth() < 20));
        test.assertMessage(player, "발견");
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Snow.get().content().define(plugin, "mobs", "bad", Map.of("type", "zombie", "brain", Map.of("detct", 5))));
        assertTrue(wrong.getMessage().contains("'detect'"), wrong.getMessage());
        assertThrows(IllegalArgumentException.class, () -> MobBrain.builder().attack(2, SECOND, null).keepDistance(5).build());
        assertTrue(Bukkit.getOnlinePlayers().contains(player));
    }
}
