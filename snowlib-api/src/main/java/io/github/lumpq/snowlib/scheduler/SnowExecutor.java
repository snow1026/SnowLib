package io.github.lumpq.snowlib.scheduler;

import java.util.function.Consumer;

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
}
