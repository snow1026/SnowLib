package io.github.lumpq.snowlib.world;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/**
 * 많은 블록을 서버가 멈추지 않게 여러 틱에 나누어 바꾸고, 되돌릴 수 있게 기억합니다.
 *
 * <pre>{@code
 * BlockEdit.of(plugin)
 *         .fill(arena, Material.STONE_BRICKS)
 *         .sphere(center, 6, Material.AIR, false)
 *         .perTick(2000)
 *         .run()
 *         .thenAccept(undo -> scheduler.global().after(Duration.ofMinutes(5), undo::run)); // 5분 뒤 복구
 * }</pre>
 *
 * <p>같은 블록을 여러 번 바꾸면 마지막 것만 적용합니다. 되돌리면 상자의 내용과 표지판의 글도 돌아옵니다.
 */
public final class BlockEdit {
    private record Position(World world, int x, int y, int z) {}

    /** @param state 상자의 내용이나 표지판의 글이 있는 블록; 없으면 null */
    private record Change(BlockData data, BlockState state) {}

    private static final Map<Material, Boolean> TILES = new java.util.concurrent.ConcurrentHashMap<>();

    private final Plugin plugin;

    private final Map<Position, Change> changes = new LinkedHashMap<>();
    private Predicate<Block> filter = block -> true;
    private int perTick = 1000;
    private boolean physics;

    private BlockEdit(Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 빈 작업을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @return 새 작업
     */
    public static BlockEdit of(Plugin plugin) { return new BlockEdit(plugin); }

    // ---- 바꿀 것 ----
    /**
     * 블록 하나를 바꿉니다.
     *
     * @param at 위치
     * @param data 새 블록
     * @return 이 작업
     */
    public BlockEdit set(Location at, BlockData data) { return set(Objects.requireNonNull(at.getWorld()), at.getBlockX(), at.getBlockY(), at.getBlockZ(), data); }

    /**
     * 블록 하나를 바꿉니다.
     *
     * @param at 위치
     * @param material 새 블록
     * @return 이 작업
     */
    public BlockEdit set(Location at, Material material) { return set(at, material.createBlockData()); }

    /**
     * 상자의 내용, 표지판의 글까지 있는 블록을 놓습니다.
     *
     * @param at 위치
     * @param state 놓을 블록; 원래 위치와 관계없이 {@code at}에 놓임
     * @return 이 작업
     */
    public BlockEdit set(Location at, BlockState state) {
        World world = Objects.requireNonNull(at.getWorld());
        if (at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()) {
            changes.put(new Position(world, at.getBlockX(), at.getBlockY(), at.getBlockZ()), new Change(state.getBlockData(), state instanceof TileState ? state : null));
        }
        return this;
    }

    private BlockEdit set(World world, int x, int y, int z, BlockData data) {
        if (y >= world.getMinHeight() && y < world.getMaxHeight()) changes.put(new Position(world, x, y, z), new Change(data, null));
        return this;
    }

    /**
     * 네모난 공간을 채웁니다.
     *
     * @param box 공간
     * @param material 새 블록
     * @return 이 작업
     */
    public BlockEdit fill(Box box, Material material) {
        BlockData data = material.createBlockData();
        for (int y = box.minY(); y <= box.maxY(); y++) for (int z = box.minZ(); z <= box.maxZ(); z++) for (int x = box.minX(); x <= box.maxX(); x++) set(box.world(), x, y, z, data);
        return this;
    }

    /**
     * 네모난 공간의 겉면만 채웁니다.
     *
     * @param box 공간
     * @param material 새 블록
     * @param lids 바닥과 천장도 채울지 여부
     * @return 이 작업
     */
    public BlockEdit walls(Box box, Material material, boolean lids) {
        BlockData data = material.createBlockData();
        for (int y = box.minY(); y <= box.maxY(); y++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    if (x == box.minX() || x == box.maxX() || z == box.minZ() || z == box.maxZ() || lids && (y == box.minY() || y == box.maxY())) set(box.world(), x, y, z, data);
                }
            }
        }
        return this;
    }

    /**
     * 구를 만듭니다.
     *
     * @param center 중심
     * @param radius 반지름
     * @param material 새 블록
     * @param hollow 겉면만 만들지 여부
     * @return 이 작업
     */
    public BlockEdit sphere(Location center, double radius, Material material, boolean hollow) {
        BlockData data = material.createBlockData();
        World world = Objects.requireNonNull(center.getWorld());
        int reach = (int) Math.ceil(radius);
        for (int y = -reach; y <= reach; y++) {
            for (int z = -reach; z <= reach; z++) {
                for (int x = -reach; x <= reach; x++) {
                    double distance = Math.sqrt(x * x + y * y + z * z);
                    if (distance <= radius + 0.3 && (!hollow || distance > radius - 0.7)) set(world, center.getBlockX() + x, center.getBlockY() + y, center.getBlockZ() + z, data);
                }
            }
        }
        return this;
    }

    /**
     * 위로 선 원기둥을 만듭니다.
     *
     * @param base 바닥의 중심
     * @param radius 반지름
     * @param height 높이
     * @param material 새 블록
     * @return 이 작업
     */
    public BlockEdit cylinder(Location base, double radius, int height, Material material) {
        BlockData data = material.createBlockData();
        World world = Objects.requireNonNull(base.getWorld());
        int reach = (int) Math.ceil(radius);
        for (int y = 0; y < height; y++) {
            for (int z = -reach; z <= reach; z++) {
                for (int x = -reach; x <= reach; x++) if (Math.sqrt(x * x + z * z) <= radius + 0.3) set(world, base.getBlockX() + x, base.getBlockY() + y, base.getBlockZ() + z, data);
            }
        }
        return this;
    }

    // ---- 설정 ----
    /**
     * 조건에 맞는 원래 블록만 바꿉니다. 공기만 채우거나 특정 블록만 바꿀 때 씁니다.
     *
     * @param condition 바꾸기 직전의 블록을 받을 조건
     * @return 이 작업
     */
    public BlockEdit where(Predicate<Block> condition) {
        filter = condition;
        return this;
    }

    /**
     * 한 틱에 바꿀 최대 개수를 정합니다. 기본값은 1000입니다.
     *
     * @param blocks 1 이상의 개수
     * @return 이 작업
     */
    public BlockEdit perTick(int blocks) {
        perTick = Math.max(1, blocks);
        return this;
    }

    /**
     * 물이 흐르거나 모래가 떨어지는 등의 주변 반응을 일으킵니다.
     *
     * @return 이 작업
     */
    public BlockEdit physics() {
        physics = true;
        return this;
    }

    /** {@return 바꿀 블록 수} */
    public int size() { return changes.size(); }

    // ---- 실행 ----
    /**
     * 바꾸기 시작합니다. 필요한 청크는 저절로 불러옵니다.
     *
     * @return 모두 바꾸면 완료되는 작업. 결과의 {@code run()}으로 원래대로 되돌림
     */
    public CompletableFuture<BlockEdit> run() {
        // 같은 청크끼리 모아서 청크를 번갈아 불러오지 않게 함
        Map<Long, List<Map.Entry<Position, Change>>> chunks = new LinkedHashMap<>();
        changes.entrySet().forEach(entry -> chunks.computeIfAbsent((long) (entry.getKey().x() >> 4) << 32 ^ (entry.getKey().z() >> 4) & 0xffffffffL ^ (long) entry.getKey().world().hashCode() << 48,
                key -> new ArrayList<>()).add(entry));
        List<List<Map.Entry<Position, Change>>> batches = new ArrayList<>();
        for (List<Map.Entry<Position, Change>> chunk : chunks.values()) {
            for (int from = 0; from < chunk.size(); from += perTick) batches.add(chunk.subList(from, Math.min(chunk.size(), from + perTick)));
        }
        CompletableFuture<BlockEdit> done = new CompletableFuture<>();
        BlockEdit undo = new BlockEdit(plugin).perTick(perTick);
        next(batches, 0, undo, done);
        return done;
    }

    private void next(List<List<Map.Entry<Position, Change>>> batches, int index, BlockEdit undo, CompletableFuture<BlockEdit> done) {
        if (index >= batches.size()) {
            done.complete(undo);
            return;
        }
        Position first = batches.get(index).getFirst().getKey();
        try {
            SnowScheduler.of(plugin).region(first.world(), first.x() >> 4, first.z() >> 4).runLater(1, () -> {
                try {
                    int used = 0;
                    int at = index;
                    // 작은 묶음은 같은 틱에 이어서 처리. Folia는 다른 청크를 만질 수 없으므로 같은 청크일 때만
                    for (; at < batches.size(); at++) {
                        List<Map.Entry<Position, Change>> batch = batches.get(at);
                        Position position = batch.getFirst().getKey();
                        if (used > 0 && (used + batch.size() > perTick || !SnowScheduler.of(plugin).isOwned(new Location(position.world(), position.x(), position.y(), position.z())))) break;
                        for (Map.Entry<Position, Change> entry : batch) change(entry, undo);
                        used += batch.size();
                    }
                    next(batches, at, undo, done);
                } catch (RuntimeException e) {
                    done.completeExceptionally(e);
                }
            });
        } catch (RuntimeException e) { // 플러그인이 꺼진 경우
            done.completeExceptionally(e);
        }
    }

    private void change(Map.Entry<Position, Change> entry, BlockEdit undo) {
        Position at = entry.getKey();
        Block block = at.world().getBlockAt(at.x(), at.y(), at.z());
        if (!filter.test(block)) return;
        BlockData old = block.getBlockData();
        Change next = entry.getValue();
        if (next.state() == null && old.equals(next.data())) return;
        // 상자나 표지판이 될 수 있는 재료인지 기억해, 돌 같은 블록에서 느린 getState를 되풀이하지 않음
        BlockState before = TILES.getOrDefault(old.getMaterial(), true) ? block.getState() : null;
        if (before != null) TILES.put(old.getMaterial(), before instanceof TileState);
        undo.changes.put(at, new Change(old, before instanceof TileState ? before : null));
        if (before instanceof Chest chest) chest.getBlockInventory().clear(); // 큰 상자의 다른 쪽은 건드리지 않음
        else if (before instanceof BlockInventoryHolder holder) holder.getInventory().clear(); // 바뀌면서 내용물이 쏟아지지 않게 함. before는 복사본이라 그대로 남음
        block.setBlockData(next.data(), physics);
        if (next.state() == null) return;
        BlockState placed = next.state().copy(block.getLocation());
        placed.setBlockData(next.data());
        placed.update(true, physics);
    }
}
