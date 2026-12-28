package io.github.lumpq.snowlib.world;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 저장해 두고 어디에나 붙일 수 있는 건물입니다. 상자의 내용과 표지판의 글까지 담고, 돌리거나 뒤집거나 되돌릴 수 있습니다.
 *
 * <pre>{@code
 * Blueprint tower = Blueprint.capture(Box.of(first, second), false);
 * tower.save("tower");                                    // plugins/SnowLibrary/structures/tower.nbt
 *
 * Blueprint.named("tower").paste(plugin).rotate(90).perTick(500).at(location)
 *         .thenAccept(placed -> placed.marker("chest").getBlock().setType(Material.CHEST));
 * }</pre>
 *
 * <p>첫 줄에 {@code @이름}을 적은 표지판은 위치를 표시하는 표식입니다. 붙일 때 사라지고 {@link Placed#markers(String)}로 위치와 방향을
 * 알 수 있습니다. 둘째 줄의 글은 {@link Marker#value()}가 됩니다. 구조물 블록으로 만든 바닐라의 {@code .nbt}도 읽을 수 있습니다.
 */
@SuppressWarnings("unused")
public final class Blueprint {
    /**
     * 구조물 안의 표식입니다.
     *
     * @param name 표지판의 첫 줄에서 {@code @}를 뺀 이름
     * @param value 둘째 줄의 글; 없으면 빈 글
     * @param x 구조물 안의 x
     * @param y 구조물 안의 y
     * @param z 구조물 안의 z
     * @param facing 표지판의 앞이 보는 방향
     */
    public record Marker(String name, String value, int x, int y, int z, BlockFace facing) {}

    private final Structure structure;
    private final int width;
    private final int height;
    private final int length;
    private List<BlockState> blocks;
    private List<Marker> markers;

    private Blueprint(Structure structure) {
        this.structure = structure;
        BlockVector size = structure.getSize();
        width = size.getBlockX();
        height = size.getBlockY();
        length = size.getBlockZ();
    }

    /**
     * 월드의 범위를 담습니다. 그 범위를 소유한 스레드에서 부르세요.
     *
     * @param box 범위
     * @param entities 액자, 갑옷 거치대 같은 엔티티도 담을지 여부
     * @return 구조물
     */
    public static Blueprint capture(Box box, boolean entities) {
        Structure structure = Bukkit.getStructureManager().createStructure();
        structure.fill(new Location(box.world(), box.minX(), box.minY(), box.minZ()), new BlockVector(box.maxX() - box.minX() + 1, box.maxY() - box.minY() + 1, box.maxZ() - box.minZ() + 1), entities);
        return new Blueprint(structure);
    }

    /**
     * 이름으로 저장한 구조물을 읽습니다. {@code /snowlib blueprint save}로 저장한 것도 읽을 수 있습니다.
     *
     * @param name 이름; 폴더는 {@code /}로 나눔
     * @return 구조물
     * @throws IllegalArgumentException 파일이 없거나 읽을 수 없는 경우
     */
    public static Blueprint named(String name) { return load(SnowProvider.get().content().structureFile(name)); }

    /**
     * 파일에서 읽습니다.
     *
     * @param file {@code .nbt} 파일
     * @return 구조물
     * @throws IllegalArgumentException 파일이 없거나 읽을 수 없는 경우
     */
    public static Blueprint load(File file) {
        if (!file.isFile()) throw new IllegalArgumentException("구조물 파일이 없습니다: " + file);
        try {
            return new Blueprint(Bukkit.getStructureManager().loadStructure(file));
        } catch (IOException e) {
            throw new IllegalArgumentException("구조물을 읽을 수 없습니다: " + file + " (" + e.getMessage() + ")", e);
        }
    }

    /**
     * 플러그인 JAR에 넣은 구조물을 읽습니다.
     *
     * @param plugin 플러그인
     * @param path JAR 안의 경로; 예: {@code structures/tower.nbt}
     * @return 구조물
     * @throws IllegalArgumentException 파일이 없거나 읽을 수 없는 경우
     */
    public static Blueprint resource(Plugin plugin, String path) {
        try (InputStream stream = plugin.getResource(path)) {
            if (stream == null) throw new IllegalArgumentException(plugin.getName() + " JAR에 구조물이 없습니다: " + path);
            return new Blueprint(Bukkit.getStructureManager().loadStructure(stream));
        } catch (IOException e) {
            throw new IllegalArgumentException("구조물을 읽을 수 없습니다: " + path, e);
        }
    }

    /**
     * 이름으로 저장합니다. {@link #named(String)}으로 다시 읽습니다.
     *
     * @param name 이름
     * @throws IOException 저장할 수 없는 경우
     */
    public void save(String name) throws IOException { save(SnowProvider.get().content().structureFile(name)); }

    /**
     * 파일로 저장합니다.
     *
     * @param file {@code .nbt} 파일; 폴더가 없으면 만듦
     * @throws IOException 저장할 수 없는 경우
     */
    public void save(File file) throws IOException {
        java.nio.file.Files.createDirectories(file.toPath().toAbsolutePath().getParent());
        Bukkit.getStructureManager().saveStructure(file, structure);
    }

    /** {@return x축 크기} */
    public int width() { return width; }

    /** {@return 높이} */
    public int height() { return height; }

    /** {@return z축 크기} */
    public int length() { return length; }

    private synchronized List<BlockState> blocks() {
        if (blocks == null) blocks = structure.getPaletteCount() == 0 ? List.of() : List.copyOf(structure.getPalettes().getFirst().getBlocks());
        return blocks;
    }

    /** {@return 표지판으로 적은 모든 표식} */
    public synchronized List<Marker> markers() {
        if (markers == null) {
            List<Marker> found = new ArrayList<>();
            for (BlockState state : blocks()) {
                Marker marker = marker(state);
                if (marker != null) found.add(marker);
            }
            markers = List.copyOf(found);
        }
        return markers;
    }

    private static Marker marker(BlockState state) {
        if (!(state instanceof Sign sign)) return null;
        String first = org.bukkit.ChatColor.stripColor(sign.getSide(Side.FRONT).getLine(0)).trim();
        if (!first.startsWith("@") || first.length() < 2) return null;
        BlockData data = state.getBlockData();
        BlockFace facing = data instanceof Directional wall ? wall.getFacing() : data instanceof Rotatable standing ? side(standing.getRotation()) : BlockFace.SOUTH;
        return new Marker(first.substring(1).trim(), org.bukkit.ChatColor.stripColor(sign.getSide(Side.FRONT).getLine(1)).trim(), state.getX(), state.getY(), state.getZ(), facing);
    }

    /** 비스듬한 표지판은 가까운 네 방향으로 봄 */
    private static BlockFace side(BlockFace face) {
        if (Math.abs(face.getModX()) > Math.abs(face.getModZ())) return face.getModX() > 0 ? BlockFace.EAST : BlockFace.WEST;
        return face.getModZ() < 0 ? BlockFace.NORTH : BlockFace.SOUTH;
    }

    /**
     * 붙이는 방법을 정하기 시작합니다.
     *
     * @param plugin 소유 플러그인
     * @return 붙이는 작업
     */
    public Paste paste(Plugin plugin) { return new Paste(plugin); }

    /** 붙이는 방법을 정하고 실행합니다. */
    public final class Paste {
        private final Plugin plugin;
        private Turn turn = Turn.NONE;
        private boolean skipAir;
        private boolean entities = true;
        private int perTick = 2000;
        private double integrity = 1;
        private final Map<Material, Material> swaps = new LinkedHashMap<>();

        private Paste(Plugin plugin) {
            this.plugin = plugin;
        }

        /**
         * 시계 방향으로 돌립니다.
         *
         * @param degrees 90의 배수
         * @return 이 작업
         */
        public Paste rotate(int degrees) {
            turn = new Turn(Turn.degrees(degrees).quarters(), turn.mirrored());
            return this;
        }

        /**
         * 무작위 방향으로 돌립니다.
         *
         * @return 이 작업
         */
        public Paste randomRotation() { return rotate(ThreadLocalRandom.current().nextInt(4) * 90); }

        /**
         * 동서를 뒤집습니다.
         *
         * @return 이 작업
         */
        public Paste mirror() {
            turn = new Turn(turn.quarters(), true);
            return this;
        }

        Paste turn(Turn value) {
            turn = value;
            return this;
        }

        /**
         * 구조물의 공기는 붙이지 않고 원래 지형을 남깁니다.
         *
         * @return 이 작업
         */
        public Paste skipAir() {
            skipAir = true;
            return this;
        }

        /**
         * 함께 담은 엔티티는 소환하지 않습니다.
         *
         * @return 이 작업
         */
        public Paste withoutEntities() {
            entities = false;
            return this;
        }

        /**
         * 한 틱에 바꿀 블록 수를 정합니다. 작게 하면 지어지는 모습이 보이고 서버도 멈칫하지 않습니다.
         *
         * @param blocks 블록 수; 기본값 2000
         * @return 이 작업
         */
        public Paste perTick(int blocks) {
            perTick = blocks;
            return this;
        }

        /**
         * 낡은 건물처럼 블록이 군데군데 빠지게 합니다.
         *
         * @param ratio 남길 비율, 0부터 1까지
         * @return 이 작업
         */
        public Paste integrity(double ratio) {
            integrity = ratio;
            return this;
        }

        /**
         * 재료를 바꿔 붙입니다. 계단의 방향 같은 상태는 유지됩니다.
         *
         * @param from 구조물의 재료
         * @param to 대신 놓을 재료
         * @return 이 작업
         */
        public Paste swap(Material from, Material to) {
            swaps.put(from, to);
            return this;
        }

        /**
         * 돌리고 뒤집은 뒤의 범위를 미리 구합니다.
         *
         * @param corner 가장 작은 모서리
         * @return 붙을 범위
         */
        public Box box(Location corner) {
            boolean side = turn.quarters() % 2 == 1;
            return Box.of(corner, corner.clone().add((side ? length : width) - 1, height - 1, (side ? width : length) - 1));
        }

        /**
         * 바닥의 가운데가 이 위치에 오게 붙입니다.
         *
         * @param center 바닥의 가운데
         * @return 끝나면 완료되는 future
         */
        public CompletableFuture<Placed> centered(Location center) {
            Box box = box(center);
            return at(center.clone().subtract((box.maxX() - box.minX()) / 2, 0, (box.maxZ() - box.minZ()) / 2));
        }

        /**
         * 가장 작은 모서리가 이 위치에 오게 붙입니다.
         *
         * @param corner 북서쪽 아래 모서리
         * @return 끝나면 완료되는 future; 마지막 블록을 바꾼 스레드에서 완료됨
         */
        public CompletableFuture<Placed> at(Location corner) {
            Location origin = corner.getBlock().getLocation();
            BlockEdit edit = BlockEdit.of(plugin).perTick(perTick);
            Map<String, List<Location>> places = new LinkedHashMap<>();
            for (BlockState state : blocks()) {
                if (state.getType() == Material.STRUCTURE_VOID) continue;
                Location at = place(origin, state.getX(), state.getY(), state.getZ());
                Marker marker = marker(state);
                if (marker != null) {
                    Location spot = at.clone().add(0.5, 0, 0.5);
                    BlockFace facing = turn.apply(marker.facing());
                    spot.setDirection(facing.getDirection());
                    places.computeIfAbsent(marker.name(), key -> new ArrayList<>()).add(spot);
                    edit.set(at, Material.AIR);
                    continue;
                }
                if (skipAir && state.getType().isAir() || integrity < 1 && !state.getType().isAir() && ThreadLocalRandom.current().nextDouble() >= integrity) continue;
                BlockData data = state.getBlockData().clone();
                Material swap = swaps.get(data.getMaterial());
                if (swap != null) data = swapped(data, swap);
                data.mirror(turn.mirror());
                data.rotate(turn.rotation());
                if (swap == null && state instanceof org.bukkit.block.TileState) {
                    BlockState copy = state.copy(at);
                    copy.setBlockData(data);
                    edit.set(at, copy);
                } else {
                    edit.set(at, data);
                }
            }
            Box box = box(origin);
            return edit.run().thenApply(undo -> new Placed(box, places, undo, entities ? spawn(origin) : List.of()));
        }

        /** 같은 이름의 상태만 옮김 */
        private BlockData swapped(BlockData data, Material to) {
            String text = data.getAsString(true);
            int bracket = text.indexOf('[');
            if (bracket >= 0) {
                try {
                    return Bukkit.createBlockData(to, text.substring(bracket));
                } catch (IllegalArgumentException ignored) {
                    // 새 재료에 없는 상태가 있음
                }
            }
            return to.createBlockData();
        }

        private Location place(Location origin, int x, int y, int z) {
            int[] to = turn.apply(x, z, width, length);
            return origin.clone().add(to[0], y, to[1]);
        }

        private List<Entity> spawn(Location origin) {
            List<Entity> result = new ArrayList<>();
            for (Entity entity : structure.getEntities()) {
                Location from = entity.getLocation();
                var snapshot = entity.createSnapshot();
                if (snapshot == null) continue;
                // 블록 안의 치우친 자리까지 함께 돌림
                double x = turn.mirrored() ? width - from.getX() : from.getX();
                double[] to = switch (turn.quarters()) {
                    case 1 -> new double[] {length - from.getZ(), x};
                    case 2 -> new double[] {width - x, length - from.getZ()};
                    case 3 -> new double[] {from.getZ(), width - x};
                    default -> new double[] {x, from.getZ()};
                };
                Location at = origin.clone().add(to[0], from.getY(), to[1]);
                at.setYaw((turn.mirrored() ? -from.getYaw() : from.getYaw()) + turn.quarters() * 90);
                at.setPitch(from.getPitch());
                result.add(snapshot.createEntity(at));
            }
            return result;
        }
    }

    /** 월드에 붙인 구조물입니다. */
    public static final class Placed {
        private final Box box;
        private final Map<String, List<Location>> markers;
        private final BlockEdit undo;
        private final List<Entity> entities;

        Placed(Box box, Map<String, List<Location>> markers, BlockEdit undo, List<Entity> entities) {
            this.box = box;
            this.markers = markers;
            this.undo = undo;
            this.entities = entities;
        }

        /** {@return 붙은 범위} */
        public Box box() { return box; }

        /** {@return 표식 이름과 위치} */
        public Map<String, List<Location>> markers() { return Collections.unmodifiableMap(markers); }

        /**
         * 표식의 위치를 구합니다. 표지판의 앞을 바라보는 방향이 들어 있습니다.
         *
         * @param name 표식 이름
         * @return 블록 바닥의 가운데; 없으면 빈 목록
         */
        public List<Location> markers(String name) { return markers.getOrDefault(name, List.of()).stream().map(Location::clone).toList(); }

        /**
         * 표식 하나의 위치를 구합니다.
         *
         * @param name 표식 이름
         * @return 첫 번째 위치; 없으면 {@code null}
         */
        public Location marker(String name) {
            List<Location> all = markers(name);
            return all.isEmpty() ? null : all.getFirst();
        }

        /** {@return 함께 소환된 엔티티} */
        public List<Entity> entities() { return List.copyOf(entities); }

        /**
         * 붙이기 전으로 되돌립니다. 소환한 엔티티도 지웁니다. 한 번만 부르세요.
         *
         * @return 끝나면 완료되는 future
         */
        public CompletableFuture<Void> undo() {
            for (Entity entity : entities) entity.remove();
            return undo.run().thenAccept(ignored -> {});
        }
    }
}
