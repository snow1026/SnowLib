package io.github.lumpq.snowlib.flow;

import io.github.lumpq.snowlib.scheduler.SnowExecutor;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.Supplier;

/**
 * 한 번에 한 상태만 가지는 흐름입니다. 미니게임의 진행 단계나 몹의 행동을 정리할 때 씁니다.
 *
 * <pre>{@code
 * enum Phase { WAITING, PLAYING, ENDING }
 *
 * StateMachine<Phase> game = StateMachine.<Phase>of(plugin)
 *         .state(Phase.WAITING, s -> s.when(() -> players.size() >= 4, Phase.PLAYING))
 *         .state(Phase.PLAYING, s -> s.enter(this::spawnAll).tick(t -> checkWinner()).after(Duration.ofMinutes(5), Phase.ENDING))
 *         .state(Phase.ENDING, s -> s.enter(this::showResult).after(Duration.ofSeconds(10), Phase.WAITING))
 *         .start(Phase.WAITING);
 * }</pre>
 *
 * @param <S> 상태의 타입. 보통 enum
 */
public final class StateMachine<S> {
    private record Move<S>(BooleanSupplier when, Supplier<S> next) {}

    private final Plugin plugin;
    private final Map<S, State<S>> states = new HashMap<>();
    private Consumer<S> change = state -> {};
    private int period = 2;
    private S current;
    private long ticks;
    private SnowTask task;

    private StateMachine(Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 빈 상태 머신을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param <S> 상태의 타입
     * @return 새 상태 머신
     */
    public static <S> StateMachine<S> of(Plugin plugin) { return new StateMachine<>(plugin); }

    /**
     * 상태 하나의 동작을 정합니다.
     *
     * @param state 상태
     * @param setup 동작을 채울 함수
     * @return 이 상태 머신
     */
    public StateMachine<S> state(S state, Consumer<State<S>> setup) {
        setup.accept(states.computeIfAbsent(state, key -> new State<>()));
        return this;
    }

    /**
     * 상태가 바뀔 때마다 실행합니다.
     *
     * @param action 새 상태를 받을 작업
     * @return 이 상태 머신
     */
    public StateMachine<S> onChange(Consumer<S> action) {
        change = action;
        return this;
    }

    /**
     * 확인하는 간격을 바꿉니다. 기본값은 2틱입니다.
     *
     * @param ticks 1 이상의 틱
     * @return 이 상태 머신
     */
    public StateMachine<S> every(int ticks) {
        period = Math.max(1, ticks);
        return this;
    }

    /**
     * 전역 스레드에서 시작합니다.
     *
     * @param first 처음 상태
     * @return 이 상태 머신
     */
    public StateMachine<S> start(S first) { return start(SnowScheduler.of(plugin).global(), first); }

    /**
     * 엔티티의 스레드에서 시작합니다. 엔티티가 사라지면 함께 멈춥니다.
     *
     * @param entity 따라갈 엔티티
     * @param first 처음 상태
     * @return 이 상태 머신
     */
    public StateMachine<S> start(Entity entity, S first) { return start(SnowScheduler.of(plugin).entity(entity), first); }

    private StateMachine<S> start(SnowExecutor executor, S first) {
        stop();
        current = null;
        task = executor.runTimer(1, period, timer -> {
            if (current == null) {
                go(first);
                return;
            }
            ticks += period;
            State<S> state = states.get(current);
            if (state == null) return;
            S before = current;
            state.tick.accept(ticks);
            if (before != current) return; // tick 안에서 직접 옮긴 경우
            if (state.limit > 0 && ticks >= state.limit) {
                go(state.timeout);
                return;
            }
            for (Move<S> move : state.moves) {
                if (!move.when().getAsBoolean()) continue;
                go(move.next().get());
                return;
            }
        });
        return this;
    }

    /**
     * 상태를 바로 바꿉니다. 같은 상태를 주면 처음부터 다시 시작합니다.
     *
     * @param next 새 상태
     */
    public void go(S next) {
        State<S> old = current == null ? null : states.get(current);
        if (old != null) old.exit.run();
        current = next;
        ticks = 0;
        State<S> state = states.get(next);
        change.accept(next);
        if (state != null) state.enter.run();
    }

    /** 나가기 동작을 실행하지 않고 멈춥니다. */
    public void stop() { if (task != null) task.cancel(); }

    /**
     * 현재 상태를 반환합니다.
     *
     * @return 현재 상태; 시작하기 전이면 {@code null}
     */
    public S current() { return current; }

    /**
     * 현재 상태에 머문 시간을 반환합니다.
     *
     * @return 머문 시간
     */
    public Duration elapsed() { return Duration.ofMillis(ticks * 50); }

    /**
     * 상태 하나의 동작입니다.
     *
     * @param <S> 상태의 타입
     */
    public static final class State<S> {
        private final List<Move<S>> moves = new ArrayList<>();
        private Runnable enter = () -> {};
        private Runnable exit = () -> {};
        private LongConsumer tick = ticks -> {};
        private long limit;
        private S timeout;

        private State() {}

        /**
         * 들어올 때 실행합니다.
         *
         * @param action 실행할 작업
         * @return 이 상태
         */
        public State<S> enter(Runnable action) {
            enter = action;
            return this;
        }

        /**
         * 나갈 때 실행합니다.
         *
         * @param action 실행할 작업
         * @return 이 상태
         */
        public State<S> exit(Runnable action) {
            exit = action;
            return this;
        }

        /**
         * 머무는 동안 반복해서 실행합니다.
         *
         * @param action 들어온 뒤 지난 틱을 받을 작업
         * @return 이 상태
         */
        public State<S> tick(LongConsumer action) {
            tick = action;
            return this;
        }

        /**
         * 시간이 지나면 다음 상태로 넘어갑니다.
         *
         * @param time 머물 시간
         * @param next 다음 상태
         * @return 이 상태
         */
        public State<S> after(Duration time, S next) {
            limit = Math.max(1, time.toMillis() / 50);
            timeout = next;
            return this;
        }

        /**
         * 조건이 참이 되면 다음 상태로 넘어갑니다. 여러 개면 먼저 적은 것을 먼저 확인합니다.
         *
         * @param condition 넘어갈 조건
         * @param next 다음 상태
         * @return 이 상태
         */
        public State<S> when(BooleanSupplier condition, S next) { return when(condition, () -> next); }

        /**
         * 조건이 참이 되면 그때 고른 상태로 넘어갑니다.
         *
         * @param condition 넘어갈 조건
         * @param next 다음 상태를 고를 함수
         * @return 이 상태
         */
        public State<S> when(BooleanSupplier condition, Supplier<S> next) {
            moves.add(new Move<>(condition, next));
            return this;
        }
    }
}
