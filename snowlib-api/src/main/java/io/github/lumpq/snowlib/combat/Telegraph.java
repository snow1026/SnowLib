package io.github.lumpq.snowlib.combat;

import io.github.lumpq.snowlib.fx.Brush;
import io.github.lumpq.snowlib.fx.Shape;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Predicate;

/**
 * 바닥에 위험한 자리를 먼저 보여 주고, 시간이 지나면 그 안을 공격합니다. 피할 수 있는 보스 공격을 만들 때 씁니다.
 *
 * <pre>{@code
 * Telegraph.circle(target.getLocation(), 4).delay(Duration.ofMillis(1500))
 *         .onHit(player -> Combat.damage(boss, player, 20))
 *         .onEnd(at -> at.getWorld().createExplosion(at, 0))
 *         .start(plugin);
 *
 * Telegraph.line(boss.getLocation(), 14, 3)...;   // 돌진 경로
 * Telegraph.cone(boss.getLocation(), 8, 100)...;  // 휩쓸기
 * }</pre>
 *
 * <p>테두리는 처음부터 보이고, 안쪽은 시간이 지날수록 차오릅니다. 기본으로 플레이어만 맞습니다.
 */
public final class Telegraph {
    private final Location at;
    private final double reach;
    private final Shape edge;
    private final DoubleFunction<Shape> fill;
    private final Predicate<Vector> inside; // 앞이 +Z인 바닥 좌표
    private double height = 3;
    private Duration delay = Duration.ofMillis(1500);
    private Brush edgeBrush = Brush.dust("#ff3030", 1.1);
    private Brush fillBrush = Brush.dust("#ff9040", 0.9);
    private Predicate<LivingEntity> targets = entity -> entity instanceof org.bukkit.entity.Player;
    private Consumer<LivingEntity> hit = entity -> {};
    private Consumer<Location> end = location -> {};

    private Telegraph(Location at, double reach, Shape edge, DoubleFunction<Shape> fill, Predicate<Vector> inside) {
        this.at = at.clone();
        this.reach = reach;
        this.edge = edge;
        this.fill = fill;
        this.inside = inside;
    }

    private static int dots(double length) { return Math.clamp((int) (length * 2.5), 8, 400); }

    /**
     * 원 모양입니다.
     *
     * @param center 중심
     * @param radius 반지름
     * @return 새 예고
     */
    public static Telegraph circle(Location center, double radius) {
        return new Telegraph(center, radius, Shape.circle(radius, dots(radius * 6.3)), t -> Shape.circle(radius * t, dots(radius * t * 5)), point -> length(point) <= radius);
    }

    /**
     * 가운데가 안전한 고리 모양입니다.
     *
     * @param center 중심
     * @param inner 안전한 안쪽 반지름
     * @param outer 바깥 반지름
     * @return 새 예고
     */
    public static Telegraph ring(Location center, double inner, double outer) {
        return new Telegraph(center, outer, Shape.circle(outer, dots(outer * 6.3)).plus(Shape.circle(inner, dots(inner * 6.3))), t -> Shape.circle(inner + (outer - inner) * t, dots(outer * 5)),
                point -> length(point) <= outer && length(point) >= inner);
    }

    /**
     * 위치가 보는 방향의 부채꼴입니다.
     *
     * @param origin 꼭짓점과 방향
     * @param range 거리
     * @param degrees 전체 각도
     * @return 새 예고
     */
    public static Telegraph cone(Location origin, double range, double degrees) {
        Shape side = Shape.line(range, dots(range));
        Shape edge = Shape.arc(range, degrees, dots(range * Math.toRadians(degrees))).plus(side.rotateY(degrees / 2)).plus(side.rotateY(-degrees / 2));
        return new Telegraph(origin, range, edge, t -> Shape.arc(range * t, degrees, dots(range * t * Math.toRadians(degrees))),
                point -> length(point) <= range && (length(point) < 0.5 || Math.abs(Math.toDegrees(Math.atan2(point.getX(), point.getZ()))) <= degrees / 2));
    }

    /**
     * 위치가 보는 방향의 긴 네모입니다.
     *
     * @param origin 시작 위치와 방향
     * @param length 길이
     * @param width 너비
     * @return 새 예고
     */
    public static Telegraph line(Location origin, double length, double width) {
        double half = width / 2;
        Shape edge = Shape.path(0.4, new Vector(-half, 0, 0), new Vector(half, 0, 0), new Vector(half, 0, length), new Vector(-half, 0, length), new Vector(-half, 0, 0));
        return new Telegraph(origin, length + width, edge, t -> Shape.path(0.4, new Vector(-half, 0, length * t), new Vector(half, 0, length * t)),
                point -> Math.abs(point.getX()) <= half && point.getZ() >= 0 && point.getZ() <= length);
    }

    private static double length(Vector point) { return Math.sqrt(point.getX() * point.getX() + point.getZ() * point.getZ()); }

    /**
     * 공격까지의 시간을 정합니다. 기본값은 1.5초입니다.
     *
     * @param value 피할 시간
     * @return 이 예고
     */
    public Telegraph delay(Duration value) {
        delay = value;
        return this;
    }

    /**
     * 맞는 높이를 정합니다. 기본값은 3입니다.
     *
     * @param blocks 바닥에서의 높이. 아래로는 1블록까지 맞음
     * @return 이 예고
     */
    public Telegraph height(double blocks) {
        height = blocks;
        return this;
    }

    /**
     * 그리는 붓을 바꿉니다.
     *
     * @param edge 테두리; {@code null}이면 그리지 않음
     * @param fill 차오르는 안쪽; {@code null}이면 그리지 않음
     * @return 이 예고
     */
    public Telegraph brush(Brush edge, Brush fill) {
        edgeBrush = edge;
        fillBrush = fill;
        return this;
    }

    /**
     * 맞을 대상을 바꿉니다. 플레이어가 쓰는 기술이면 {@code entity -> Combat.enemies(player, entity)}를 넘기세요.
     *
     * @param filter 조건
     * @return 이 예고
     */
    public Telegraph targets(Predicate<LivingEntity> filter) {
        targets = filter;
        return this;
    }

    /**
     * 공격하는 순간 안에 있는 대상마다 실행합니다.
     *
     * @param action 할 일
     * @return 이 예고
     */
    public Telegraph onHit(Consumer<LivingEntity> action) {
        hit = action;
        return this;
    }

    /**
     * 공격하는 순간 한 번 실행합니다. 맞은 대상보다 먼저 실행합니다.
     *
     * @param action 기준 위치를 받을 작업
     * @return 이 예고
     */
    public Telegraph onEnd(Consumer<Location> action) {
        end = action;
        return this;
    }

    /**
     * 위치가 위험한 자리 안인지 확인합니다.
     *
     * @param location 확인할 위치
     * @return 안이면 {@code true}
     */
    public boolean contains(Location location) {
        if (!Objects.equals(location.getWorld(), at.getWorld()) || location.getY() < at.getY() - 1 || location.getY() > at.getY() + height) return false;
        return inside.test(location.toVector().subtract(at.toVector()).setY(0).rotateAroundY(Math.toRadians(at.getYaw())));
    }

    /**
     * 보여 주기 시작합니다.
     *
     * @param plugin 소유 플러그인
     * @return 도중에 취소할 수 있는 작업
     */
    public SnowTask start(Plugin plugin) {
        Location floor = at.clone().add(0, 0.12, 0);
        return SnowScheduler.of(plugin).region(at).during(delay, 3, progress -> {
            if (edgeBrush != null) edgeBrush.flat(edge, floor);
            if (fillBrush != null && progress < 1) fillBrush.flat(fill.apply(progress), floor);
        }, () -> {
            end.accept(at.clone());
            List<LivingEntity> found = Find.around(at.clone().add(0, height / 2, 0), reach + height).where(targets).where(entity -> contains(entity.getLocation())).list();
            found.forEach(hit);
        });
    }
}
