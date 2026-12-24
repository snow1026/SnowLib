package io.github.lumpq.snowlib.core.pack;

import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.CustomBlock;
import io.github.lumpq.snowlib.pack.ItemTexture;
import io.github.lumpq.snowlib.pack.engine.AssetId;
import io.github.lumpq.snowlib.pack.engine.CustomBlockAsset;
import io.github.lumpq.snowlib.pack.engine.NoteState;
import io.github.lumpq.snowlib.pack.engine.PackInput;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockDataMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 노트블록 상태를 빌린 새 블록. 어떤 블록인지는 청크 데이터에 적어 두고, 서버가 노트블록의 상태를 다시 계산하면 되돌림.
 */
public final class CustomBlocks implements Listener {
    private static final NamespacedKey ITEM = key("custom_block");
    private static final NamespacedKey CHUNK = key("custom_blocks");

    private record ChunkKey(UUID world, int x, int z) {}

    private final Plugin plugin;
    private final SnowPackImpl pack;
    private final Map<ChunkKey, Map<Integer, String>> chunks = new ConcurrentHashMap<>();
    private final Set<Location> repairs = ConcurrentHashMap.newKeySet();

    CustomBlocks(Plugin plugin, SnowPackImpl pack) {
        this.plugin = plugin;
        this.pack = pack;
    }

    private static NamespacedKey key(String name) { return Objects.requireNonNull(NamespacedKey.fromString("snowlib:" + name)); }

    // ---- API ----
    ItemStack item(CustomBlock block, int amount) {
        AssetId id = pack.parse(block.id());
        CustomBlockAsset asset = pack.customBlock(id);
        String name = asset == null || asset.settings().name() == null ? id.path().substring(id.path().lastIndexOf('/') + 1) : asset.settings().name();
        BlockData state = state(id);
        return SnowItem.of(Material.NOTE_BLOCK).amount(amount).itemName(name)
                .texture(new ItemTexture(PackInput.blockItem(id).toString()))
                // 클라이언트가 서버 응답 전에 기본 노트블록을 그리지 않고 처음부터 새 블록을 그리게 함
                .meta(BlockDataMeta.class, meta -> {
                    if (state != null) meta.setBlockData(state);
                })
                .data(ITEM, PersistentDataType.STRING, id.toString()).build();
    }

    CustomBlock at(Block block) {
        String id = idAt(block);
        return id == null ? null : new CustomBlock(id);
    }

    boolean place(Block block, CustomBlock value) {
        if (value == null) {
            boolean custom = idAt(block) != null;
            forget(block);
            if (custom) block.setType(Material.AIR);
            return custom;
        }
        AssetId id = pack.parse(value.id());
        BlockData data = pack.customBlock(id) == null ? null : state(id);
        if (data == null) return false;
        remember(block, id.toString()); // 먼저 적어야 설치 중의 상태 변경도 막을 수 있음
        block.setBlockData(data, true);
        repairLater(block);
        return true;
    }

    // ---- 설치와 파괴 ----
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        forget(block); // 다른 플러그인이 블록만 지웠을 때 남은 기록이 새 블록에 적용되지 않게 함
        ItemStack item = event.getItemInHand();
        if (item.getType() != Material.NOTE_BLOCK || !item.hasItemMeta()) return;
        String id = Objects.requireNonNull(item.getItemMeta()).getPersistentDataContainer().get(ITEM, PersistentDataType.STRING);
        BlockData data = id == null ? null : state(pack.parse(id));
        if (data == null) return;
        remember(block, id);
        block.setBlockData(data, false);
        repairLater(block);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        String id = idAt(event.getBlock());
        if (id == null) return;
        boolean drops = event.isDropItems() && event.getPlayer().getGameMode() != GameMode.CREATIVE;
        event.setDropItems(false);
        forget(event.getBlock());
        if (drops) drop(event.getBlock(), id);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) { explode(event.blockList(), event.getYield(), event.getExplosionResult()); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) { explode(event.blockList(), event.getYield(), event.getExplosionResult()); }

    /** 돌풍구처럼 블록을 부수지 않는 폭발도 같은 이벤트를 보냄 */
    private void explode(List<Block> blocks, float yield, ExplosionResult result) {
        if (result != ExplosionResult.DESTROY && result != ExplosionResult.DESTROY_WITH_DECAY) return;
        for (Iterator<Block> iterator = blocks.iterator(); iterator.hasNext(); ) {
            Block block = iterator.next();
            String id = idAt(block);
            if (id == null) continue;
            iterator.remove(); // 그대로 두면 노트블록이 드롭됨
            forget(block);
            block.setType(Material.AIR);
            if (ThreadLocalRandom.current().nextFloat() < yield) drop(block, id);
        }
    }

    private void drop(Block block, String id) {
        CustomBlockAsset asset = pack.customBlock(pack.parse(id));
        String material = asset == null ? null : asset.settings().drop();
        int amount = asset == null ? 1 : asset.settings().amount();
        if (amount < 1 || "".equals(material)) return;
        Material found = material == null ? null : Material.matchMaterial(material);
        if (material != null && found == null) plugin.getLogger().warning("새 블록 '" + id + "'의 drop을 찾을 수 없습니다: " + material);
        ItemStack item = found == null ? item(new CustomBlock(id), amount) : new ItemStack(found, amount);
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), item);
    }

    // ---- 노트블록 기능 막기 ----
    /** 우클릭으로 음을 바꾸지 못하게 하고, 들고 있는 블록은 평소처럼 설치되게 함 */
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || event.getPlayer().isSneaking()) return;
        if (event.useInteractedBlock() == Event.Result.DENY || idAt(block) == null) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        if (event.useItemInHand() != Event.Result.DENY) event.setUseItemInHand(Event.Result.ALLOW);
    }

    @EventHandler(ignoreCancelled = true)
    public void onNote(NotePlayEvent event) {
        if (idAt(event.getBlock()) != null) event.setCancelled(true);
    }

    /** 레드스톤 신호로 상태가 바뀌는 것을 막음. 위아래 블록 때문에 바뀐 악기는 다음 틱에 되돌림 */
    @EventHandler(ignoreCancelled = true)
    public void onPhysics(BlockPhysicsEvent event) {
        if (idAt(event.getBlock()) == null) return;
        event.setCancelled(true);
        repairLater(event.getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> idAt(block) != null)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> idAt(block) != null)) event.setCancelled(true);
    }

    private void repairLater(Block block) {
        Location location = block.getLocation();
        if (!repairs.add(location)) return;
        SnowScheduler.of(plugin).region(location).runLater(1, () -> {
            repairs.remove(location);
            String id = idAt(block);
            BlockData expected = id == null ? null : state(pack.parse(id));
            if (expected != null && !block.getBlockData().equals(expected)) block.setBlockData(expected, false);
        });
    }

    private BlockData state(AssetId id) {
        Integer index = pack.blockState(id);
        return index == null ? null : Bukkit.createBlockData(NoteState.of(index).blockData());
    }

    // ---- 기록 ----
    private String idAt(Block block) {
        if (block.getType() != Material.NOTE_BLOCK) return null;
        return stored(block).get(position(block));
    }

    private void remember(Block block, String id) {
        stored(block).put(position(block), id);
        save(block);
    }

    private void forget(Block block) {
        if (stored(block).remove(position(block)) != null) save(block);
    }

    private Map<Integer, String> stored(Block block) {
        ChunkKey key = new ChunkKey(block.getWorld().getUID(), block.getX() >> 4, block.getZ() >> 4);
        Map<Integer, String> known = chunks.get(key);
        return known != null ? known : chunks.computeIfAbsent(key, k -> read(block.getChunk().getPersistentDataContainer()));
    }

    /** 한 줄에 하나씩: 위치 ID */
    private static Map<Integer, String> read(PersistentDataContainer data) {
        Map<Integer, String> result = new ConcurrentHashMap<>();
        String text = data.get(CHUNK, PersistentDataType.STRING);
        if (text != null) {
            for (String line : text.split("\n")) {
                int space = line.indexOf(' ');
                if (space > 0) result.put(Integer.parseInt(line.substring(0, space)), line.substring(space + 1));
            }
        }
        return result;
    }

    private void save(Block block) {
        Map<Integer, String> blocks = stored(block);
        PersistentDataContainer data = block.getChunk().getPersistentDataContainer();
        if (blocks.isEmpty()) {
            data.remove(CHUNK);
            return;
        }
        StringBuilder text = new StringBuilder();
        blocks.forEach((position, id) -> text.append(position).append(' ').append(id).append('\n'));
        data.set(CHUNK, PersistentDataType.STRING, text.toString());
    }

    private static int position(Block block) {
        return (block.getY() + 2048) << 8 | (block.getX() & 15) << 4 | block.getZ() & 15;
    }

    /** 번호가 바뀌었거나 플러그인이 꺼진 동안 달라진 상태를 되돌림 */
    @EventHandler
    public void onLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        if (!chunk.getPersistentDataContainer().has(CHUNK, PersistentDataType.STRING)) return;
        for (int position : read(chunk.getPersistentDataContainer()).keySet()) {
            repairLater(chunk.getBlock(position >> 4 & 15, (position >> 8) - 2048, position & 15));
        }
    }

    @EventHandler
    public void onUnload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        chunks.remove(new ChunkKey(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ()));
    }
}
