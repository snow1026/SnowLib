package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.core.content.Yaml.Range;
import io.github.lumpq.snowlib.core.pack.SnowPackImpl;
import io.github.lumpq.snowlib.pack.CustomBlock;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 청크가 처음 만들어질 때 광맥을 넣음. 넣은 광석의 이름을 청크에 적어 두 번 넣지 않음 */
final class Ores implements Listener {
    private static final NamespacedKey DONE = Objects.requireNonNull(NamespacedKey.fromString("snowlib:ores"));

    record Ore(String block, Set<String> worlds, Set<Material> replace, int minY, int maxY, Range veins, Range size, Set<String> biomes, boolean existing) {}

    private record Position(UUID world, int x, int z, boolean fresh) {}

    private final ContentImpl content;
    private final SnowPackImpl pack;
    private final Set<Position> waiting = ConcurrentHashMap.newKeySet(); // 새 블록의 번호가 정해지기 전에 만들어진 청크
    final Store<Ore> store = new Store<>(Ores::parse);

    Ores(ContentImpl content, SnowPackImpl pack) {
        this.content = content;
        this.pack = pack;
    }

    private static Ore parse(String name, ConfigurationSection s) {
        Set<Material> replace = EnumSet.noneOf(Material.class);
        for (String text : s.contains("replace") ? Yaml.lines(s, "replace") : List.of("stone", "deepslate")) {
            Material material = Material.matchMaterial(text);
            if (material == null || !material.isBlock()) throw new IllegalArgumentException("알 수 없는 블록: " + text);
            replace.add(material);
        }
        List<Integer> height = s.getIntegerList("height");
        if (height.size() != 2 || height.get(0) > height.get(1)) throw new IllegalArgumentException("height는 [최소, 최대] 형식이어야 합니다.");
        Range veins = Range.of(s, "veins", 4);
        Range size = Range.of(s, "size", 5);
        if (veins.max() > 256 || size.max() > 64) throw new IllegalArgumentException("veins는 256, size는 64까지입니다.");
        return new Ore(Yaml.required(s, "block").toLowerCase(Locale.ROOT), Set.copyOf(Yaml.lines(s, "worlds")), replace, height.get(0), height.get(1), veins, size,
                Mobs.biomes(s), s.getBoolean("existing-chunks"));
    }

    @EventHandler
    public void onLoad(ChunkLoadEvent event) {
        if (store.isEmpty()) return;
        boolean fresh = event.isNewChunk();
        if (!fresh && none(event.getWorld())) return;
        // 월드를 미리 만드는 플러그인은 청크를 만들자마자 내리므로 미루지 않고 바로 넣음. 같은 청크 안만 물리 갱신 없이 바꿔 안전함
        fill(event.getChunk(), new Position(event.getWorld().getUID(), event.getChunk().getX(), event.getChunk().getZ(), fresh));
    }

    /** 이미 만들어진 청크에도 넣을 광석이 없는지 */
    private boolean none(World world) {
        boolean[] found = {false};
        store.forEach((id, ore) -> found[0] |= ore.existing() && in(ore, world));
        return !found[0];
    }

    private static boolean in(Ore ore, World world) { return ore.worlds().isEmpty() || ore.worlds().contains(world.getName()); }

    private void schedule(Position position) {
        World world = Bukkit.getWorld(position.world());
        if (world == null) return;
        SnowScheduler.of(content.plugin()).region(new Location(world, position.x() * 16 + 8, 64, position.z() * 16 + 8)).run(() -> {
            if (world.isChunkLoaded(position.x(), position.z())) fill(world.getChunkAt(position.x(), position.z()), position);
        });
    }

    /** 리소스팩을 만든 뒤, 그동안 밀린 청크에 다시 시도함 */
    void retry() {
        List<Position> all = List.copyOf(waiting);
        waiting.clear();
        all.forEach(this::schedule);
    }

    private void fill(Chunk chunk, Position position) {
        String saved = chunk.getPersistentDataContainer().getOrDefault(DONE, PersistentDataType.STRING, "");
        Set<String> done = new TreeSet<>(Arrays.asList(saved.split("\n")));
        done.remove("");
        int before = done.size();
        store.forEach((id, ore) -> {
            if (done.contains(id) || !in(ore, chunk.getWorld()) || !position.fresh() && !ore.existing()) return;
            if (generate(chunk, id, ore)) done.add(id);
            else if (pack.enabled()) waiting.add(position);
        });
        if (done.size() != before) chunk.getPersistentDataContainer().set(DONE, PersistentDataType.STRING, String.join("\n", done));
    }

    /** @return 처리했으면 true. 새 블록이 아직 준비되지 않았으면 false */
    private boolean generate(Chunk chunk, String id, Ore ore) {
        World world = chunk.getWorld();
        Material vanilla = ContentImpl.vanilla(ore.block()) ? Material.matchMaterial(ore.block()) : null;
        CustomBlock custom = vanilla == null ? new CustomBlock(ore.block()) : null;
        if (custom != null && !pack.canPlace(custom)) return false;
        // 같은 시드의 월드에서는 항상 같은 자리에 생김
        Random random = new Random(world.getSeed() ^ chunk.getX() * 341873128712L ^ chunk.getZ() * 132897987541L ^ id.hashCode());
        int low = Math.max(ore.minY(), world.getMinHeight());
        int high = Math.min(ore.maxY(), world.getMaxHeight() - 1);
        if (low > high) return true;
        Set<Block> blocks = new LinkedHashSet<>();
        for (int vein = ore.veins().pick(random); vein > 0; vein--) {
            int x = random.nextInt(16);
            int y = low + random.nextInt(high - low + 1);
            int z = random.nextInt(16);
            if (!ore.biomes().isEmpty() && !ore.biomes().contains(Mobs.biome(chunk.getBlock(x, y, z).getLocation()))) continue;
            for (int left = ore.size().pick(random); left > 0; left--) {
                Block block = chunk.getBlock(x, y, z);
                if (ore.replace().contains(block.getType())) blocks.add(block);
                // 청크 밖으로 나가면 다른 청크를 불러오게 되므로 안에서만 움직임
                switch (random.nextInt(3)) {
                    case 0 -> x = Math.clamp(x + (random.nextBoolean() ? 1 : -1), 0, 15);
                    case 1 -> y = Math.clamp(y + (random.nextBoolean() ? 1 : -1), low, high);
                    default -> z = Math.clamp(z + (random.nextBoolean() ? 1 : -1), 0, 15);
                }
            }
        }
        if (custom != null) pack.fill(blocks, custom);
        else if (vanilla != null) blocks.forEach(block -> block.setType(vanilla, false));
        return true;
    }
}
