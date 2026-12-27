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

    /** 전역 스레드에서 시작합니다. */
    public void start() { next(SnowScheduler.of(plugin).global(), 0); }

    /**
     * 엔티티를 소유한 스레드에서 시작합니다. 엔티티가 사라지면 멈춥니다.
     *
     * @param entity 엔티티
     */
    public void start(Entity entity) { next(SnowScheduler.of(plugin).entity(entity), 0); }

    private void next(SnowExecutor executor, int index) {
        if (index >= steps.size()) return;
        Step step = steps.get(index);
        Runnable run = () -> {
            if (until.getAsBoolean()) return;
            step.task().run();
            next(executor, index + 1);
        };
        if (step.pause() <= 0) executor.run(run);
        else executor.runLater(step.pause(), run);
    }
}
