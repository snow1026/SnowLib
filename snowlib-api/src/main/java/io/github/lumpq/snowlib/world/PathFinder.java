package io.github.lumpq.snowlib.world;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.function.Predicate;

/**
 * 걸어서 갈 수 있는 길을 찾습니다. 길 안내 파티클이나 호위 대상의 이동에 씁니다.
 *
 * <pre>{@code
 * List<Location> path = PathFinder.find(player.getLocation(), quest, 4000);
 * if (!path.isEmpty()) Brush.dust("#ffe066", 1).points(path);
 * }</pre>
 *
 * <p>한 칸 오르기와 {@link #drop(int)}만큼의 내려가기를 알고, 문은 열려 있을 때만 지납니다. 블록을 읽으므로 그 지역의 서버 스레드에서 부르세요.
 */
public final class PathFinder {
    private record Node(int x, int y, int z) {}

    private record Open(Node node, double score) {}

    private int max = 4000;
    private int drop = 3;
    private Predicate<Block> allowed = block -> true;

    private PathFinder() {}

    /**
     * 기본 설정으로 길을 찾습니다.
     *
     * @param from 시작
     * @param to 도착
     * @param max 살펴볼 최대 칸 수. 클수록 멀리 찾지만 느림
     * @return 시작부터 도착까지 블록 가운데의 위치; 길이 없으면 빈 목록
     */
    public static List<Location> find(Location from, Location to, int max) { return create().limit(max).search(from, to); }

    /**
     * 설정을 바꿀 수 있는 새 길 찾기를 만듭니다.
     *
     * @return 새 길 찾기
     */
    public static PathFinder create() { return new PathFinder(); }

    /**
     * 살펴볼 칸 수를 정합니다. 기본값은 4000입니다.
     *
     * @param nodes 최대 칸 수
     * @return 이 길 찾기
     */
    public PathFinder limit(int nodes) {
        max = nodes;
        return this;
    }

    /**
     * 한 번에 내려갈 수 있는 높이를 정합니다. 기본값은 3입니다.
     *
     * @param blocks 높이
     * @return 이 길 찾기
     */
    public PathFinder drop(int blocks) {
        drop = blocks;
        return this;
    }

    /**
     * 밟을 수 있는 바닥을 제한합니다.
     *
     * @param floor 바닥 블록의 조건
     * @return 이 길 찾기
     */
    public PathFinder avoid(Predicate<Block> floor) {
        allowed = floor.negate();
        return this;
    }

    /**
     * 길을 찾습니다.
     *
     * @param from 시작
     * @param to 도착
     * @return 시작부터 도착까지 블록 가운데의 위치; 길이 없으면 빈 목록
     */
    public List<Location> search(Location from, Location to) {
        World world = Objects.requireNonNull(from.getWorld());
        if (!world.equals(to.getWorld())) return List.of();
        Node start = stand(world, new Node(from.getBlockX(), from.getBlockY(), from.getBlockZ()));
        Node goal = stand(world, new Node(to.getBlockX(), to.getBlockY(), to.getBlockZ()));
        if (start == null || goal == null) return List.of();
        Map<Node, Node> came = new HashMap<>();
        Map<Node, Double> cost = new HashMap<>(Map.of(start, 0.0));
        PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.score(), b.score()));
        open.add(new Open(start, guess(start, goal)));
        java.util.Set<Node> closed = new java.util.HashSet<>();
        while (!open.isEmpty() && closed.size() < max) {
            Node node = open.poll().node();
            if (!closed.add(node)) continue;
            if (node.equals(goal)) return trace(world, came, goal, from);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    // 모서리를 뚫고 지나가지 않게 대각선은 양옆이 비어 있어야 함
                    if (dx != 0 && dz != 0 && (!free(world, node.x() + dx, node.y(), node.z()) || !free(world, node.x(), node.y(), node.z() + dz))) continue;
                    Node next = step(world, node, dx, dz);
                    if (next == null || closed.contains(next)) continue;
                    double total = cost.get(node) + Math.sqrt(dx * dx + dz * dz) + Math.abs(next.y() - node.y()) * 0.6;
                    if (total >= cost.getOrDefault(next, Double.MAX_VALUE)) continue;
                    cost.put(next, total);
                    came.put(next, node);
                    open.add(new Open(next, total + guess(next, goal)));
                }
            }
        }
        return List.of();
    }

    private static double guess(Node a, Node b) {
        double dx = a.x() - b.x();
        double dz = a.z() - b.z();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static List<Location> trace(World world, Map<Node, Node> came, Node goal, Location from) {
        List<Location> path = new ArrayList<>();
        for (Node node = goal; node != null; node = came.get(node)) path.add(new Location(world, node.x() + 0.5, node.y(), node.z() + 0.5, from.getYaw(), 0));
        Collections.reverse(path);
        return path;
    }

    /** 옆 칸으로 걷거나, 한 칸 오르거나, 내려감 */
    private Node step(World world, Node node, int dx, int dz) {
        int x = node.x() + dx;
        int z = node.z() + dz;
        if (free(world, x, node.y(), z)) {
            for (int y = node.y(); y >= node.y() - drop; y--) {
                if (floor(world, x, y, z)) return new Node(x, y, z);
                if (!world.getBlockAt(x, y - 1, z).isPassable()) return null;
            }
            return null;
        }
        boolean head = world.getBlockAt(node.x(), node.y() + 2, node.z()).isPassable();
        return head && dx * dz == 0 && free(world, x, node.y() + 1, z) && floor(world, x, node.y() + 1, z) ? new Node(x, node.y() + 1, z) : null;
    }

    private static boolean free(World world, int x, int y, int z) { return passable(world.getBlockAt(x, y, z)) && passable(world.getBlockAt(x, y + 1, z)); }

    private static boolean passable(Block block) { return block.isPassable() && !block.isLiquid(); }

    private boolean floor(World world, int x, int y, int z) {
        Block block = world.getBlockAt(x, y - 1, z);
        return !block.isPassable() && block.getBoundingBox().getHeight() <= 1 && allowed.test(block);
    }

    /** 공중이거나 블록에 낀 위치를 가까운 바닥으로 맞춤 */
    private Node stand(World world, Node node) {
        for (int dy : new int[] {0, 1, -1, -2, -3}) if (free(world, node.x(), node.y() + dy, node.z()) && floor(world, node.x(), node.y() + dy, node.z())) return new Node(node.x(), node.y() + dy, node.z());
        return null;
    }
}
