package io.github.lumpq.snowlib.world;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * 블록과 지형을 다루는 도우미입니다.
 *
 * <pre>{@code
 * Blocks.connected(block, 64, other -> other.getType() == block.getType()) // 광맥 한 번에 캐기
 *         .forEach(ore -> ore.breakNaturally(tool));
 * Blocks.temporary(plugin, wall, Material.ICE.createBlockData(), Duration.ofSeconds(5));  // 5초 뒤 복구
 * Location home = Blocks.safe(location, 5);                                              // 안전하게 설 수 있는 곳
 * }</pre>
 */
public final class Blocks {
    private Blocks() {}

    /**
     * 맞닿은 블록을 찾아 나갑니다. 대각선으로 닿은 것도 포함합니다.
     *
     * @param start 시작 블록. 항상 결과에 포함됨
     * @param max 최대 개수
     * @param same 이어지는 블록의 조건
     * @return 가까운 순서의 블록
     */
    public static List<Block> connected(Block start, int max, Predicate<Block> same) {
        Set<Block> seen = new HashSet<>(Set.of(start));
        Deque<Block> queue = new ArrayDeque<>(seen);
        List<Block> result = new ArrayList<>();
        while (!queue.isEmpty() && result.size() < max) {
            Block block = queue.poll();
            result.add(block);
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        Block next = block.getRelative(x, y, z);
                        if (seen.add(next) && same.test(next)) queue.add(next);
                    }
                }
            }
        }
        return result;
    }

    /**
     * 나무 한 그루의 통나무를 찾습니다. 위쪽에 자연 생성된 나뭇잎이 없으면 건물로 보고 찾지 않습니다.
     *
     * @param log 맨 아래쪽 통나무
     * @param max 최대 개수
     * @return 나무의 통나무; 나무가 아니면 빈 목록
     */
    public static List<Block> tree(Block log, int max) {
        if (!Tag.LOGS.isTagged(log.getType())) return List.of();
        List<Block> logs = connected(log, max, block -> Tag.LOGS.isTagged(block.getType()) && block.getY() >= log.getY());
        boolean alive = logs.stream().anyMatch(block -> {
            for (int[] step : new int[][] {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}}) {
                if (block.getRelative(step[0], step[1], step[2]).getBlockData() instanceof org.bukkit.block.data.type.Leaves leaves && !leaves.isPersistent()) return true;
            }
            return false;
        });
        return alive ? logs : List.of();
    }

    /**
     * 블록을 잠시 바꿨다가 되돌립니다. 그동안 다른 이유로 바뀌었으면 되돌리지 않습니다. 플러그인이 꺼지면 되돌리지 못하므로 짧게 쓰세요.
     *
     * @param plugin 소유 플러그인
     * @param block 블록
     * @param data 잠시 놓을 블록
     * @param time 유지할 시간
     */
    public static void temporary(Plugin plugin, Block block, BlockData data, Duration time) {
        BlockData old = block.getBlockData();
        block.setBlockData(data, false);
        BlockData placed = block.getBlockData();
        SnowScheduler.of(plugin).region(block.getLocation()).after(time, () -> {
            if (block.getBlockData().equals(placed)) block.setBlockData(old, false);
        });
    }

    /**
     * 정한 플레이어에게만 다른 블록으로 보이게 합니다. 실제 블록은 바뀌지 않습니다.
     *
     * @param plugin 소유 플러그인
     * @param viewers 볼 플레이어
     * @param at 위치
     * @param data 보여 줄 블록
     * @param time 유지할 시간
     */
    public static void fake(Plugin plugin, Collection<? extends Player> viewers, Location at, BlockData data, Duration time) {
        for (Player viewer : List.copyOf(viewers)) {
            viewer.sendBlockChange(at, data);
            SnowScheduler.of(plugin).entity(viewer).after(time, () -> {
                if (viewer.getWorld().equals(at.getWorld())) viewer.sendBlockChange(at, at.getBlock().getBlockData());
            });
        }
    }

    // ---- 지형 ----
    /**
     * 서 있을 수 있는 자리인지 확인합니다.
     *
     * @param feet 발의 위치
     * @return 단단하고 위험하지 않은 바닥 위에 두 칸이 비어 있으면 {@code true}
     */
    public static boolean isSafe(Location feet) {
        Block block = feet.getBlock();
        Block floor = block.getRelative(0, -1, 0);
        return floor.getType().isSolid() && !harmful(floor.getType()) && open(block) && open(block.getRelative(0, 1, 0));
    }

    private static boolean open(Block block) { return block.isPassable() && !block.isLiquid() && !harmful(block.getType()); }

    private static boolean harmful(Material type) {
        return switch (type) {
            case LAVA, FIRE, SOUL_FIRE, MAGMA_BLOCK, CACTUS, CAMPFIRE, SOUL_CAMPFIRE, SWEET_BERRY_BUSH, POWDER_SNOW, WITHER_ROSE, POINTED_DRIPSTONE, NETHER_PORTAL, END_PORTAL -> true;
            default -> false;
        };
    }

    /**
     * 가까운 안전한 자리를 찾습니다.
     *
     * @param near 기준 위치
     * @param radius 찾을 거리. 작을수록 빠름
     * @return 블록 가운데의 위치. 보는 방향은 기준과 같음; 없으면 {@code null}
     */
    public static Location safe(Location near, int radius) {
        Location best = null;
        double distance = Double.MAX_VALUE;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    double length = x * x + y * y + z * z;
                    if (length >= distance) continue;
                    Location at = new Location(near.getWorld(), near.getBlockX() + x + 0.5, near.getBlockY() + y, near.getBlockZ() + z + 0.5, near.getYaw(), near.getPitch());
                    if (!isSafe(at)) continue;
                    best = at;
                    distance = length;
                }
            }
        }
        return best;
    }

    /**
     * 아래로 내려가며 바닥을 찾습니다.
     *
     * @param from 시작 위치
     * @param max 내려갈 최대 거리
     * @return 바닥 위의 위치; 없으면 {@code null}
     */
    public static Location ground(Location from, int max) {
        Block block = from.getBlock();
        for (int i = 0; i <= max && block.getY() > Objects.requireNonNull(from.getWorld()).getMinHeight(); i++, block = block.getRelative(0, -1, 0)) {
            Block floor = block.getRelative(0, -1, 0);
            if (!block.isPassable() || floor.isPassable()) continue;
            Location result = from.clone();
            result.setY(floor.getY() + floor.getBoundingBox().getHeight());
            return result;
        }
        return null;
    }

    /**
     * 중심에서 정한 거리 안의 무작위 지상에서 안전한 자리를 찾습니다. 야생 이동에 씁니다. 청크는 틱마다 하나씩 불러옵니다.
     *
     * @param plugin 소유 플러그인
     * @param center 중심
     * @param min 최소 거리
     * @param max 최대 거리
     * @param tries 시도할 횟수
     * @return 찾은 위치; 모두 실패하면 {@code null}
     */
    public static CompletableFuture<Location> random(Plugin plugin, Location center, double min, double max, int tries) {
        CompletableFuture<Location> result = new CompletableFuture<>();
        random(plugin, center, min, max, tries, result);
        return result;
    }

    private static void random(Plugin plugin, Location center, double min, double max, int left, CompletableFuture<Location> result) {
        if (left <= 0) {
            result.complete(null);
            return;
        }
        double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
        double distance = Math.sqrt(min * min + ThreadLocalRandom.current().nextDouble() * (max * max - min * min)); // 넓이에 고르게
        int x = (int) Math.floor(center.getX() + Math.cos(angle) * distance);
        int z = (int) Math.floor(center.getZ() + Math.sin(angle) * distance);
        World world = Objects.requireNonNull(center.getWorld());
        try {
            SnowScheduler.of(plugin).region(world, x >> 4, z >> 4).runLater(1, () -> {
                try {
                    Location at = surface(world, x, z);
                    if (at != null && world.getWorldBorder().isInside(at)) result.complete(at);
                    else random(plugin, center, min, max, left - 1, result);
                } catch (RuntimeException e) {
                    result.completeExceptionally(e);
                }
            });
        } catch (RuntimeException e) { // 플러그인이 꺼진 경우
            result.completeExceptionally(e);
        }
    }

    /** 네더처럼 천장이 있으면 천장 아래에서 찾음 */
    private static Location surface(World world, int x, int z) {
        Chunk chunk = world.getChunkAt(x >> 4, z >> 4);
        if (!chunk.isLoaded()) chunk.load();
        if (world.getEnvironment() != World.Environment.NETHER) {
            Location at = new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1, z + 0.5);
            return isSafe(at) ? at : null;
        }
        for (int y = 110; y > 32; y--) {
            Location at = new Location(world, x + 0.5, y, z + 0.5);
            if (isSafe(at)) return at;
        }
        return null;
    }

    /**
     * 글로 적은 위치를 읽습니다.
     *
     * @param text {@code 월드 x y z} 또는 {@code 월드 x y z yaw pitch}
     * @return 위치; 형식이 틀리거나 월드가 없으면 {@code null}
     */
    public static Location parse(String text) {
        String[] part = text.trim().split("\\s+");
        World world = part.length == 4 || part.length == 6 ? Bukkit.getWorld(part[0]) : null;
        if (world == null) return null;
        try {
            return new Location(world, Double.parseDouble(part[1]), Double.parseDouble(part[2]), Double.parseDouble(part[3]), part.length == 6 ? Float.parseFloat(part[4]) : 0,
                    part.length == 6 ? Float.parseFloat(part[5]) : 0);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 위치를 {@link #parse}로 읽을 수 있는 글로 적습니다.
     *
     * @param at 위치
     * @return {@code 월드 x y z yaw pitch}
     */
    public static String text(Location at) {
        return Objects.requireNonNull(at.getWorld()).getName() + " " + at.getX() + " " + at.getY() + " " + at.getZ() + " " + at.getYaw() + " " + at.getPitch();
    }
}
