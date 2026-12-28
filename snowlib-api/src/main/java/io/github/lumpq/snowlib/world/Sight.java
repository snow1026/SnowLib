package io.github.lumpq.snowlib.world;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * 시야와 블록 통과를 확인합니다. 전투, 투사체, 몹의 행동, 길 찾기가 모두 이 클래스로 벽을 확인합니다.
 *
 * <p>물은 막지 않는 것으로, 풀이나 횃불처럼 지나갈 수 있는 블록은 벽이 아닌 것으로 봅니다.
 */
@SuppressWarnings("unused")
public final class Sight {
    /** 확인하는 방법입니다. 서버가 없는 시험에서 바꿔 끼웁니다. */
    public interface Eyes {
        /**
         * 눈에 보이는지 확인합니다.
         *
         * @param from 보는 생물
         * @param to 볼 엔티티
         * @return 사이에 벽이 없으면 {@code true}
         */
        default boolean clear(LivingEntity from, Entity to) { return from.hasLineOfSight(to); }

        /**
         * 처음 부딪히는 블록을 찾습니다.
         *
         * @param from 시작 위치
         * @param direction 방향
         * @param range 거리
         * @return 부딪힌 곳; 없으면 {@code null}
         */
        default RayTraceResult ray(Location from, Vector direction, double range) {
            return Objects.requireNonNull(from.getWorld()).rayTraceBlocks(from, direction, range, FluidCollisionMode.NEVER, true);
        }

        /**
         * 처음 부딪히는 엔티티를 찾습니다. 벽은 따지지 않습니다.
         *
         * @param from 시작 위치
         * @param direction 방향
         * @param range 거리
         * @param size 줄기의 두께
         * @param filter 맞을 수 있는 엔티티
         * @return 부딪힌 곳; 없으면 {@code null}
         */
        default RayTraceResult entity(Location from, Vector direction, double range, double size, Predicate<Entity> filter) {
            return Objects.requireNonNull(from.getWorld()).rayTraceEntities(from, direction, range, size, filter);
        }

        /**
         * 지나갈 수 있는 블록인지 확인합니다.
         *
         * @param block 블록
         * @return 지나갈 수 있으면 {@code true}
         */
        default boolean open(Block block) { return block.isPassable(); }

        /**
         * 블록의 높이를 구합니다.
         *
         * @param block 블록
         * @return 반 블록이면 0.5처럼 충돌 상자의 높이
         */
        default double height(Block block) { return block.getBoundingBox().getHeight(); }
    }

    private static final Eyes SERVER = new Eyes() {};
    private static volatile Eyes eyes = SERVER;

    private Sight() {}

    /**
     * 확인하는 방법을 바꿉니다. 시험에서만 쓰세요.
     *
     * @param value 방법; {@code null}이면 서버의 계산으로 되돌림
     */
    public static void eyes(Eyes value) { eyes = Objects.requireNonNullElse(value, SERVER); }

    /**
     * 눈에 보이는지 확인합니다.
     *
     * @param from 보는 생물
     * @param to 볼 엔티티
     * @return 사이에 벽이 없으면 {@code true}
     */
    public static boolean clear(LivingEntity from, Entity to) { return eyes.clear(from, to); }

    /**
     * 처음 부딪히는 블록을 찾습니다.
     *
     * @param from 시작 위치
     * @param direction 방향
     * @param range 거리
     * @return 부딪힌 곳; 없으면 {@code null}
     */
    public static RayTraceResult ray(Location from, Vector direction, double range) { return eyes.ray(from, direction, range); }

    /**
     * 처음 부딪히는 엔티티를 찾습니다. 벽은 따지지 않습니다.
     *
     * @param from 시작 위치
     * @param direction 방향
     * @param range 거리
     * @param size 줄기의 두께
     * @param filter 맞을 수 있는 엔티티
     * @return 부딪힌 곳; 없으면 {@code null}
     */
    public static RayTraceResult entity(Location from, Vector direction, double range, double size, Predicate<Entity> filter) { return eyes.entity(from, direction, range, size, filter); }

    /**
     * 지나갈 수 있는 블록인지 확인합니다.
     *
     * @param block 블록
     * @return 지나갈 수 있으면 {@code true}
     */
    public static boolean open(Block block) { return eyes.open(block); }

    /**
     * 블록의 높이를 구합니다.
     *
     * @param block 블록
     * @return 충돌 상자의 높이
     */
    public static double height(Block block) { return eyes.height(block); }
}
