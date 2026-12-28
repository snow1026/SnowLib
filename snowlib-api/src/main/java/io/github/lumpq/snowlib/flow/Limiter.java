package io.github.lumpq.snowlib.flow;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 너무 자주 일어나는 일을 줄입니다.
 *
 * <pre>{@code
 * private final Limiter saves = Limiter.of(this, Duration.ofSeconds(2));
 *
 * saves.debounce(player.getUniqueId(), () -> save(player)); // 2초 동안 조용하면 한 번 저장
 * saves.throttle("announce", () -> broadcast("..."));       // 2초에 한 번만 실행
 * }</pre>
 */
public final class Limiter {
    private final Plugin plugin;
    private final Duration time;
    private final Map<Object, SnowTask> waiting = new ConcurrentHashMap<>();
    private final Map<Object, Long> last = new ConcurrentHashMap<>();

    private Limiter(Plugin plugin, Duration time) {
        this.plugin = plugin;
        this.time = time;
    }

    /**
     * 간격을 정해 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param time 간격
     * @return 새 제한기
     */
    public static Limiter of(Plugin plugin, Duration time) { return new Limiter(plugin, time); }

    /**
     * 마지막으로 부른 뒤 간격만큼 조용하면 한 번 실행합니다. 연달아 바뀌는 값을 한 번만 저장할 때 씁니다.
     *
     * @param key 서로 다른 일을 구분하는 값
     * @param action 전역 스레드에서 실행할 작업
     */
    public void debounce(Object key, Runnable action) {
        waiting.compute(key, (ignored, old) -> {
            if (old != null) old.cancel();
            SnowTask[] mine = new SnowTask[1];
            mine[0] = SnowScheduler.of(plugin).global().runLater(Math.max(1, time.toMillis() / 50), () -> {
                waiting.remove(key, mine[0]);
                action.run();
            });
            return mine[0];
        });
    }

    /**
     * 간격 안에 다시 부르면 무시합니다.
     *
     * @param key 서로 다른 일을 구분하는 값
     * @param action 부른 스레드에서 바로 실행할 작업
     * @return 실행했으면 {@code true}
     */
    public boolean throttle(Object key, Runnable action) {
        long now = SnowTime.now();
        last.values().removeIf(at -> now - at >= time.toMillis());
        if (last.putIfAbsent(key, now) != null) return false;
        action.run();
        return true;
    }

    /**
     * 기다리는 작업을 취소합니다.
     *
     * @param key 취소할 일
     */
    public void cancel(Object key) {
        SnowTask task = waiting.remove(key);
        if (task != null) task.cancel();
    }
}
