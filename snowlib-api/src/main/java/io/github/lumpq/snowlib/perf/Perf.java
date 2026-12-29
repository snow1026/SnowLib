package io.github.lumpq.snowlib.perf;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * 어떤 기능이 서버의 시간을 얼마나 쓰는지 잽니다. 기술, HUD, 몹, 액션과 {@code SnowScheduler}, {@code SnowEvents}, 명령어, GUI로 실행한 코드는 알아서 재며,
 * 콘솔이나 게임에서 {@code /snowlib perf}로 볼 수 있습니다.
 *
 * <pre>{@code
 * Perf.time(plugin, "길 찾기", () -> findPath(mob));       // 내 코드의 구간을 따로 보기
 *
 * try (Perf.Span span = Perf.span(plugin, "저장")) { ... }
 *
 * Perf.measure(Duration.ofSeconds(10)).thenAccept(report -> getLogger().info("한 틱에 " + report.perTick() + "ms"));
 * }</pre>
 *
 * <p>재지 않는 동안에는 거의 비용이 없으므로 코드에 그대로 남겨 두어도 됩니다.
 */
@SuppressWarnings("unused")
public final class Perf {
    private Perf() {}

    /** 재고 있는 구간입니다. 시작한 스레드에서 닫으세요. */
    public interface Span extends AutoCloseable {
        @Override
        void close();
    }

    private static SnowPerf access() { return SnowProvider.get().perf(); }

    /** {@return 지금 재고 있는지} */
    public static boolean running() { return access().running(); }

    /**
     * 구간을 시작합니다. {@code try}와 함께 쓰세요.
     *
     * @param plugin 플러그인
     * @param name 구간의 이름
     * @return 닫으면 끝나는 구간
     */
    public static Span span(Plugin plugin, String name) { return access().open("plugin", plugin.getName() + " " + name); }

    /**
     * 작업에 걸린 시간을 잽니다.
     *
     * @param plugin 플러그인
     * @param name 구간의 이름
     * @param action 바로 실행할 작업
     */
    public static void time(Plugin plugin, String name, Runnable action) {
        try (Span ignored = span(plugin, name)) {
            action.run();
        }
    }

    /**
     * 작업에 걸린 시간을 재고 결과를 돌려줍니다.
     *
     * @param plugin 플러그인
     * @param name 구간의 이름
     * @param action 바로 실행할 작업
     * @param <T> 결과의 타입
     * @return 작업의 결과
     */
    public static <T> T time(Plugin plugin, String name, Supplier<T> action) {
        try (Span ignored = span(plugin, name)) {
            return action.get();
        }
    }

    /**
     * 정해진 시간 동안 모든 구간을 잽니다. 여러 번 불러도 따로 잽니다.
     *
     * @param length 시간
     * @return 결과
     */
    public static CompletableFuture<PerfReport> measure(Duration length) { return access().measure(length); }

    /** {@return 최근 5초의 초당 틱 수. 많아야 20} */
    public static double tps() { return access().tps(); }

    /** {@return 서버가 한 틱을 처리하는 평균 시간(밀리초). 50을 넘으면 느려짐. Spigot과 Folia처럼 서버가 알려 주지 않으면 {@code -1}} */
    public static double mspt() { return access().mspt(); }
}
