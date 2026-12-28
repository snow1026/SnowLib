package io.github.lumpq.snowlib.fx;

import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;

/**
 * 점으로 이루어진 모양입니다. 파티클을 그리거나, 몹과 블록을 줄지어 놓을 자리를 구할 때 씁니다.
 *
 * <pre>{@code
 * Shape seal = Shape.circle(3, 60).plus(Shape.star(5, 3, 1.2, 12)); // 마법진
 * Brush.of(Particle.FLAME).draw(seal, player.getLocation());
 *
 * Shape gate = Shape.circle(2, 40).rotateX(90);                      // 앞을 보고 선 원
 * }</pre>
 *
 * <p>좌표는 앞이 +Z, 위가 +Y, 왼쪽이 +X이고, {@link #at(Location)}으로 놓을 때 그 위치가 보는 방향에 맞춰 돌아갑니다.
 * 한 번 만든 모양은 바뀌지 않으므로 필드에 두고 계속 써도 됩니다.
 */
public final class Shape {
    private final List<Vector> points;

    private Shape(List<Vector> points) {
        this.points = points;
    }

    private static Shape of(int count, IntFunction<Vector> point) {
        List<Vector> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) result.add(point.apply(i));
        return new Shape(result);
    }

    // ---- 만들기 ----
    /**
     * 점을 직접 정합니다.
     *
     * @param points 점의 좌표
     * @return 새 모양
     */
    public static Shape points(List<Vector> points) { return of(points.size(), i -> points.get(i).clone()); }

    /**
     * 바닥에 놓인 원입니다.
     *
     * @param radius 반지름
     * @param count 점의 개수
     * @return 새 모양
     */
    public static Shape circle(double radius, int count) { return of(count, i -> turn(Math.PI * 2 * i / count, radius, 0)); }

    /**
     * 앞을 가운데로 한 부채꼴의 둥근 가장자리입니다. 칼을 휘두른 자국에 씁니다.
     *
     * @param radius 반지름
     * @param degrees 각도
     * @param count 점의 개수
     * @return 새 모양. 점은 왼쪽에서 오른쪽 순서
     */
    public static Shape arc(double radius, double degrees, int count) {
        double half = Math.toRadians(degrees) / 2;
        return of(count, i -> turn(half - (count == 1 ? half : half * 2 * i / (count - 1)), radius, 0));
    }

    private static Vector turn(double angle, double radius, double y) { return new Vector(Math.sin(angle) * radius, y, Math.cos(angle) * radius); }

    /**
     * 안이 채워진 원입니다. 점이 고르게 퍼집니다.
     *
     * @param radius 반지름
     * @param count 점의 개수
     * @return 새 모양
     */
    public static Shape disc(double radius, int count) { return of(count, i -> turn(Math.PI * (3 - Math.sqrt(5)) * i, Math.sqrt((i + 0.5) / count) * radius, 0)); }

    /**
     * 속이 빈 구입니다. 점이 고르게 퍼집니다.
     *
     * @param radius 반지름
     * @param count 점의 개수
     * @return 새 모양
     */
    public static Shape sphere(double radius, int count) {
        return of(count, i -> {
            double y = 1 - 2 * (i + 0.5) / count;
            return turn(Math.PI * (3 - Math.sqrt(5)) * i, Math.sqrt(1 - y * y) * radius, y * radius);
        });
    }

    /**
     * 앞으로 뻗은 선입니다.
     *
     * @param length 길이
     * @param count 점의 개수
     * @return 새 모양
     */
    public static Shape line(double length, int count) { return of(count, i -> new Vector(0, 0, count == 1 ? 0 : length * i / (count - 1))); }

    /**
     * 점들을 차례로 잇는 선입니다.
     *
     * @param spacing 점 사이의 간격
     * @param corners 꼭짓점
     * @return 새 모양
     */
    public static Shape path(double spacing, Vector... corners) {
        List<Vector> result = new ArrayList<>();
        for (int i = 1; i < corners.length; i++) {
            Vector step = corners[i].clone().subtract(corners[i - 1]);
            int count = Math.max(1, (int) Math.ceil(step.length() / Math.max(0.01, spacing)));
            for (int j = 0; j < count; j++) result.add(corners[i - 1].clone().add(step.clone().multiply((double) j / count)));
        }
        if (corners.length > 0) result.add(corners[corners.length - 1].clone());
        return new Shape(result);
    }

    /**
     * 정다각형의 테두리입니다. 한 꼭짓점이 앞을 향합니다.
     *
     * @param sides 변의 개수. 3 이상
     * @param radius 중심에서 꼭짓점까지의 거리
     * @param perSide 변마다의 점 개수
     * @return 새 모양
     */
    public static Shape polygon(int sides, double radius, int perSide) {
        if (sides < 3) throw new IllegalArgumentException("변은 3개 이상이어야 합니다: " + sides);
        return ring(sides, i -> turn(Math.PI * 2 * i / sides, radius, 0), perSide);
    }

    /**
     * 별 모양의 테두리입니다.
     *
     * @param tips 뾰족한 끝의 개수. 2 이상
     * @param outer 바깥 반지름
     * @param inner 안쪽 반지름
     * @param perSide 변마다의 점 개수
     * @return 새 모양
     */
    public static Shape star(int tips, double outer, double inner, int perSide) {
        if (tips < 2) throw new IllegalArgumentException("별의 끝은 2개 이상이어야 합니다: " + tips);
        return ring(tips * 2, i -> turn(Math.PI * i / tips, i % 2 == 0 ? outer : inner, 0), perSide);
    }

    private static Shape ring(int corners, IntFunction<Vector> corner, int perSide) {
        return of(corners * perSide, i -> {
            Vector from = corner.apply(i / perSide);
            return from.add(corner.apply((i / perSide + 1) % corners).subtract(from.clone()).multiply((double) (i % perSide) / perSide));
        });
    }

    /**
     * 위로 감아 올라가는 나선입니다.
     *
     * @param radius 반지름
     * @param height 높이
     * @param turns 감는 횟수
     * @param count 점의 개수
     * @return 새 모양. 점은 아래에서 위 순서
     */
    public static Shape helix(double radius, double height, double turns, int count) { return of(count, i -> turn(Math.PI * 2 * turns * i / count, radius, height * i / count)); }

    /**
     * 안에서 밖으로 풀리는 소용돌이입니다.
     *
     * @param radius 바깥 반지름
     * @param turns 감는 횟수
     * @param count 점의 개수
     * @return 새 모양. 점은 안에서 밖 순서
     */
    public static Shape spiral(double radius, double turns, int count) { return of(count, i -> turn(Math.PI * 2 * turns * i / count, radius * i / count, 0)); }

    /**
     * 위로 갈수록 넓어지는 회오리입니다.
     *
     * @param radius 맨 위의 반지름
     * @param height 높이
     * @param turns 감는 횟수
     * @param count 점의 개수
     * @return 새 모양
     */
    public static Shape tornado(double radius, double height, double turns, int count) {
        return of(count, i -> turn(Math.PI * 2 * turns * i / count, radius * i / count, height * i / count));
    }

    /**
     * 상자의 모서리입니다. 바닥 가운데가 중심입니다.
     *
     * @param width 가로(X)
     * @param height 높이(Y)
     * @param depth 앞뒤(Z)
     * @param spacing 점 사이의 간격
     * @return 새 모양
     */
    public static Shape box(double width, double height, double depth, double spacing) {
        List<Vector> result = new ArrayList<>();
        double x = width / 2;
        double z = depth / 2;
        Vector[] floor = {new Vector(-x, 0, -z), new Vector(x, 0, -z), new Vector(x, 0, z), new Vector(-x, 0, z)};
        for (int i = 0; i < 4; i++) {
            Vector from = floor[i];
            Vector to = floor[(i + 1) % 4];
            Vector up = new Vector(0, height, 0);
            result.addAll(path(spacing, from, to).points);
            result.addAll(path(spacing, from.clone().add(up), to.clone().add(up)).points);
            result.addAll(path(spacing, from, from.clone().add(up)).points);
        }
        return new Shape(result);
    }

    /**
     * 도넛 모양의 고리입니다.
     *
     * @param radius 고리의 반지름
     * @param tube 관의 반지름
     * @param count 점의 개수
     * @return 새 모양
     */
    public static Shape torus(double radius, double tube, int count) {
        return of(count, i -> {
            double around = Math.PI * 2 * i / count;
            double across = Math.PI * (3 - Math.sqrt(5)) * i;
            return turn(around, radius + Math.cos(across) * tube, Math.sin(across) * tube);
        });
    }

    /**
     * 앞에서 보이는 세워진 하트입니다.
     *
     * @param size 높이의 절반쯤 되는 크기
     * @param count 점의 개수
     * @return 새 모양
     */
    public static Shape heart(double size, int count) {
        return of(count, i -> {
            double t = Math.PI * 2 * i / count;
            return new Vector(16 * Math.pow(Math.sin(t), 3), 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t), 0).multiply(size / 16);
        });
    }

    /**
     * 등에 달린 날개 한 쌍입니다. 엔티티의 위치에 놓으면 등 뒤에 펼쳐집니다.
     *
     * @param size 날개 한쪽의 너비
     * @param count 한쪽의 점 개수
     * @return 새 모양
     */
    public static Shape wings(double size, int count) {
        List<Vector> result = new ArrayList<>(count * 2);
        for (int side : new int[] {1, -1}) {
            for (int i = 0; i < count; i++) {
                double t = Math.PI * 2 * i / count;
                double r = Math.exp(Math.cos(t)) - 2 * Math.cos(4 * t) - Math.pow(Math.sin(t / 12), 5); // 나비 곡선의 한쪽
                double x = Math.abs(Math.sin(t) * r) / 3 * size;
                result.add(new Vector(side * (x + 0.1), 1.2 + Math.cos(t) * r / 4 * size, -0.35 - x * 0.25));
            }
        }
        return new Shape(result);
    }

    // ---- 바꾸기 ----
    /**
     * 모든 점을 바꿉니다.
     *
     * @param change 점을 받아 새 점을 반환할 함수
     * @return 새 모양
     */
    public Shape map(UnaryOperator<Vector> change) { return of(points.size(), i -> change.apply(points.get(i).clone())); }

    /**
     * 크기를 바꿉니다.
     *
     * @param times 곱할 값
     * @return 새 모양
     */
    public Shape scale(double times) { return map(point -> point.multiply(times)); }

    /**
     * 옮깁니다.
     *
     * @param x 왼쪽
     * @param y 위쪽
     * @param z 앞쪽
     * @return 새 모양
     */
    public Shape move(double x, double y, double z) { return map(point -> point.add(new Vector(x, y, z))); }

    /**
     * 앞뒤로 기울입니다. 바닥의 원을 90도 돌리면 앞을 보고 서게 됩니다.
     *
     * @param degrees 각도
     * @return 새 모양
     */
    public Shape rotateX(double degrees) { return map(point -> point.rotateAroundX(Math.toRadians(degrees))); }

    /**
     * 좌우로 돌립니다.
     *
     * @param degrees 각도
     * @return 새 모양
     */
    public Shape rotateY(double degrees) { return map(point -> point.rotateAroundY(Math.toRadians(degrees))); }

    /**
     * 옆으로 기울입니다. 비스듬히 벤 자국에 씁니다.
     *
     * @param degrees 각도
     * @return 새 모양
     */
    public Shape rotateZ(double degrees) { return map(point -> point.rotateAroundZ(Math.toRadians(degrees))); }

    /**
     * 다른 모양을 합칩니다.
     *
     * @param other 더할 모양
     * @return 새 모양. 점은 이 모양 뒤에 다른 모양 순서
     */
    public Shape plus(Shape other) {
        List<Vector> result = new ArrayList<>(points);
        result.addAll(other.points);
        return new Shape(result);
    }

    /**
     * 중심을 돌며 같은 모양을 여러 개 놓습니다.
     *
     * @param count 개수
     * @return 새 모양
     */
    public Shape repeat(int count) {
        Shape result = this;
        for (int i = 1; i < count; i++) result = result.plus(rotateY(360.0 * i / count));
        return result;
    }

    /**
     * 점의 순서를 섞습니다. 흩어진 순서로 나타나게 그릴 때 씁니다.
     *
     * @return 새 모양
     */
    public Shape shuffle() {
        List<Vector> result = new ArrayList<>(points);
        Collections.shuffle(result);
        return new Shape(result);
    }

    /**
     * 순서대로 일부 점만 남깁니다.
     *
     * @param from 시작 비율. 0~1
     * @param to 끝 비율. 0~1
     * @return 새 모양
     */
    public Shape part(double from, double to) {
        int start = (int) Math.round(Math.clamp(from, 0, 1) * points.size());
        return new Shape(points.subList(start, Math.max(start, (int) Math.round(Math.clamp(to, 0, 1) * points.size()))));
    }

    // ---- 놓기 ----
    /**
     * 점의 개수를 반환합니다.
     *
     * @return 점의 개수
     */
    public int size() { return points.size(); }

    /**
     * 점의 좌표를 반환합니다.
     *
     * @return 복사본
     */
    public List<Vector> points() { return points.stream().map(Vector::clone).toList(); }

    /**
     * 위치가 보는 방향에 맞춰 놓습니다. 위아래 각도도 따릅니다.
     *
     * @param origin 중심
     * @return 점마다의 위치
     */
    public List<Location> at(Location origin) { return place(origin, origin.getPitch()); }

    /**
     * 좌우 방향만 맞추고 평평하게 놓습니다. 바닥에 그리는 모양에 씁니다.
     *
     * @param origin 중심
     * @return 점마다의 위치
     */
    public List<Location> flat(Location origin) { return place(origin, 0); }

    private List<Location> place(Location origin, float pitch) {
        double up = Math.toRadians(pitch);
        double side = -Math.toRadians(origin.getYaw());
        List<Location> result = new ArrayList<>(points.size());
        for (Vector point : points) result.add(origin.clone().add(point.clone().rotateAroundX(up).rotateAroundY(side)));
        return result;
    }
}
