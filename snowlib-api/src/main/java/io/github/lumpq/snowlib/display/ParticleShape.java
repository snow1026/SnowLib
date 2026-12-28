package io.github.lumpq.snowlib.display;

import io.github.lumpq.snowlib.fx.Shape;
import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** 파티클이나 엔티티를 놓을 점을 모양대로 계산합니다. */
public enum ParticleShape {
    /** 한 점 */
    POINT,
    /** 바닥과 나란한 고리 */
    RING,
    /** 바닥과 나란한 원판 */
    DISC,
    /** 공의 겉면 */
    SPHERE,
    /** 바라보는 방향으로 뻗은 직선 */
    LINE,
    /** 바라보는 방향의 부채꼴 */
    CONE,
    /** 위로 올라가는 나선 */
    HELIX,
    /** 앞을 가운데로 한 120도의 둥근 자국. 칼을 휘두른 모양 */
    ARC,
    /** 별 */
    STAR,
    /** 네모 */
    SQUARE,
    /** 안에서 밖으로 풀리는 소용돌이 */
    SPIRAL,
    /** 위로 갈수록 넓어지는 회오리 */
    TORNADO,
    /** 앞에서 보이는 세워진 하트 */
    HEART;

    /**
     * 이름으로 모양을 찾습니다.
     *
     * @param name 대소문자를 가리지 않는 이름
     * @return 모양
     * @throws IllegalArgumentException 없는 모양인 경우
     */
    public static ParticleShape of(String name) {
        try {
            return valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("모양은 point, ring, disc, sphere, line, cone, helix, arc, star, square, spiral, tornado, heart 중에서 고르세요: " + name);
        }
    }

    /**
     * 점을 계산합니다.
     *
     * @param center 가운데; 직선과 부채꼴은 이 위치가 바라보는 방향으로 뻗음
     * @param size 반지름 또는 길이
     * @param count 점의 수
     * @return 점의 위치
     */
    public List<Location> points(Location center, double size, int count) {
        Shape shape = switch (this) {
            case ARC -> Shape.arc(size, 120, count);
            case STAR -> Shape.star(5, size, size * 0.4, Math.max(1, count / 10));
            case SQUARE -> Shape.polygon(4, size, Math.max(1, count / 4)).rotateY(45);
            case SPIRAL -> Shape.spiral(size, 2, count);
            case TORNADO -> Shape.tornado(size, size * 2, 4, count);
            case HEART -> Shape.heart(size, count);
            default -> null;
        };
        if (shape != null) return shape.flat(center);
        List<Location> result = new ArrayList<>(count);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            double ratio = count == 1 ? 0 : (double) i / count;
            double angle = ratio * Math.PI * 2;
            result.add(center.clone().add(switch (this) {
                case POINT -> new Vector();
                case RING -> new Vector(Math.cos(angle) * size, 0, Math.sin(angle) * size);
                case DISC -> {
                    double radius = Math.sqrt(random.nextDouble()) * size;
                    double turn = random.nextDouble(Math.PI * 2);
                    yield new Vector(Math.cos(turn) * radius, 0, Math.sin(turn) * radius);
                }
                case SPHERE -> {
                    double y = 1 - 2 * (i + 0.5) / count; // 피보나치 구: 점이 고르게 퍼짐
                    double radius = Math.sqrt(1 - y * y);
                    double turn = Math.PI * (3 - Math.sqrt(5)) * i;
                    yield new Vector(Math.cos(turn) * radius, y, Math.sin(turn) * radius).multiply(size);
                }
                case LINE -> center.getDirection().multiply(size * (count == 1 ? 1 : (double) i / (count - 1)));
                case CONE -> center.getDirection().rotateAroundY(Math.toRadians(random.nextDouble(-45, 45))).multiply(Math.sqrt(random.nextDouble()) * size);
                default -> new Vector(Math.cos(angle * 3) * size, ratio * size * 2, Math.sin(angle * 3) * size);
            }));
        }
        return result;
    }
}
