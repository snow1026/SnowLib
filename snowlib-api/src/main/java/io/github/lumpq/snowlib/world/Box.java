package io.github.lumpq.snowlib.world;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * 두 모서리로 정한 블록 단위의 네모난 공간입니다. 양쪽 모서리의 블록을 모두 포함합니다.
 *
 * <pre>{@code
 * Box arena = Box.of(first, second);
 * if (arena.contains(player.getLocation())) ...
 * Location spot = arena.random();
 * arena.outline().forEach(block -> block.setType(Material.GLOWSTONE));
 * }</pre>
 *
 * @param world 월드
 * @param minX 가장 작은 X
 * @param minY 가장 작은 Y
 * @param minZ 가장 작은 Z
 * @param maxX 가장 큰 X
 * @param maxY 가장 큰 Y
 * @param maxZ 가장 큰 Z
 */
public record Box(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    /** 크기의 순서를 확인합니다. */
    public Box {
        Objects.requireNonNull(world, "월드");
        if (minX > maxX || minY > maxY || minZ > maxZ) throw new IllegalArgumentException("작은 좌표와 큰 좌표의 순서가 바뀌었습니다.");
    }

    /**
     * 두 모서리로 만듭니다. 순서는 상관없습니다.
     *
     * @param first 한 모서리
     * @param second 반대쪽 모서리
     * @return 새 공간
     */
    public static Box of(Location first, Location second) {
        if (!Objects.equals(first.getWorld(), second.getWorld())) throw new IllegalArgumentException("두 모서리는 같은 월드에 있어야 합니다.");
        return new Box(first.getWorld(), Math.min(first.getBlockX(), second.getBlockX()), Math.min(first.getBlockY(), second.getBlockY()), Math.min(first.getBlockZ(), second.getBlockZ()),
                Math.max(first.getBlockX(), second.getBlockX()), Math.max(first.getBlockY(), second.getBlockY()), Math.max(first.getBlockZ(), second.getBlockZ()));
    }

    /**
     * 가운데 블록에서 같은 거리만큼 넓힙니다.
     *
     * @param center 가운데
     * @param side 가로 거리
     * @param height 위아래 거리
     * @return 새 공간
     */
    public static Box around(Location center, int side, int height) { return of(center.clone().subtract(side, height, side), center.clone().add(side, height, side)); }

    /**
     * 위치가 안인지 확인합니다.
     *
     * @param location 위치
     * @return 안이면 {@code true}
     */
    public boolean contains(Location location) { return world.equals(location.getWorld()) && contains(location.getBlockX(), location.getBlockY(), location.getBlockZ()); }

    /**
     * 블록 좌표가 안인지 확인합니다.
     *
     * @param x X
     * @param y Y
     * @param z Z
     * @return 안이면 {@code true}
     */
    public boolean contains(int x, int y, int z) { return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ; }

    /**
     * 다른 공간과 겹치는지 확인합니다.
     *
     * @param other 다른 공간
     * @return 한 블록이라도 겹치면 {@code true}
     */
    public boolean overlaps(Box other) {
        return world.equals(other.world) && minX <= other.maxX && maxX >= other.minX && minY <= other.maxY && maxY >= other.minY && minZ <= other.maxZ && maxZ >= other.minZ;
    }

    /**
     * 모든 방향으로 넓히거나 줄입니다.
     *
     * @param side 가로로 넓힐 블록. 음수면 줄임
     * @param height 위아래로 넓힐 블록
     * @return 새 공간
     */
    public Box grow(int side, int height) { return new Box(world, minX - side, minY - height, minZ - side, maxX + side, maxY + height, maxZ + side); }

    /** {@return 안의 블록 수} */
    public long volume() { return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1); }

    /** {@return 정가운데} */
    public Location center() { return new Location(world, (minX + maxX + 1) / 2.0, (minY + maxY + 1) / 2.0, (minZ + maxZ + 1) / 2.0); }

    /** {@return 바닥의 가운데} */
    public Location floor() {
        Location center = center();
        center.setY(minY);
        return center;
    }

    /** {@return 안의 무작위 블록 가운데} */
    public Location random() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return new Location(world, random.nextInt(minX, maxX + 1) + 0.5, random.nextInt(minY, maxY + 1), random.nextInt(minZ, maxZ + 1) + 0.5);
    }

    /**
     * 모든 블록을 돌아봅니다. 큰 공간을 바꿀 때는 {@link BlockEdit}을 쓰세요.
     *
     * @param action 할 일
     */
    public void forEach(Consumer<Block> action) {
        for (int y = minY; y <= maxY; y++) for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) action.accept(world.getBlockAt(x, y, z));
    }

    /** {@return 열두 모서리의 블록} */
    public List<Block> outline() {
        List<Block> result = new ArrayList<>();
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean two = (y == minY || y == maxY) && (z == minZ || z == maxZ);
                boolean one = y == minY || y == maxY || z == minZ || z == maxZ;
                if (two) for (int x = minX; x <= maxX; x++) result.add(world.getBlockAt(x, y, z));
                else if (one) {
                    result.add(world.getBlockAt(minX, y, z));
                    if (maxX != minX) result.add(world.getBlockAt(maxX, y, z));
                }
            }
        }
        return result;
    }

    /** {@return 안에 있는 엔티티} */
    public Collection<Entity> entities() { return world.getNearbyEntities(new BoundingBox(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1)); }

    /** {@return 안에 있는 플레이어} */
    public List<Player> players() { return world.getPlayers().stream().filter(player -> contains(player.getLocation())).toList(); }
}
