package io.github.lumpq.snowlib.world;

import org.bukkit.block.BlockFace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** 방을 문끼리 맞대어 이어 붙이는 계산. 월드를 건드리지 않음 */
final class RoomPlan {
    /** @param type 같은 종류의 문끼리만 이음 */
    record Door(int x, int y, int z, BlockFace facing, String type) {}

    /** @param max 최대 개수; 0이면 제한 없음 */
    record Room(String name, int width, int height, int length, List<Door> doors, double weight, int max) {}

    /**
     * @param depth 시작 방에서 지나온 방의 수
     * @param open 아무 방과도 이어지지 않은 문의 번호
     */
    record Placed(Room room, Turn turn, int x, int y, int z, int depth, List<Integer> open) {
        boolean overlaps(Placed other) {
            return x < other.x + other.sizeX() && other.x < x + sizeX() && y < other.y + other.room.height() && other.y < y + room.height() && z < other.z + other.sizeZ() && other.z < z + sizeZ();
        }

        int sizeX() { return turn.quarters() % 2 == 1 ? room.length() : room.width(); }

        int sizeZ() { return turn.quarters() % 2 == 1 ? room.width() : room.length(); }

        /** 전체에서의 문 자리와 방향 */
        Door door(int index) {
            Door door = room.doors().get(index);
            int[] to = turn.apply(door.x(), door.z(), room.width(), room.length());
            return new Door(x + to[0], y + door.y(), z + to[1], turn.apply(door.facing()), door.type());
        }
    }

    private record Gap(int room, int door) {}

    private RoomPlan() {}

    /**
     * @param start 처음 방
     * @param end 가장 먼 곳에 놓을 마지막 방; 없으면 null
     * @param count 처음과 마지막을 뺀 방의 수
     * @return 놓을 방; 수를 채우지 못하면 null
     */
    static List<Placed> plan(Room start, List<Room> rooms, Room end, int count, int attempts, Random random) {
        for (int i = 0; i < attempts; i++) {
            List<Placed> result = attempt(start, rooms, end, count, random);
            if (result != null) return result;
        }
        return null;
    }

    private static List<Placed> attempt(Room start, List<Room> rooms, Room end, int count, Random random) {
        List<Placed> placed = new ArrayList<>();
        List<Gap> gaps = new ArrayList<>();
        Map<String, Integer> used = new HashMap<>();
        put(placed, gaps, new Placed(start, new Turn(random.nextInt(4), false), 0, 0, 0, 0, new ArrayList<>()), -1);
        while (placed.size() <= count && !gaps.isEmpty()) {
            Gap gap = gaps.remove(random.nextInt(gaps.size()));
            List<Room> choices = new ArrayList<>(rooms);
            choices.removeIf(room -> room.max() > 0 && used.getOrDefault(room.name(), 0) >= room.max());
            boolean done = false;
            while (!done && !choices.isEmpty()) {
                Room room = pick(choices, random);
                choices.remove(room);
                done = connect(placed, gaps, gap, room, random);
                if (done) used.merge(room.name(), 1, Integer::sum);
            }
            if (!done) placed.get(gap.room()).open().add(gap.door()); // 막다른 문
        }
        if (placed.size() <= count) return null;
        if (end != null) {
            // 먼 문부터. 막다른 문으로 정한 곳도 마지막 방은 들어갈 수 있음
            List<Gap> all = new ArrayList<>(gaps);
            for (int i = 0; i < placed.size(); i++) for (int door : placed.get(i).open()) all.add(new Gap(i, door));
            Collections.shuffle(all, random);
            all.sort((a, b) -> placed.get(b.room()).depth() - placed.get(a.room()).depth());
            List<Gap> extra = new ArrayList<>();
            Gap last = null;
            for (Gap gap : all) if (connect(placed, extra, gap, end, random)) {
                last = gap;
                break;
            }
            if (last == null) return null;
            gaps.remove(last);
            placed.get(last.room()).open().remove((Integer) last.door());
            gaps.addAll(extra);
        }
        for (Gap gap : gaps) placed.get(gap.room()).open().add(gap.door());
        return placed;
    }

    private static Room pick(List<Room> rooms, Random random) {
        double left = random.nextDouble() * rooms.stream().mapToDouble(Room::weight).sum();
        for (Room room : rooms) if ((left -= room.weight()) < 0) return room;
        return rooms.getLast();
    }

    /** 이 문에 방을 맞대어 놓고, 새 방의 나머지 문을 gaps에 넣음 */
    private static boolean connect(List<Placed> placed, List<Gap> gaps, Gap gap, Room room, Random random) {
        Placed from = placed.get(gap.room());
        Door out = from.door(gap.door());
        List<Integer> doors = new ArrayList<>();
        for (int i = 0; i < room.doors().size(); i++) doors.add(i);
        Collections.shuffle(doors, random);
        for (int index : doors) {
            Door door = room.doors().get(index);
            if (!door.type().equals(out.type())) continue;
            Turn turn = Turn.between(door.facing(), out.facing().getOppositeFace());
            int[] to = turn.apply(door.x(), door.z(), room.width(), room.length());
            Placed next = new Placed(room, turn, out.x() + out.facing().getModX() - to[0], out.y() - door.y(), out.z() + out.facing().getModZ() - to[1], from.depth() + 1, new ArrayList<>());
            if (placed.stream().anyMatch(next::overlaps)) continue;
            put(placed, gaps, next, index);
            return true;
        }
        return false;
    }

    private static void put(List<Placed> placed, List<Gap> gaps, Placed room, int entered) {
        placed.add(room);
        for (int i = 0; i < room.room().doors().size(); i++) if (i != entered) gaps.add(new Gap(placed.size() - 1, i));
    }
}
