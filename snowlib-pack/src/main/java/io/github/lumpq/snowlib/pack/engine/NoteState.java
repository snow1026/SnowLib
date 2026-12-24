package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Set;

/**
 * 새 블록에 배정하는 노트블록 상태. 바닐라에서는 몹 머리가 위에 있을 때만 나오는 악기를 쓰므로
 * 보통의 노트블록과 레드스톤 음악에는 영향이 없음.
 */
public record NoteState(String instrument, int note, boolean powered) {
    private static final List<String> INSTRUMENTS = List.of("zombie", "skeleton", "creeper", "dragon", "wither_skeleton", "piglin", "custom_head");
    private static final int NOTES = 25;
    private static final int HALF = INSTRUMENTS.size() * NOTES;
    /** 만들 수 있는 블록 수 */
    public static final int COUNT = HALF * 2;

    /** 신호까지 필요한 가장 드문 상태부터, 잘 쓰이지 않는 높은 음부터 사용함 */
    public static NoteState of(int index) {
        if (index < 0 || index >= COUNT) throw new IllegalArgumentException("새 블록은 " + COUNT + "개까지 만들 수 있습니다.");
        return new NoteState(INSTRUMENTS.get(index % HALF / NOTES), NOTES - 1 - index % NOTES, index < HALF);
    }

    /** Bukkit.createBlockData에 넣을 문자열 */
    public String blockData() {
        return "minecraft:note_block[instrument=" + instrument + ",note=" + note + ",powered=" + powered + "]";
    }

    /** 음이 서로 겹치지 않는 첫 25개만 음과 신호로 구분할 수 있음 */
    static boolean canHideFlicker(int index) { return index < NOTES; }

    /**
     * 위아래 블록이 바뀌면 클라이언트는 서버 응답을 기다리지 않고 악기만 바꿔 그림.
     * hideFlicker면 악기가 바뀌어도 음과 신호가 같을 때 같은 모양을 유지함.
     */
    JsonObject condition(boolean hideFlicker) {
        String others = "!" + String.join("|", INSTRUMENTS.subList(1, INSTRUMENTS.size()));
        return condition(hideFlicker ? others : instrument, String.valueOf(note), powered);
    }

    /** 배정하지 않은 모든 상태. 앞으로 추가될 악기도 포함되도록 부정 조건을 씀 */
    static JsonObject vanilla(Set<Integer> used, boolean hideFlicker) {
        JsonArray list = new JsonArray();
        String natural = "!" + String.join("|", INSTRUMENTS);
        List<String> hidden = !hideFlicker ? List.of()
                : used.stream().filter(NoteState::canHideFlicker).map(index -> String.valueOf(of(index).note())).toList();
        if (hidden.isEmpty()) {
            JsonObject others = new JsonObject();
            others.addProperty("instrument", natural);
            list.add(others);
        } else {
            list.add(condition(natural, "!" + String.join("|", hidden), true));
            JsonObject silent = new JsonObject();
            silent.addProperty("instrument", natural);
            silent.addProperty("powered", "false");
            list.add(silent);
        }
        for (int group = 0; group < COUNT / NOTES; group++) {
            StringBuilder free = new StringBuilder();
            for (int note = 0; note < NOTES; note++) {
                int index = group * NOTES + note;
                if (used.contains(index)) continue;
                if (!free.isEmpty()) free.append('|');
                free.append(of(index).note());
            }
            NoteState first = of(group * NOTES);
            if (!free.isEmpty()) list.add(condition(first.instrument(), free.toString(), first.powered()));
        }
        JsonObject root = new JsonObject();
        root.add("OR", list);
        return root;
    }

    private static JsonObject condition(String instrument, String notes, boolean powered) {
        JsonObject result = new JsonObject();
        result.addProperty("instrument", instrument);
        result.addProperty("note", notes);
        result.addProperty("powered", String.valueOf(powered));
        return result;
    }
}
