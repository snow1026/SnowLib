package io.github.lumpq.snowlib.scheduler;

import java.time.Duration;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/**
 * 지정 execution context에서 작업을 예약하는 실행기입니다.
 *
 * <p>지연 및 반복 간격의 단위는 Minecraft tick입니다(일반적으로 초당 20 tick).
 * 비동기 실행기의 callback에서는 thread-safe하지 않은 Bukkit API에 접근하지 마세요.
 */
public interface SnowExecutor {
    /**
     * 작업을 가능한 가장 빠른 scheduler 시점에 한 번 실행합니다.
     *
     * @param task 실행할 작업
     * @return 취소 및 상태 조회 handle
     */
    SnowTask run(Runnable task);

    /**
     * 지정 tick만큼 지연한 뒤 작업을 한 번 실행합니다.
     *
     * @param delay 실행 전 지연 tick 수
     * @param task 실행할 작업
     * @return 취소 및 상태 조회 handle
     */
    SnowTask runLater(long delay, Runnable task);

    /**
     * 지정 tick 간격으로 작업을 반복 실행합니다.
     *
     * @param delay 첫 실행 전 지연 tick 수
     * @param period 반복 간격 tick 수
     * @param task 매 실행에 현재 task handle을 전달하는 callback; handle을 취소해 반복을 중단할 수 있음
     * @return 반복 작업 handle
     */
    SnowTask runTimer(long delay, long period, Consumer<SnowTask> task);

    /**
     * 시간이 지난 뒤 한 번 실행합니다.
     *
     * @param time 기다릴 시간. 50ms(1틱)보다 짧으면 다음 틱
     * @param task 실행할 작업
     * @return 취소할 수 있는 작업
     */
    default SnowTask after(Duration time, Runnable task) { return runLater(Math.max(1, time.toMillis() / 50), task); }

    /**
     * 정한 횟수만큼 반복합니다.
     *
     * @param times 횟수
     * @param every 간격
     * @param task 0부터 시작하는 순번을 받을 작업. 첫 번째는 다음 틱에 실행
     * @return 도중에 취소할 수 있는 작업
     */
    default SnowTask repeat(int times, Duration every, IntConsumer task) {
        int[] index = {0};
        return runTimer(1, Math.max(1, every.toMillis() / 50), current -> {
            if (index[0] < times) task.accept(index[0]++);
            if (index[0] >= times) current.cancel();
        });
    }

    /**
     * 정한 시간 동안 진행도를 전달합니다. 연출과 부드러운 움직임을 만들 때 씁니다.
     *
     * <pre>{@code
     * scheduler.entity(entity).during(Duration.ofSeconds(1), 1,
     *         progress -> entity.setGlowing(progress < 0.5), entity::remove);
     * }</pre>
     *
     * @param time 전체 시간
     * @param period 실행 간격(틱)
     * @param step 0보다 크고 1 이하인 진행도를 받을 작업. 마지막에는 항상 1
     * @param end 끝난 뒤 실행할 작업. 도중에 취소하면 실행하지 않음
     * @return 도중에 취소할 수 있는 작업
     */
    default SnowTask during(Duration time, long period, DoubleConsumer step, Runnable end) {
        long total = Math.max(1, time.toMillis() / 50);
        long each = Math.max(1, period);
        long[] passed = {0};
        return runTimer(1, each, current -> {
            passed[0] += each;
            boolean last = passed[0] >= total;
            if (last) current.cancel();
            step.accept(last ? 1 : (double) passed[0] / total);
            if (last) end.run();
        });
    }
}
