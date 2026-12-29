package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.util.SnowTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** 엔티티 하나의 값. 플레이어는 JSON으로 저장하고, 몹은 살아 있는 동안만 메모리에 둠. 필드 이름이 저장 형식이므로 바꾸지 않음 */
final class EntityState {
    static final class TrackState {
        int level;
        double xp;
    }

    static final class ObjectiveState {
        boolean active;
        long started; // 밀리초
        long finished; // 마지막으로 끝낸 때
        int completed;
        ConcurrentHashMap<String, Double> goals = new ConcurrentHashMap<>();
    }

    static final class PetState {
        int level = 1;
        double xp;
        String name; // 주인이 지은 이름
        long restUntil; // 쓰러진 뒤 다시 부를 수 있는 때(밀리초)
        boolean out; // 데리고 다니는 중. 다시 접속하면 부름
    }

    /** 접속을 끊을 때 남아 있던 상태 */
    static final class SavedStatus {
        String id;
        int stacks;
        long left; // 밀리초
    }

    /** 코드나 액션으로 추가한 증감 */
    static final class SavedModifier {
        String stat;
        String source;
        String operation;
        double value;
        long until; // 끝나는 때(밀리초). 0이면 계속
        boolean temporary; // 접속을 끊으면 지움
    }

    final ConcurrentHashMap<String, Double> gauges = new ConcurrentHashMap<>();
    final ConcurrentHashMap<String, Double> balances = new ConcurrentHashMap<>();
    final ConcurrentHashMap<String, TrackState> tracks = new ConcurrentHashMap<>();
    final ConcurrentHashMap<String, Integer> unlocks = new ConcurrentHashMap<>(); // 묶음 ID + 공백 + 노드
    final ConcurrentHashMap<String, String> profiles = new ConcurrentHashMap<>(); // slot → 프로필
    final ConcurrentHashMap<String, Integer> abilities = new ConcurrentHashMap<>();
    final ConcurrentHashMap<String, String> bar = new ConcurrentHashMap<>(); // 칸 → 기술
    final ConcurrentHashMap<String, ObjectiveState> objectives = new ConcurrentHashMap<>();
    final ConcurrentHashMap<String, SavedModifier> modifiers = new ConcurrentHashMap<>();
    final ConcurrentHashMap<String, String> equipment = new ConcurrentHashMap<>(); // 칸 ID + # + 번호 → 아이템
    final ConcurrentHashMap<String, long[]> cooldowns = new ConcurrentHashMap<>(); // 다시 찰 때(밀리초), 빠른 순서
    final ConcurrentHashMap<String, PetState> pets = new ConcurrentHashMap<>();
    volatile List<SavedStatus> statuses = new ArrayList<>();
    volatile String origin; // 인스턴스에 들어가기 전 위치

    /** 상태이상과 돌아갈 위치를 뺀 모든 값을 다른 것으로 바꿈. 예전 파일이면 빠진 값이 있을 수 있음 */
    void replace(EntityState other) {
        swap(gauges, other.gauges);
        swap(balances, other.balances);
        swap(tracks, other.tracks);
        swap(unlocks, other.unlocks);
        swap(profiles, other.profiles);
        swap(abilities, other.abilities);
        swap(bar, other.bar);
        swap(objectives, other.objectives);
        swap(modifiers, other.modifiers);
        swap(equipment, other.equipment);
        swap(cooldowns, other.cooldowns);
        swap(pets, other.pets);
    }

    private static <V> void swap(ConcurrentHashMap<String, V> to, ConcurrentHashMap<String, V> from) {
        to.clear();
        if (from != null) to.putAll(from);
    }

    /** 지나간 대기시간과 끝난 증감을 버림 */
    void clean() {
        long now = SnowTime.now();
        cooldowns.values().removeIf(times -> times.length == 0 || times[times.length - 1] <= now);
        modifiers.values().removeIf(modifier -> modifier.until > 0 && modifier.until <= now);
    }

}
