package io.github.lumpq.snowlib.perf;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** 성능 측정의 구현입니다. 보통 {@link Perf}를 쓰세요. */
public interface SnowPerf {
    /** {@return 지금 재고 있는지} */
    boolean running();

    /**
     * 구간을 시작합니다.
     *
     * @param kind 종류
     * @param name 이름
     * @return 닫으면 끝나는 구간
     */
    Perf.Span open(String kind, String name);

    /**
     * 정해진 시간 동안 잽니다.
     *
     * @param length 시간
     * @return 결과
     */
    CompletableFuture<PerfReport> measure(Duration length);

    /** {@return 최근 5초의 초당 틱 수} */
    double tps();

    /** {@return 서버가 한 틱을 처리하는 평균 시간(밀리초); 서버가 알려 주지 않으면 {@code -1}} */
    double mspt();
}
