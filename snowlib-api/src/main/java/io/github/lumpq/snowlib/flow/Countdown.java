package io.github.lumpq.snowlib.flow;

import io.github.lumpq.snowlib.text.Numbers;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.entity.Player;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * 1초마다 줄어드는 카운트다운입니다. 도중에 멈추거나 시간을 늘릴 수 있습니다.
 *
 * <pre>{@code
 * Countdown.of(plugin, 10)
 *         .each(left -> SnowText.of("<yellow>" + left).broadcast())
 *         .at(3, () -> playWarning())
 *         .stopIf(() -> players.size() < 2, () -> broadcast("인원이 부족합니다"))
 *         .onEnd(this::startGame)
 *         .start();
 * }</pre>
 *
 * <p>콜백은 서버의 전역 스레드에서 실행됩니다. Folia에서 엔티티를 다루려면 {@link SnowScheduler#runOwned}를 쓰세요.
 */
public final class Countdown {
    private final Plugin plugin;
    private final Map<Integer, Runnable> marks = new HashMap<>();
    private IntConsumer each = left -> {};
    private Runnable end = () -> {};
    private BooleanSupplier stop = () -> false;
    private Runnable stopped = () -> {};
    private int left;
    private boolean paused;
    private SnowTask task;

    private Countdown(Plugin plugin, int seconds) {
        this.plugin = plugin;
        this.left = seconds;
    }

    /**
     * 카운트다운을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param seconds 셀 시간(초)
     * @return 시작 전의 카운트다운
     */
    public static Countdown of(Plugin plugin, int seconds) { return new Countdown(plugin, seconds); }

    /**
     * 1초마다 실행합니다. 시작할 때의 숫자부터 1까지 전달됩니다.
     *
     * @param action 남은 초를 받을 작업
     * @return 이 카운트다운
     */
    public Countdown each(IntConsumer action) {
        each = action;
        return this;
    }

    /**
     * 남은 시간이 정한 초일 때 실행합니다.
     *
     * @param seconds 남은 초
     * @param action 실행할 작업
     * @return 이 카운트다운
     */
    public Countdown at(int seconds, Runnable action) {
        marks.put(seconds, action);
        return this;
    }

    /**
     * 남은 시간을 1초마다 액션바에 보여 줍니다.
     *
     * @param players 볼 사람들. 매번 다시 구함
     * @param text MiniMessage 글; {@code <left>}는 남은 초, {@code <time>}은 {@code 1분 5초} 형식
     * @return 이 카운트다운
     */
    public Countdown show(Supplier<? extends Collection<? extends Player>> players, String text) {
        IntConsumer before = each;
        return each(seconds -> {
            before.accept(seconds);
            SnowText line = SnowText.of(text).with("left", seconds).with("time", Numbers.time(Duration.ofSeconds(seconds)));
            for (Player player : List.copyOf(players.get())) line.actionBar(player);
        });
    }

    /**
     * 끝까지 세면 실행합니다.
     *
     * @param action 실행할 작업
     * @return 이 카운트다운
     */
    public Countdown onEnd(Runnable action) {
        end = action;
        return this;
    }

    /**
     * 조건이 참이 되면 그만 셉니다. 1초마다 확인합니다.
     *
     * @param condition 그만둘 조건
     * @param action 그만둘 때 실행할 작업
     * @return 이 카운트다운
     */
    public Countdown stopIf(BooleanSupplier condition, Runnable action) {
        stop = condition;
        stopped = action;
        return this;
    }

    /**
     * 세기 시작합니다. 이미 세는 중이면 아무 일도 하지 않습니다.
     *
     * @return 이 카운트다운
     */
    public Countdown start() {
        if (running()) return this;
        task = SnowScheduler.of(plugin).global().runTimer(1, 20, current -> {
            if (paused) return;
            if (stop.getAsBoolean()) {
                current.cancel();
                stopped.run();
                return;
            }
            if (left <= 0) {
                current.cancel();
                end.run();
                return;
            }
            Runnable mark = marks.get(left);
            if (mark != null) mark.run();
            each.accept(left--);
        });
        return this;
    }

    /** 끝내기 작업을 실행하지 않고 그만둡니다. */
    public void cancel() { if (task != null) task.cancel(); }

    /**
     * 잠시 멈추거나 다시 셉니다.
     *
     * @param value 멈출지 여부
     */
    public void pause(boolean value) { paused = value; }

    /**
     * 남은 시간을 늘리거나 줄입니다.
     *
     * @param seconds 더할 초. 음수면 줄임
     */
    public void add(int seconds) { left = Math.max(0, left + seconds); }

    /**
     * 남은 시간을 반환합니다.
     *
     * @return 남은 초
     */
    public int left() { return left; }

    /**
     * 세는 중인지 확인합니다. 멈춰 둔 것도 세는 중으로 봅니다.
     *
     * @return 시작한 뒤 끝나지 않았으면 {@code true}
     */
    public boolean running() { return task != null && !task.isCancelled(); }
}
