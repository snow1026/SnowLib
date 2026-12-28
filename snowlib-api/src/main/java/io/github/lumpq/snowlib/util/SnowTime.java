package io.github.lumpq.snowlib.util;

import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * 대기시간, 상태, 보호막처럼 시간이 지나면 끝나는 기능이 읽는 시계입니다.
 *
 * <p>서버에서는 실제 시각과 같습니다. 시험할 때는 {@code snowlib-test}가 이 시계를 바꿔, 기다리지 않고도 시간이 지난 뒤를
 * 확인할 수 있게 합니다. 시간에 기대는 기능을 만들 때 {@link System#currentTimeMillis()} 대신 {@link #now()}를 쓰면 같은 방법으로
 * 시험할 수 있습니다.
 */
public final class SnowTime {
    private static volatile LongSupplier source = System::currentTimeMillis;

    private SnowTime() {}

    /**
     * 지금 시각을 구합니다.
     *
     * @return 1970년부터 지난 밀리초
     */
    public static long now() { return source.getAsLong(); }

    /**
     * 시계를 바꿉니다. 시험에서만 쓰세요.
     *
     * @param clock 밀리초를 돌려주는 시계; {@code null}이면 실제 시각으로 되돌림
     */
    public static void source(LongSupplier clock) { source = Objects.requireNonNullElse(clock, System::currentTimeMillis); }
}
