package io.github.lumpq.snowlib.core;

import io.github.lumpq.snowlib.combat.Telegraph;
import io.github.lumpq.snowlib.fx.Curve;
import io.github.lumpq.snowlib.fx.Easing;
import io.github.lumpq.snowlib.fx.Motion;
import io.github.lumpq.snowlib.fx.Shape;
import io.github.lumpq.snowlib.math.Chance;
import io.github.lumpq.snowlib.math.Growth;
import io.github.lumpq.snowlib.math.Maths;
import io.github.lumpq.snowlib.math.Pity;
import io.github.lumpq.snowlib.math.Rating;
import io.github.lumpq.snowlib.math.Weighted;
import io.github.lumpq.snowlib.text.Numbers;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** 서버 없이 확인할 수 있는 계산 */
class ToolkitTest {
    private static Location at(double x, double y, double z, float yaw, float pitch) { return new Location(null, x, y, z, yaw, pitch); }

    private static void near(double x, double y, double z, Location at) {
        assertEquals(x, at.getX(), 1e-6);
        assertEquals(y, at.getY(), 1e-6);
        assertEquals(z, at.getZ(), 1e-6);
    }

    @Test
    void chance() {
        for (int i = 0; i < 1000; i++) {
            assertFalse(Chance.percent(0));
            assertTrue(Chance.percent(100));
            int value = Chance.between(3, 1);
            assertTrue(value >= 1 && value <= 3);
            double around = Chance.around(20, 10);
            assertTrue(around >= 18 && around <= 22);
        }
        assertEquals(5, Chance.between(5.0, 5.0));
        assertEquals(3, new HashSet<>(Chance.pick(List.of(1, 2, 3, 4), 3)).size());
        assertEquals(2, Chance.pick(List.of(1, 2), 9).size());
        assertThrows(IllegalArgumentException.class, () -> Chance.pick(List.of()));
    }

    @Test
    void weighted() {
        Weighted<String> box = Weighted.<String>of().add("common", 90).add("rare", 10).add("never", 0);
        int rare = 0;
        for (int i = 0; i < 20_000; i++) {
            String value = box.pick();
            assertNotEquals("never", value);
            if (value.equals("rare")) rare++;
        }
        assertTrue(rare > 1700 && rare < 2300, "10%에 가까워야 함: " + rare);
        assertEquals(10, box.chance("rare"), 1e-9);
        assertEquals(50, box.boost(value -> value.equals("rare"), 9).chance("rare"), 1e-9);
        assertEquals(2, new HashSet<>(box.pick(5, true)).size());
        assertNull(Weighted.of().pick());
        assertNull(box.pick(value -> value.equals("never")));
        assertThrows(IllegalArgumentException.class, () -> box.add("bad", -1));
    }

    @Test
    void pity() {
        Pity pity = Pity.of(1).rising(5, 10).guaranteed(10);
        assertEquals(1, pity.chance(0));
        assertEquals(1, pity.chance(3)); // 네 번째
        assertEquals(11, pity.chance(4)); // 다섯 번째
        assertEquals(100, pity.chance(9)); // 열 번째
        UUID id = UUID.randomUUID();
        Pity never = Pity.of(0).guaranteed(4);
        for (int i = 0; i < 3; i++) assertFalse(never.roll(id));
        assertEquals(3, never.count(id));
        assertTrue(never.roll(id));
        assertEquals(0, never.count(id));
    }

    @Test
    void growth() {
        Growth xp = Growth.linear(100, 50); // 100, 150, 200
        assertEquals(200, xp.at(3));
        assertEquals(250, xp.total(3));
        assertEquals(1, xp.levelOf(99, 10));
        assertEquals(2, xp.levelOf(100, 10));
        assertEquals(3, xp.levelOf(250, 10));
        assertEquals(3, xp.levelOf(1e9, 3));
        assertEquals(0.5, xp.progress(175, 10), 1e-9);
        assertEquals(1, xp.progress(1e9, 3));
        assertEquals(121, Growth.compound(100, 10).at(3), 1e-9);
        assertEquals(50, Growth.saturating(100, 20).at(20), 1e-9);
        assertEquals(3, Growth.table(1, 2, 3).at(99));
    }

    @Test
    void maths() {
        assertEquals(25, Maths.reduce(50, 100, 100));
        assertEquals(75, Maths.reduce(50, -100, 100));
        assertEquals(51, Maths.stack(30, 30), 1e-9);
        assertEquals(50, Maths.softCap(60, 40, 0.5));
        assertEquals(30, Maths.penetrate(100, 50, 20));
        assertEquals(0, Maths.falloff(6, 5, 0.5));
        assertEquals(0.75, Maths.falloff(2.5, 5, 0.5));
        assertEquals(50, Maths.remap(5, 0, 10, 0, 100));
        assertEquals(1.24, Maths.round(1.236, 2));
        assertEquals(0.5, Rating.expected(1000, 1000));
        assertEquals(16, Rating.change(1000, 1000, 1, 32));
        assertTrue(Rating.change(1400, 1000, 1, 32) < 4);
    }

    @Test
    void numbers() {
        assertEquals("1,234,567", Numbers.commas(1234567));
        assertEquals("1.5", Numbers.commas(1.5));
        assertEquals("100", Numbers.commas(100));
        assertEquals("1,234.5만", Numbers.korean(12_345_678));
        assertEquals("9,999.9만", Numbers.korean(99_999_999));
        assertEquals("1억", Numbers.korean(100_000_000));
        assertEquals("10", Numbers.korean(10));
        assertEquals("1.2K", Numbers.compact(1234));
        assertEquals("-1.2K", Numbers.compact(-1234));
        assertEquals("XIV", Numbers.roman(14));
        assertEquals("1시간 2분 5초", Numbers.time(Duration.ofSeconds(3725)));
        assertEquals("0초", Numbers.time(Duration.ZERO));
        assertEquals("02:05", Numbers.clock(Duration.ofSeconds(125)));
        assertEquals("검을", Numbers.josa("검", "을/를"));
        assertEquals("사과를", Numbers.josa("사과", "을/를"));
        assertEquals("서울로", Numbers.josa("서울", "으로/로"));
        assertEquals("집으로", Numbers.josa("집", "으로/로"));
        assertEquals("레벨 3이", Numbers.josa("레벨 3", "이/가"));
    }

    @Test
    void easing() {
        for (Easing easing : Easing.values()) {
            assertEquals(0, easing.at(0), 1e-6, easing.name());
            assertEquals(1, easing.at(1), 1e-6, easing.name());
        }
        assertTrue(Easing.IN.at(0.5) < 0.5 && Easing.OUT.at(0.5) > 0.5);
    }

    /** 마인크래프트의 yaw 0은 +Z, 90은 -X, pitch 90은 아래 */
    @Test
    void shapeFacesLocation() {
        Shape front = Shape.points(List.of(new Vector(0, 0, 2)));
        near(0, 0, 2, front.at(at(0, 0, 0, 0, 0)).getFirst());
        near(-2, 0, 0, front.at(at(0, 0, 0, 90, 0)).getFirst());
        near(0, -2, 0, front.at(at(0, 0, 0, 0, 90)).getFirst());
        near(0, 0, 2, front.flat(at(0, 0, 0, 0, 90)).getFirst());
        Location diagonal = at(1, 2, 3, 37, -21);
        near(1 + diagonal.getDirection().getX() * 2, 2 + diagonal.getDirection().getY() * 2, 3 + diagonal.getDirection().getZ() * 2, front.at(diagonal).getFirst());
    }

    @Test
    void shapes() {
        for (Vector point : Shape.circle(3, 20).points()) assertEquals(3, point.length(), 1e-9);
        for (Vector point : Shape.sphere(2, 50).points()) assertEquals(2, point.length(), 1e-9);
        for (Vector point : Shape.disc(2, 50).points()) assertTrue(point.length() <= 2);
        assertEquals(30, Shape.star(5, 3, 1, 3).size());
        List<Vector> arc = Shape.arc(2, 90, 3).points();
        assertTrue(arc.getFirst().getX() > 0 && arc.getLast().getX() < 0); // 왼쪽(+X)에서 오른쪽
        assertEquals(2, arc.get(1).getZ(), 1e-9);
        for (Vector point : Shape.circle(1, 8).rotateX(90).points()) assertEquals(0, point.getZ(), 1e-9); // 선 원
        assertEquals(10, Shape.circle(1, 20).part(0.25, 0.75).size());
        assertEquals(24, Shape.line(1, 8).repeat(3).size());
        for (Vector point : Shape.wings(1.5, 30).points()) assertTrue(point.getZ() < 0 && Double.isFinite(point.getY()));
        Shape original = Shape.circle(1, 4);
        original.scale(5);
        assertEquals(1, original.points().getFirst().length(), 1e-9); // 바뀌지 않음
    }

    @Test
    void curves() {
        Location a = at(0, 0, 0, 0, 0);
        Location b = at(10, 0, 0, 0, 0);
        near(5, 4, 0, Curve.arc(a, b, 4).at(0.5));
        near(10, 0, 0, Curve.arc(a, b, 4).at(1));
        near(5, 5, 0, Curve.bezier(a, at(5, 10, 0, 0, 0), b).at(0.5));
        near(5, 3, 2, Curve.through(a, at(5, 3, 2, 0, 0), b).at(0.5));
        assertEquals(10, Curve.line(a, b).length(), 1e-6);
        assertEquals(1, Curve.line(a, b).at(0.5).getDirection().getX(), 1e-6);
        assertEquals(5, Curve.line(a, b).points(5).size());
    }

    /** 바닐라의 이동 방식으로 날려 보고 실제로 목표에 떨어지는지 확인함 */
    @Test
    void leapLandsOnTarget() {
        for (double[] target : new double[][] {{8, 0, 0}, {-5, 4, 6}, {3, -6, -9}, {0, 0, 0}}) {
            Location from = at(0, 0, 0, 0, 0);
            Location to = at(target[0], target[1], target[2], 0, 0);
            Vector speed = Motion.leapVelocity(from, to, 2);
            Vector position = new Vector();
            double top = 0;
            for (int tick = 0; tick < 400; tick++) {
                position.add(speed);
                speed.setX(speed.getX() * 0.91).setZ(speed.getZ() * 0.91).setY((speed.getY() - 0.08) * 0.98);
                top = Math.max(top, position.getY());
                if (speed.getY() < 0 && position.getY() <= target[1]) break;
            }
            assertEquals(target[0], position.getX(), 0.05);
            assertEquals(target[2], position.getZ(), 0.05);
            assertEquals(Math.max(0, target[1]) + 2, top, 0.1);
        }
    }

    @Test
    void telegraphArea() {
        Telegraph circle = Telegraph.circle(at(0, 64, 0, 0, 0), 4);
        assertTrue(circle.contains(at(3, 64, 2, 0, 0)));
        assertFalse(circle.contains(at(3, 64, 3, 0, 0)));
        assertFalse(circle.contains(at(0, 70, 0, 0, 0)));
        Telegraph ring = Telegraph.ring(at(0, 64, 0, 0, 0), 2, 4);
        assertFalse(ring.contains(at(1, 64, 0, 0, 0)));
        assertTrue(ring.contains(at(3, 64, 0, 0, 0)));
        Telegraph west = Telegraph.cone(at(0, 64, 0, 90, 0), 5, 90); // -X를 봄
        assertTrue(west.contains(at(-4, 64, 1, 0, 0)));
        assertFalse(west.contains(at(4, 64, 0, 0, 0)));
        assertFalse(west.contains(at(-1, 64, 4, 0, 0)));
        Telegraph lane = Telegraph.line(at(0, 64, 0, 180, 0), 10, 2); // -Z를 봄
        assertTrue(lane.contains(at(0.9, 64, -9, 0, 0)));
        assertFalse(lane.contains(at(1.2, 64, -5, 0, 0)));
        assertFalse(lane.contains(at(0, 64, 1, 0, 0)));
    }
}
