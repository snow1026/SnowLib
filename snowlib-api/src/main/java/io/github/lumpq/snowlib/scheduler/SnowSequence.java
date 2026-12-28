package io.github.lumpq.snowlib.scheduler;

import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * 시간 순서대로 이어지는 일을 적는 도구입니다. 예약을 여러 겹으로 감쌀 필요가 없습니다.
 *
 * <pre>{@code
 * SnowSequence.of(plugin)
 *         .run(() -> SnowText.of("<yellow>준비").send(player))
 *         .repeat(3, Duration.ofSeconds(1), i -> SnowText.of("<red>" + (3 - i)).send(player))
 *         .run(() -> start(player))
 *         .start(player);
 * }</pre>
 */
public final class SnowSequence {
    private record Step(long pause, Runnable task) {}

    private final Plugin plugin;
    private final List<Step> steps = new ArrayList<>();
    private long wait;
    private BooleanSupplier until = () -> false;
    private Runnable end = () -> {};
    private boolean loop;

    private SnowSequence(Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 빈 순서를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @return 새 순서
     */
    public static SnowSequence of(Plugin plugin) { return new SnowSequence(plugin); }

    /**
     * 할 일을 추가합니다.
     *
     * @param task 할 일
     * @return 이 순서
     */
    public SnowSequence run(Runnable task) {
        steps.add(new Step(wait, task));
        wait = 0;
        return this;
    }

    /**
     * 다음 일까지 기다립니다.
     *
     * @param time 기다릴 시간
     * @return 이 순서
     */
    public SnowSequence delay(Duration time) {
        wait += Math.max(0, time.toMillis() / 50);
        return this;
    }

    /**
     * 같은 일을 간격을 두고 되풀이합니다. 마지막에도 간격만큼 기다립니다.
     *
     * @param times 횟수
     * @param every 간격
     * @param task 0부터 시작하는 번호를 받는 일
     * @return 이 순서
     */
    public SnowSequence repeat(int times, Duration every, IntConsumer task) {
        for (int i = 0; i < times; i++) {
            int index = i;
            run(() -> task.accept(index)).delay(every);
        }
        return this;
    }

    /**
     * 조건이 참이 되면 남은 일을 하지 않습니다.
     *
     * @param condition 일을 하기 전마다 확인할 조건
     * @return 이 순서
     */
    public SnowSequence stopIf(BooleanSupplier condition) {
        until = condition;
        return this;
    }

    /**
     * 마지막 일까지 마치면 실행합니다. 도중에 멈추면 실행하지 않습니다.
     *
     * @param task 할 일
     * @return 이 순서
     */
    public SnowSequence onEnd(Runnable task) {
        end = task;
        return this;
    }

    /**
     * 끝나면 처음부터 되풀이합니다. {@link #stopIf}나 {@link SnowTask#cancel()}로 멈춥니다.
     *
     * @return 이 순서
     */
    public SnowSequence loop() {
        loop = true;
        return this;
    }

    /**
     * 전역 스레드에서 시작합니다.
     *
     * @return 도중에 멈출 수 있는 작업
     */
    public SnowTask start() { return start(SnowScheduler.of(plugin).global()); }

    /**
     * 엔티티를 소유한 스레드에서 시작합니다. 엔티티가 사라지면 멈춥니다.
     *
     * @param entity 엔티티
     * @return 도중에 멈출 수 있는 작업
     */
    public SnowTask start(Entity entity) { return start(SnowScheduler.of(plugin).entity(entity)); }

    private SnowTask start(SnowExecutor executor) {
        Running running = new Running();
        next(executor, 0, running);
        return running;
    }

    /** 다음 일을 예약할 때마다 바뀌는 작업을 하나로 보이게 함 */
    private static final class Running implements SnowTask {
        private volatile boolean cancelled;
        private volatile SnowTask current;

        @Override
        public void cancel() {
            cancelled = true;
            SnowTask task = current;
            if (task != null) task.cancel();
        }

        @Override
        public boolean isCancelled() { return cancelled; }
    }

    private void next(SnowExecutor executor, int index, Running running) {
        boolean last = index >= steps.size();
        // 되풀이할 때는 한 틱에 끝없이 돌지 않게 마지막에 최소 한 틱을 둠
        long pause = last ? wait : steps.get(index).pause();
        Runnable run = () -> {
            if (running.cancelled || until.getAsBoolean()) return;
            if (!last) {
                steps.get(index).task().run();
                if (!running.cancelled) next(executor, index + 1, running);
                return;
            }
            end.run();
            if (loop && !running.cancelled && !steps.isEmpty()) next(executor, 0, running);
        };
        if (last && !loop && pause <= 0) {
            run.run();
            return;
        }
        running.current = pause <= 0 && !last ? executor.run(run) : executor.runLater(Math.max(1, pause), run);
    }
}
