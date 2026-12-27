package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;

/**
 * 시간이 지나면 사라지는 상태입니다. 출혈, 기절, 축복처럼 능력치를 바꾸거나 행동을 막거나 주기적으로 효과를 냅니다. yml에서는 {@code content/statuses}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code icon}(표시할 글), {@code tags}, {@code duration}(수식 가능), {@code max-stacks}, {@code stacking}(refresh, extend, keep),
 * {@code stats}(중첩마다 적용), {@code abilities}, {@code prevent}(move, attack, interact, cast), {@code start}, {@code tick}, {@code end}(효과 목록), {@code every},
 * {@code potions}, {@code save}(다시 접속해도 유지), {@code keep-on-death}
 */
public interface Status extends SnowEntry {
    /**
     * ID로 상태를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 상태
     */
    static Status fromId(String id) { return SnowProvider.get().systems().entry(Status.class, id); }

    /** {@return 정의된 모든 상태} */
    static List<Status> all() { return SnowProvider.get().systems().entries(Status.class); }

    /**
     * 지금 걸린 상태를 가져옵니다.
     *
     * @param entity 엔티티
     * @return 걸린 상태
     */
    static List<Status> of(LivingEntity entity) { return all().stream().filter(status -> status.stacks(entity) > 0).toList(); }

    /**
     * 코드로 상태를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static EntryBuilder<Status> builder(Plugin plugin, String name) { return new EntryBuilder<>(plugin, Status.class, name); }

    /** {@return 정의에 적은 태그} */
    List<String> tags();

    /**
     * 정해진 시간 동안 한 중첩을 겁니다.
     *
     * @param target 대상
     * @param source 건 엔티티; 없으면 {@code null}
     * @return 이벤트가 취소되었으면 {@code false}
     */
    default boolean apply(LivingEntity target, LivingEntity source) { return apply(target, source, null, 1); }

    /**
     * 상태를 겁니다.
     *
     * @param target 대상
     * @param source 건 엔티티; 없으면 {@code null}
     * @param duration 지속 시간; {@code null}이면 정의된 시간
     * @param stacks 더할 중첩
     * @return 이벤트가 취소되었으면 {@code false}
     */
    boolean apply(LivingEntity target, LivingEntity source, Duration duration, int stacks);

    /**
     * 상태를 풉니다.
     *
     * @param target 대상
     * @return 걸려 있었으면 {@code true}
     */
    boolean remove(LivingEntity target);

    /**
     * 중첩 수를 구합니다.
     *
     * @param target 대상
     * @return 걸려 있지 않으면 0
     */
    int stacks(LivingEntity target);

    /**
     * 남은 시간을 구합니다.
     *
     * @param target 대상
     * @return 걸려 있지 않으면 0
     */
    Duration remaining(LivingEntity target);
}
