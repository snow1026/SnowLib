package io.github.lumpq.snowlib.world;

import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 방 배치와 회전의 계산 */
class RoomPlanTest {
    private static RoomPlan.Door north(int x, int length) { return new RoomPlan.Door(x, 1, 0, BlockFace.NORTH, ""); }

    private static RoomPlan.Door south(int x, int length) { return new RoomPlan.Door(x, 1, length - 1, BlockFace.SOUTH, ""); }

    private static final RoomPlan.Room START = new RoomPlan.Room("start", 9, 6, 9, List.of(south(4, 9), new RoomPlan.Door(8, 1, 4, BlockFace.EAST, "")), 1, 1);
    private static final RoomPlan.Room HALL = new RoomPlan.Room("hall", 7, 6, 13, List.of(north(3, 13), south(3, 13)), 3, 0);
    private static final RoomPlan.Room CORNER = new RoomPlan.Room("corner", 9, 6, 9, List.of(north(4, 9), new RoomPlan.Door(8, 1, 4, BlockFace.EAST, "")), 2, 0);
    private static final RoomPlan.Room TREASURE = new RoomPlan.Room("treasure", 7, 6, 7, List.of(north(3, 7)), 1, 1);
    private static final RoomPlan.Room BOSS = new RoomPlan.Room("boss", 15, 8, 15, List.of(north(7, 15)), 1, 1);

    @Test
    void turns() {
        for (int quarter = 0; quarter < 4; quarter++) {
            for (boolean mirrored : new boolean[] {false, true}) {
                Turn turn = new Turn(quarter, mirrored);
                Set<List<Integer>> seen = new HashSet<>();
                int width = quarter % 2 == 0 ? 3 : 5;
                int length = quarter % 2 == 0 ? 5 : 3;
                for (int x = 0; x < 3; x++) for (int z = 0; z < 5; z++) {
                    int[] to = turn.apply(x, z, 3, 5);
                    assertTrue(to[0] >= 0 && to[0] < width && to[1] >= 0 && to[1] < length, turn + " " + x + "," + z);
                    seen.add(List.of(to[0], to[1]));
                }
                assertEquals(15, seen.size()); // 겹치는 칸이 없음
                // 북쪽 가장자리의 북쪽을 보는 문은 돌린 뒤에도 자기가 보는 쪽 가장자리에 있음
                int[] door = turn.apply(1, 0, 3, 5);
                BlockFace face = turn.apply(BlockFace.NORTH);
                assertEquals(face == BlockFace.NORTH ? 0 : face == BlockFace.SOUTH ? length - 1 : door[1], door[1]);
                assertEquals(face == BlockFace.WEST ? 0 : face == BlockFace.EAST ? width - 1 : door[0], door[0]);
            }
        }
        assertEquals(BlockFace.EAST, Turn.degrees(90).apply(BlockFace.NORTH));
        assertEquals(BlockFace.WEST, new Turn(0, true).apply(BlockFace.EAST));
        assertEquals(BlockFace.SOUTH, Turn.between(BlockFace.EAST, BlockFace.SOUTH).apply(BlockFace.EAST));
        assertThrows(IllegalArgumentException.class, () -> Turn.degrees(45));
    }

    @Test
    void connectsWithoutOverlap() {
        for (int seed = 0; seed < 300; seed++) {
            int count = 1 + seed % 12;
            List<RoomPlan.Placed> rooms = RoomPlan.plan(START, List.of(HALL, CORNER, TREASURE), BOSS, count, 60, new Random(seed));
            assertNotNull(rooms, "seed " + seed);
            assertEquals(count + 2, rooms.size());
            assertEquals("start", rooms.getFirst().room().name());
            assertEquals("boss", rooms.getLast().room().name());
            assertTrue(rooms.stream().filter(room -> room.room().name().equals("treasure")).count() <= 1);
            for (int i = 0; i < rooms.size(); i++) for (int j = i + 1; j < rooms.size(); j++) assertFalse(rooms.get(i).overlaps(rooms.get(j)), "seed " + seed);
            // 열린 문을 빼면 모든 문이 다른 방의 문과 마주 봄
            List<RoomPlan.Door> joined = rooms.stream().flatMap(room -> java.util.stream.IntStream.range(0, room.room().doors().size()).filter(door -> !room.open().contains(door)).mapToObj(room::door)).toList();
            for (RoomPlan.Door door : joined) {
                assertTrue(joined.stream().anyMatch(other -> other.x() == door.x() + door.facing().getModX() && other.z() == door.z() + door.facing().getModZ() && other.y() == door.y()
                        && other.facing() == door.facing().getOppositeFace()), "seed " + seed + " " + door);
            }
            assertEquals(2 * (rooms.size() - 1), joined.size());
        }
    }

    @Test
    void sameSeedAndImpossible() {
        List<RoomPlan.Placed> one = RoomPlan.plan(START, List.of(HALL, CORNER), null, 6, 60, new Random(5));
        List<RoomPlan.Placed> two = RoomPlan.plan(START, List.of(HALL, CORNER), null, 6, 60, new Random(5));
        assertEquals(one, two);
        assertNull(RoomPlan.plan(START, List.of(TREASURE), null, 5, 60, new Random(1))); // 하나까지만 놓을 수 있음
        RoomPlan.Room iron = new RoomPlan.Room("iron", 7, 6, 7, List.of(new RoomPlan.Door(3, 1, 0, BlockFace.NORTH, "iron")), 1, 0);
        assertNull(RoomPlan.plan(START, List.of(iron), null, 1, 60, new Random(1))); // 문의 종류가 다름
    }
}
