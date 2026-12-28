package io.github.lumpq.snowlib.world;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 저장한 방들을 문끼리 이어 매번 다른 공간을 만듭니다. 던전, 미로, 마을 골목에 씁니다.
 *
 * <pre>{@code
 * RoomLayout.of(plugin)
 *         .start(Blueprint.named("crypt/entrance"))
 *         .room(Blueprint.named("crypt/hall"), 3)
 *         .room(Blueprint.named("crypt/treasure"), 1, 1)   // 하나까지만
 *         .end(Blueprint.named("crypt/boss"))              // 시작에서 가장 먼 곳
 *         .rooms(8, 12)
 *         .close(Material.STONE_BRICKS, 3, 3)              // 이어지지 않은 문을 막음
 *         .build(corner)
 *         .thenAccept(layout -> layout.markers("mob").forEach(at -> spawn(at)));
 * }</pre>
 *
 * <p>방의 문에는 첫 줄이 {@code @door}인 표지판을 바닥 가운데에 두고, 앞이 방의 바깥을 보게 하세요. 표지판이 있는 칸이 방의 가장자리여야
 * 옆 방과 맞닿습니다. 둘째 줄에 이름을 적으면 이름이 같은 문끼리만 이어집니다.
 *
 * <p>yml로는 {@code content/layouts}에 정의하고 {@link #fromId(String)}로 가져옵니다.
 */
@SuppressWarnings("unused")
public final class RoomLayout {
    private record Part(Blueprint blueprint, double weight, int max) {}

    /**
     * 놓인 방 하나입니다.
     *
     * @param name 방의 이름; {@link #room(String, Blueprint, double, int)}로 정하지 않았으면 순서
     * @param box 범위
     * @param depth 시작 방에서 지나야 하는 방의 수
     * @param markers 이 방의 표식
     */
    public record Room(String name, Box box, int depth, Map<String, List<Location>> markers) {}

    private static final String DOOR = "door";

    private final Plugin plugin;
    private final Map<String, Part> parts = new LinkedHashMap<>();
    private Blueprint start;
    private Blueprint end;
    private int min = 6;
    private int max = 10;
    private Long seed;
    private Material closer;
    private int closeWidth = 1;
    private int closeHeight = 2;
    private int perTick = 2000;

    private RoomLayout(Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 새 배치를 만들기 시작합니다.
     *
     * @param plugin 소유 플러그인
     * @return 빈 배치
     */
    public static RoomLayout of(Plugin plugin) { return new RoomLayout(plugin); }

    /**
     * yml에 정의한 배치를 가져옵니다. 이어서 바꿔도 정의는 그대로입니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 배치의 복사본
     * @throws IllegalArgumentException 정의되지 않은 경우
     */
    public static RoomLayout fromId(String id) { return SnowProvider.get().content().layout(id); }

    /**
     * 처음 방을 정합니다.
     *
     * @param room 방
     * @return 이 배치
     */
    public RoomLayout start(Blueprint room) {
        start = room;
        return this;
    }

    /**
     * 시작에서 가장 먼 곳에 놓을 마지막 방을 정합니다.
     *
     * @param room 방
     * @return 이 배치
     */
    public RoomLayout end(Blueprint room) {
        end = room;
        return this;
    }

    /**
     * 무작위로 이을 방을 더합니다.
     *
     * @param room 방
     * @param weight 나올 비중
     * @return 이 배치
     */
    public RoomLayout room(Blueprint room, double weight) { return room(room, weight, 0); }

    /**
     * 개수를 제한한 방을 더합니다.
     *
     * @param room 방
     * @param weight 나올 비중
     * @param limit 최대 개수; 0이면 제한 없음
     * @return 이 배치
     */
    public RoomLayout room(Blueprint room, double weight, int limit) { return room(String.valueOf(parts.size() + 1), room, weight, limit); }

    /**
     * 이름 있는 방을 더합니다. 결과에서 {@link Room#name()}으로 구분할 수 있습니다.
     *
     * @param name 이름
     * @param room 방
     * @param weight 나올 비중
     * @param limit 최대 개수; 0이면 제한 없음
     * @return 이 배치
     */
    public RoomLayout room(String name, Blueprint room, double weight, int limit) {
        if (weight <= 0) throw new IllegalArgumentException("비중은 0보다 커야 합니다: " + weight);
        parts.put(name, new Part(room, weight, limit));
        return this;
    }

    /**
     * 처음과 마지막을 뺀 방의 수를 정합니다.
     *
     * @param least 최소
     * @param most 최대
     * @return 이 배치
     */
    public RoomLayout rooms(int least, int most) {
        if (least < 0 || most < least || most > 200) throw new IllegalArgumentException("방의 수는 0부터 200까지, 최소가 최대보다 크지 않아야 합니다: " + least + "-" + most);
        min = least;
        max = most;
        return this;
    }

    /**
     * 같은 값이면 언제나 같은 배치가 나오게 합니다. 정하지 않으면 매번 다릅니다.
     *
     * @param value 시드
     * @return 이 배치
     */
    public RoomLayout seed(long value) {
        seed = value;
        return this;
    }

    /**
     * 다른 방과 이어지지 않은 문을 막습니다.
     *
     * @param material 막을 재료
     * @param width 문의 폭; 표지판이 가운데
     * @param height 문의 높이; 표지판이 맨 아래
     * @return 이 배치
     */
    public RoomLayout close(Material material, int width, int height) {
        closer = material;
        closeWidth = width;
        closeHeight = height;
        return this;
    }

    /**
     * 한 틱에 바꿀 블록 수를 정합니다.
     *
     * @param blocks 블록 수; 기본값 2000
     * @return 이 배치
     */
    public RoomLayout perTick(int blocks) {
        perTick = blocks;
        return this;
    }

    /**
     * 배치를 정하고 방을 차례로 붙입니다.
     *
     * @param corner 시작 방의 북서쪽 아래 모서리
     * @return 모두 붙이면 완료되는 future; 방을 이을 수 없으면 {@link IllegalStateException}으로 끝남
     */
    public CompletableFuture<Layout> build(Location corner) {
        try {
            Random random = new Random(seed != null ? seed : ThreadLocalRandom.current().nextLong());
            Map<RoomPlan.Room, Blueprint> source = new LinkedHashMap<>();
            RoomPlan.Room first = plan("start", new Part(Objects.requireNonNull(start, "start 방을 정하세요."), 1, 1), source);
            RoomPlan.Room last = end == null ? null : plan("end", new Part(end, 1, 1), source);
            List<RoomPlan.Room> rooms = new ArrayList<>();
            parts.forEach((name, part) -> rooms.add(plan(name, part, source)));
            int count = min + random.nextInt(max - min + 1);
            if (count > 0 && rooms.isEmpty()) throw new IllegalStateException("이을 방을 하나 이상 더하세요.");
            List<RoomPlan.Placed> placed = RoomPlan.plan(first, rooms, last, count, 60, random);
            if (placed == null) throw new IllegalStateException("방 " + count + "개를 겹치지 않게 이을 수 없습니다. 문이 둘 이상인 방을 더하거나 방의 수를 줄이세요.");
            Location origin = corner.getBlock().getLocation();
            CompletableFuture<Layout> done = new CompletableFuture<>();
            place(placed, 0, source, origin, new ArrayList<>(), new ArrayList<>(), done);
            return done;
        } catch (IllegalStateException | IllegalArgumentException | NullPointerException e) {
            return CompletableFuture.failedFuture(e instanceof IllegalStateException ? e : new IllegalStateException(e.getMessage(), e));
        }
    }

    private static RoomPlan.Room plan(String name, Part part, Map<RoomPlan.Room, Blueprint> source) {
        List<RoomPlan.Door> doors = part.blueprint().markers().stream().filter(marker -> marker.name().equals(DOOR))
                .map(marker -> new RoomPlan.Door(marker.x(), marker.y(), marker.z(), marker.facing(), marker.value())).toList();
        if (doors.isEmpty()) throw new IllegalStateException("'" + name + "' 방에 @door 표지판이 없습니다.");
        for (RoomPlan.Door door : doors) {
            BlockFace face = door.facing();
            boolean edge = switch (face) {
                case NORTH -> door.z() == 0;
                case SOUTH -> door.z() == part.blueprint().length() - 1;
                case WEST -> door.x() == 0;
                default -> door.x() == part.blueprint().width() - 1;
            };
            if (!edge) throw new IllegalStateException("'" + name + "' 방의 문(" + door.x() + ", " + door.y() + ", " + door.z() + ")이 " + face + "쪽 가장자리에 있지 않습니다. 표지판의 앞이 방의 바깥을 보게 하세요.");
        }
        RoomPlan.Room room = new RoomPlan.Room(name, part.blueprint().width(), part.blueprint().height(), part.blueprint().length(), doors, part.weight(), part.max());
        source.put(room, part.blueprint());
        return room;
    }

    private void place(List<RoomPlan.Placed> all, int index, Map<RoomPlan.Room, Blueprint> source, Location origin, List<Room> rooms, List<Blueprint.Placed> undo, CompletableFuture<Layout> done) {
        if (index >= all.size()) {
            close(all, origin).whenComplete((edit, error) -> {
                if (error != null) done.completeExceptionally(error);
                else done.complete(new Layout(List.copyOf(rooms), List.copyOf(undo), edit));
            });
            return;
        }
        RoomPlan.Placed room = all.get(index);
        source.get(room.room()).paste(plugin).turn(room.turn()).perTick(perTick).at(origin.clone().add(room.x(), room.y(), room.z())).whenComplete((placed, error) -> {
            if (error != null) {
                done.completeExceptionally(error);
                return;
            }
            rooms.add(new Room(room.room().name(), placed.box(), room.depth(), placed.markers()));
            undo.add(placed);
            place(all, index + 1, source, origin, rooms, undo, done);
        });
    }

    private CompletableFuture<BlockEdit> close(List<RoomPlan.Placed> all, Location origin) {
        BlockEdit edit = BlockEdit.of(plugin).perTick(perTick);
        if (closer != null) for (RoomPlan.Placed room : all) {
            for (int index : room.open()) {
                RoomPlan.Door door = room.door(index);
                boolean alongX = door.facing() == BlockFace.NORTH || door.facing() == BlockFace.SOUTH;
                for (int side = -(closeWidth - 1) / 2; side <= closeWidth / 2; side++) {
                    for (int y = 0; y < closeHeight; y++) edit.set(origin.clone().add(door.x() + (alongX ? side : 0), door.y() + y, door.z() + (alongX ? 0 : side)), closer);
                }
            }
        }
        return edit.run();
    }

    /** 완성된 공간입니다. */
    public static final class Layout {
        private final List<Room> rooms;
        private final List<Blueprint.Placed> placed;
        private final BlockEdit closed;

        Layout(List<Room> rooms, List<Blueprint.Placed> placed, BlockEdit closed) {
            this.rooms = rooms;
            this.placed = placed;
            this.closed = closed;
        }

        /** {@return 놓인 방; 처음은 {@code start}, 정했다면 마지막은 {@code end}} */
        public List<Room> rooms() { return rooms; }

        /**
         * 모든 방에서 표식을 찾습니다.
         *
         * @param name 표식 이름
         * @return 위치; 시작 방에 가까운 것부터 먼저 놓인 순서
         */
        public List<Location> markers(String name) { return rooms.stream().flatMap(room -> room.markers().getOrDefault(name, List.of()).stream()).map(Location::clone).toList(); }

        /**
         * 표식 하나를 찾습니다.
         *
         * @param name 표식 이름
         * @return 첫 번째 위치; 없으면 {@code null}
         */
        public Location marker(String name) {
            List<Location> all = markers(name);
            return all.isEmpty() ? null : all.getFirst();
        }

        /**
         * 이 위치가 있는 방을 찾습니다.
         *
         * @param location 위치
         * @return 방; 밖이면 {@code null}
         */
        public Room roomAt(Location location) { return rooms.stream().filter(room -> room.box().contains(location)).findFirst().orElse(null); }

        /** {@return 모든 방을 감싸는 범위} */
        public Box bounds() {
            Box result = rooms.getFirst().box();
            for (Room room : rooms) {
                Box box = room.box();
                result = new Box(box.world(), Math.min(result.minX(), box.minX()), Math.min(result.minY(), box.minY()), Math.min(result.minZ(), box.minZ()),
                        Math.max(result.maxX(), box.maxX()), Math.max(result.maxY(), box.maxY()), Math.max(result.maxZ(), box.maxZ()));
            }
            return result;
        }

        /**
         * 만들기 전으로 되돌립니다. 한 번만 부르세요.
         *
         * @return 끝나면 완료되는 future
         */
        public CompletableFuture<Void> undo() {
            CompletableFuture<Void> chain = closed.run().thenAccept(ignored -> {});
            for (int i = placed.size() - 1; i >= 0; i--) {
                Blueprint.Placed room = placed.get(i);
                chain = chain.thenCompose(ignored -> room.undo());
            }
            return chain;
        }
    }
}
