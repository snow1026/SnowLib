package io.github.lumpq.snowlib.fx;

import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

/**
 * 공간을 지나는 부드러운 길입니다. 유도탄, 이동하는 발판, 카메라처럼 정해진 길을 따라갈 때 씁니다.
 *
 * <pre>{@code
 * Curve jump = Curve.arc(from, to, 4);         // 4블록 높이로 포물선
 * Location middle = jump.at(0.5);
 * Motion.along(plugin, entity, jump, Duration.ofSeconds(1), Easing.IN_OUT);
 * }</pre>
 */
public final class Curve {
    private final Location origin;
    private final DoubleFunction<Vector> path;

    private Curve(Location origin, DoubleFunction<Vector> path) {
        this.origin = origin.clone();
        this.path = path;
    }

    private static Vector[] vectors(Location... points) {
        Vector[] result = new Vector[points.length];
        for (int i = 0; i < points.length; i++) result[i] = points[i].toVector();
        return result;
    }

    /**
     * 곧은 길입니다.
     *
     * @param from 시작
     * @param to 끝
     * @return 새 길
     */
    public static Curve line(Location from, Location to) { return bezier(from, to); }

    /**
     * 위로 솟았다가 내려오는 길입니다.
     *
     * @param from 시작
     * @param to 끝
     * @param height 두 점을 이은 선보다 가장 높이 솟는 높이
     * @return 새 길
     */
    public static Curve arc(Location from, Location to, double height) {
        Vector start = from.toVector();
        Vector step = to.toVector().subtract(start);
        return new Curve(from, t -> start.clone().add(step.clone().multiply(t)).add(new Vector(0, 4 * height * t * (1 - t), 0)));
    }

    /**
     * 가운데 점들에 이끌려 휘는 베지에 곡선입니다. 처음과 끝 점만 지나갑니다.
     *
     * @param points 두 개 이상의 점
     * @return 새 길
     */
    public static Curve bezier(Location... points) {
        need(points);
        Vector[] all = vectors(points);
        return new Curve(points[0], t -> {
            Vector[] work = new Vector[all.length];
            for (int i = 0; i < all.length; i++) work[i] = all[i].clone();
            for (int size = all.length - 1; size > 0; size--) for (int i = 0; i < size; i++) work[i].multiply(1 - t).add(work[i + 1].clone().multiply(t));
            return work[0];
        });
    }

    /**
     * 모든 점을 지나는 부드러운 곡선입니다.
     *
     * @param points 두 개 이상의 점
     * @return 새 길
     */
    public static Curve through(Location... points) {
        need(points);
        Vector[] all = vectors(points);
        return new Curve(points[0], t -> {
            double scaled = t * (all.length - 1);
            int i = Math.min((int) scaled, all.length - 2);
            double u = scaled - i;
            Vector a = all[Math.max(0, i - 1)];
            Vector b = all[i];
            Vector c = all[i + 1];
            Vector d = all[Math.min(all.length - 1, i + 2)];
            return new Vector(spline(a.getX(), b.getX(), c.getX(), d.getX(), u), spline(a.getY(), b.getY(), c.getY(), d.getY(), u), spline(a.getZ(), b.getZ(), c.getZ(), d.getZ(), u));
        });
    }

    private static void need(Location[] points) { if (points.length < 2) throw new IllegalArgumentException("점이 두 개 이상 필요합니다."); }

    private static double spline(double a, double b, double c, double d, double t) {
        return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
    }

    /**
     * 길 위의 위치를 계산합니다. 보는 방향은 길의 진행 방향입니다.
     *
     * @param progress 0이면 시작, 1이면 끝
     * @return 새 위치
     */
    public Location at(double progress) {
        double t = Math.clamp(progress, 0, 1);
        Vector point = path.apply(t);
        Vector ahead = path.apply(Math.min(1, t + 0.01)).subtract(path.apply(Math.max(0, t - 0.01)));
        Location result = new Location(origin.getWorld(), point.getX(), point.getY(), point.getZ(), origin.getYaw(), origin.getPitch());
        return ahead.lengthSquared() < 1e-9 ? result : result.setDirection(ahead);
    }

    /**
     * 길을 같은 비율로 나눈 위치들을 구합니다.
     *
     * @param count 2 이상의 개수
     * @return 시작부터 끝까지의 위치
     */
    public List<Location> points(int count) {
        List<Location> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) result.add(at(count == 1 ? 0 : (double) i / (count - 1)));
        return result;
    }

    /**
     * 길의 길이를 어림합니다.
     *
     * @return 블록 단위의 길이
     */
    public double length() {
        double sum = 0;
        Vector last = path.apply(0);
        for (int i = 1; i <= 64; i++) {
            Vector next = path.apply(i / 64.0);
            sum += last.distance(next);
            last = next;
        }
        return sum;
    }
}
