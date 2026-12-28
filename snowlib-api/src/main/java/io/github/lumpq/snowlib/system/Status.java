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
    /** 이미 걸려 있을 때 다시 걸면 시간을 바꾸는 방법입니다. */
    enum Stacking {
        /** 처음부터 다시 셈 */
        REFRESH,
        /** 남은 시간에 더함 */
        EXTEND,
        /** 남은 시간을 그대로 둠 */
        KEEP
    }

    /** 막을 수 있는 행동입니다. */
    enum Prevent {
        /** 이동 */
        MOVE,
        /** 공격 */
        ATTACK,
        /** 블록과 엔티티 사용 */
        INTERACT,
        /** 기술 */
        CAST
    }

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
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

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

    /** {@link Status}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends GrantBuilder<Status, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, Status.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * {@code <statuses>}에 표시할 모양을 정합니다.
         *
         * @param mini {@code <stacks>}와 {@code <time>}을 쓸 수 있는 글
         * @return 이 builder
         */
        public Builder icon(String mini) { return set("icon", mini); }

        /**
         * 좋은 효과로 표시합니다. HUD에서 앞에 놓입니다.
         *
         * @return 이 builder
         */
        public Builder buff() { return list("tags", "buff"); }

        /**
         * 나쁜 효과로 표시합니다. 해제 효과의 대상이 됩니다.
         *
         * @return 이 builder
         */
        public Builder debuff() { return list("tags", "debuff"); }

        /**
         * 태그를 정합니다.
         *
         * @param tags 묶어서 다룰 때 쓸 이름
         * @return 이 builder
         */
        public Builder tags(String... tags) { return list("tags", (Object[]) tags); }

        /**
         * 지속 시간을 정합니다.
         *
         * @param time {@link Duration}, 초 단위 수식 또는 {@code "forever"}
         * @return 이 builder
         */
        public Builder duration(Object time) { return set("duration", time); }

        /**
         * 중첩을 정합니다.
         *
         * @param max 최대 중첩
         * @param stacking 다시 걸렸을 때 시간을 바꾸는 방법
         * @return 이 builder
         */
        public Builder stacks(int max, Stacking stacking) { return set("max-stacks", max).set("stacking", stacking.name().toLowerCase(java.util.Locale.ROOT)); }

        /**
         * 걸린 동안 할 수 없는 행동을 정합니다.
         *
         * @param actions 막을 행동
         * @return 이 builder
         */
        public Builder prevent(Prevent... actions) { return list("prevent", java.util.Arrays.stream(actions).map(action -> (Object) action.name().toLowerCase(java.util.Locale.ROOT)).toArray()); }

        /**
         * 걸린 동안 바닐라 효과를 함께 줍니다. 여러 번 부를 수 있습니다.
         *
         * @param effect {@code slowness} 같은 이름
         * @param level 1부터 시작하는 단계
         * @return 이 builder
         */
        public Builder potion(String effect, int level) { return add("potions", effect + " " + level); }

        /**
         * 걸릴 때 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onStart(Effect... effects) { return effects("start", effects); }

        /**
         * 걸린 동안 되풀이합니다.
         *
         * @param every 간격
         * @param effects 실행할 효과. {@code stacks} 변수로 중첩을 쓸 수 있음
         * @return 이 builder
         */
        public Builder onTick(Duration every, Effect... effects) { return set("every", every).effects("tick", effects); }

        /**
         * 끝나거나 해제될 때 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onEnd(Effect... effects) { return effects("end", effects); }

        /**
         * 접속을 끊거나 죽어도 남습니다.
         *
         * @return 이 builder
         */
        public Builder persistent() { return set("save", true).set("keep-on-death", true); }
    }
}
