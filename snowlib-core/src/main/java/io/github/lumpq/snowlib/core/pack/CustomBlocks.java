package io.github.lumpq.snowlib.core.pack;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.Digging;
import io.github.lumpq.snowlib.core.content.FurnitureWorld;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.CustomBlock;
import io.github.lumpq.snowlib.pack.CustomBlockBreakEvent;
import io.github.lumpq.snowlib.pack.CustomBlockInteractEvent;
import io.github.lumpq.snowlib.pack.CustomBlockPlaceEvent;
import io.github.lumpq.snowlib.pack.ItemTexture;
import io.github.lumpq.snowlib.pack.engine.AssetId;
import io.github.lumpq.snowlib.pack.engine.CustomBlockAsset;
import io.github.lumpq.snowlib.pack.engine.NoteState;
import io.github.lumpq.snowlib.pack.engine.PackInput;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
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
    public static final NamespacedKey ITEM = key("custom_block");
    private static final NamespacedKey CHUNK = key("custom_blocks");

    private static final String LIGHT = "#light"; // 새 블록이 밝히려고 놓은 빛 블록의 기록. 블록 ID에는 #을 쓸 수 없음
    private static final BlockFace[] SIDES = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    private record ChunkKey(UUID world, int x, int z) {}

    private final Plugin plugin;
    private final SnowPackImpl pack;
    private final Map<ChunkKey, Map<Integer, String>> chunks = new ConcurrentHashMap<>();
    private final Set<Location> repairs = ConcurrentHashMap.newKeySet();
    /** 드롭을 정한 뒤 실제로 부서질 때까지 이벤트를 짝지어 둠 */
    private final Map<BlockBreakEvent, CustomBlockBreakEvent> breaking = Collections.synchronizedMap(new IdentityHashMap<>());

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
            if (custom) {
                block.setType(Material.AIR);
                relight(block);
            }
            return custom;
        }
        AssetId id = pack.parse(value.id());
        BlockData data = pack.customBlock(id) == null ? null : state(id);
        if (data == null) return false;
        remember(block, id.toString()); // 먼저 적어야 설치 중의 상태 변경도 막을 수 있음
        block.setBlockData(data, true);
        relight(block);
        repairLater(block);
        return true;
    }

    /** 월드 생성용. 청크 데이터를 한 번만 저장함 */
    void fill(Collection<Block> blocks, CustomBlock value) {
        AssetId id = pack.parse(value.id());
        BlockData data = pack.customBlock(id) == null ? null : state(id);
        if (data == null || blocks.isEmpty()) return;
        Block first = blocks.iterator().next();
        for (Block block : blocks) {
            stored(first).put(position(block), id.toString());
            block.setBlockData(data, false);
        }
        save(first);
        if (Objects.requireNonNull(pack.customBlock(id)).settings().light() > 0) blocks.forEach(this::relight);
    }

    // ---- 설치와 파괴 ----
    private static String idOf(ItemStack item) {
        return item.getType() == Material.NOTE_BLOCK ? SnowItem.get(item, ITEM, PersistentDataType.STRING) : null;
    }

    /** 다른 플러그인이 취소할 수 있게 MONITOR 전에 알림 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void beforePlace(BlockPlaceEvent event) {
        String id = idOf(event.getItemInHand());
        if (id == null) return;
        CustomBlockPlaceEvent custom = new CustomBlockPlaceEvent(event.getBlockPlaced(), event.getPlayer(), new CustomBlock(id));
        Bukkit.getPluginManager().callEvent(custom);
        if (custom.isCancelled()) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (block.getType() != Material.LIGHT) forget(block); // 다른 플러그인이 블록만 지웠을 때 남은 기록이 새 블록에 적용되지 않게 함
        String id = idOf(event.getItemInHand());
        BlockData data = id == null ? null : state(pack.parse(id));
        if (data == null) return;
        remember(block, id);
        block.setBlockData(data, false);
        relight(block);
        repairLater(block);
        run(event.getPlayer(), id, "place");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void beforeBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        String id = idAt(block);
        if (id == null) return;
        Player player = event.getPlayer();
        CustomBlockAsset asset = pack.customBlock(pack.parse(id));
        boolean harvested = player.getGameMode() != GameMode.CREATIVE
                && (asset == null || Digging.harvests(asset.settings(), player.getInventory().getItemInMainHand().getType()));
        ItemStack tool = player.getInventory().getItemInMainHand();
        CustomBlockBreakEvent custom = new CustomBlockBreakEvent(block, player, new CustomBlock(id), harvested ? drops(id, player, tool) : new ArrayList<>());
        Bukkit.getPluginManager().callEvent(custom);
        if (custom.isCancelled()) {
            event.setCancelled(true);
            return;
        }
        breaking.put(event, custom);
        if (harvested && asset != null) event.setExpToDrop(SnowImpl.get().content().lootExperience(asset.settings().drop(), tool));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent event) {
        Digging.apply(event.getPlayer(), null);
        CustomBlockBreakEvent custom = breaking.remove(event);
        if (custom == null || event.isCancelled()) return;
        Block block = event.getBlock();
        boolean drops = event.isDropItems();
        event.setDropItems(false);
        forget(block);
        relight(block);
        if (drops) custom.getDrops().forEach(item -> drop(block, item));
        run(event.getPlayer(), custom.getCustomBlock().id(), "break");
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
            relight(block);
            if (ThreadLocalRandom.current().nextFloat() < yield) drops(id, null, null).forEach(item -> drop(block, item));
        }
    }

    private List<ItemStack> drops(String id, Player player, ItemStack tool) {
        CustomBlockAsset asset = pack.customBlock(pack.parse(id));
        String drop = asset == null ? null : asset.settings().drop();
        int amount = asset == null ? 1 : asset.settings().amount();
        List<ItemStack> result = new ArrayList<>(); // 이벤트에서 바꿀 수 있어야 함
        if (amount < 1 || "".equals(drop)) return result;
        List<ItemStack> found = drop == null ? null : SnowImpl.get().content().drops(drop, amount, player, tool);
        if (drop != null && found == null) plugin.getLogger().warning("새 블록 '" + id + "'의 drop을 찾을 수 없습니다: " + drop);
        if (found == null) result.add(item(new CustomBlock(id), amount));
        else result.addAll(found);
        return result;
    }

    private static void drop(Block block, ItemStack item) {
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), item);
    }

    /** @return 실행할 액션이 있었는지 */
    private boolean run(Player player, String id, String trigger) {
        CustomBlockAsset asset = pack.customBlock(pack.parse(id));
        List<String> lines = asset == null ? List.of() : asset.settings().actions().getOrDefault(trigger, List.of());
        SnowRegistry.actions().run(lines, new ActionContext(player, pack.blockOwner(pack.parse(id)), null));
        return !lines.isEmpty();
    }

    // ---- 캐는 속도 ----
    /** 서버는 BlockDamageEvent를 부르기 전에 첫 진행도를 계산하므로 그보다 먼저 오는 클릭에서 바꿈 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onStartDigging(PlayerInteractEvent event) {
        if (event.getAction() != Action.LEFT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        String id = idAt(event.getClickedBlock());
        CustomBlockAsset asset = id == null ? null : pack.customBlock(pack.parse(id));
        Digging.apply(event.getPlayer(), asset == null ? null : asset.settings());
    }

    @EventHandler
    public void onStopDigging(BlockDamageAbortEvent event) { Digging.apply(event.getPlayer(), null); }

    /** 캐던 중에 나가거나 서버가 꺼지면 속성이 플레이어 데이터에 저장될 수 있음 */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) { Digging.apply(event.getPlayer(), null); }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { Digging.apply(event.getPlayer(), null); }

    // ---- 빛 ----
    /** 새 블록과 그 둘레의 빈칸에 빛 블록을 놓거나 치움 */
    private void relight(Block center) {
        light(center);
        for (BlockFace side : SIDES) light(center.getRelative(side));
    }

    private void light(Block block) {
        if (!loaded(block)) return;
        boolean ours = LIGHT.equals(stored(block).get(position(block)));
        boolean empty = block.getType().isAir();
        if (!ours && !empty) return;
        int level = 0;
        for (BlockFace side : SIDES) {
            Block neighbor = block.getRelative(side);
            String id = loaded(neighbor) ? idAt(neighbor) : null;
            CustomBlockAsset asset = id == null ? null : pack.customBlock(pack.parse(id));
            if (asset != null) level = Math.max(level, asset.settings().light());
        }
        boolean placed = ours && block.getType() == Material.LIGHT;
        if (level > 0 && (empty || placed)) {
            if (!ours) remember(block, LIGHT);
            FurnitureWorld.light(block, level);
        } else if (ours) {
            forget(block);
            if (placed) block.setType(Material.AIR, false);
        }
    }

    /** 청크 경계에서 옆 청크를 억지로 불러오지 않게 함 */
    private static boolean loaded(Block block) {
        return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4) && block.getY() >= block.getWorld().getMinHeight()
                && block.getY() < block.getWorld().getMaxHeight();
    }

    // ---- 노트블록 기능 막기 ----
    /** 우클릭으로 음을 바꾸지 못하게 하고, 들고 있는 블록은 평소처럼 설치되게 함 */
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || event.useInteractedBlock() == Event.Result.DENY) return;
        Player player = event.getPlayer();
        String id = idAt(block);
        // 웅크리고 무언가를 들면 바닐라도 블록을 건드리지 않음. 빈손이면 음이 바뀌므로 막아야 함
        if (id == null || player.isSneaking() && !(empty(player, EquipmentSlot.HAND) && empty(player, EquipmentSlot.OFF_HAND))) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        EquipmentSlot hand = event.getHand() == null ? EquipmentSlot.HAND : event.getHand();
        CustomBlockInteractEvent custom = new CustomBlockInteractEvent(block, player, new CustomBlock(id), hand);
        Bukkit.getPluginManager().callEvent(custom);
        CustomBlockAsset asset = pack.customBlock(pack.parse(id));
        boolean used = custom.isCancelled() || asset != null && asset.settings().actions().containsKey("right-click");
        if (!custom.isCancelled() && hand == EquipmentSlot.HAND) run(player, id, "right-click");
        if (used) event.setUseItemInHand(Event.Result.DENY);
        else if (event.useItemInHand() != Event.Result.DENY) event.setUseItemInHand(Event.Result.ALLOW);
    }

    private static boolean empty(Player player, EquipmentSlot slot) {
        ItemStack item = player.getInventory().getItem(slot);
        return item == null || item.getType().isAir();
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
            CustomBlockAsset asset = id == null ? null : pack.customBlock(pack.parse(id));
            if (asset != null && asset.settings().light() > 0) relight(block); // 옆 블록이 바뀌어 빈칸이 생겼을 수 있음
        });
    }

    private BlockData state(AssetId id) {
        Integer index = pack.blockState(id);
        return index == null ? null : Bukkit.createBlockData(NoteState.of(index).blockData());
    }

    // ---- 기록 ----
    private String idAt(Block block) {
        if (block.getType() != Material.NOTE_BLOCK) return null;
        String id = stored(block).get(position(block));
        return LIGHT.equals(id) ? null : id; // 빛 블록 자리에 보통 노트블록을 놓은 경우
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
