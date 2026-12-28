package io.github.lumpq.snowlib.network;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * 어느 서버의 위치인지까지 담은 위치입니다. 다른 서버의 월드는 이 서버에 없으므로 {@link Location}으로 나타낼 수 없습니다. 그대로 저장해 워프나 집에 쓸 수 있습니다.
 *
 * @param server 서버의 이름
 * @param world 월드의 이름
 * @param x x좌표
 * @param y y좌표
 * @param z z좌표
 * @param yaw 좌우로 보는 방향
 * @param pitch 위아래로 보는 방향
 */
public record NetworkLocation(String server, String world, double x, double y, double z, float yaw, float pitch) {
    /**
     * 이 서버의 위치를 담습니다.
     *
     * @param location 위치
     * @return 서버 이름이 붙은 위치
     */
    public static NetworkLocation of(Location location) {
        World world = location.getWorld();
        if (world == null) throw new IllegalArgumentException("월드가 없는 위치입니다.");
        return new NetworkLocation(Network.server().name(), world.getName(), location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
    }

    /** {@return 이 서버에서의 위치; 월드가 없으면 {@code null}} */
    public Location toLocation() {
        World found = Bukkit.getWorld(world);
        return found == null ? null : new Location(found, x, y, z, yaw, pitch);
    }
}
