package io.github.lumpq.snowlib.combat;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * 몹을 차례로 보내고, 모두 잡으면 다음으로 넘어가는 웨이브입니다.
 *
 * <pre>{@code
 * Waves.of(plugin, 10)
 *         .rest(Duration.ofSeconds(5))
 *         .spawn(wave -> spawnZombies(3 + wave * 2, Growth.compound(20, 12).at(wave)))
 *         .onStart(wave -> broadcast("웨이브 " + wave))
 *         .onDone(() -> broadcast("모두 막아냈습니다!"))
 *         .start();
 * }</pre>
 */
public final class Waves {
    private final Plugin plugin;
    private final int count;
    private final List<LivingEntity> alive = new ArrayList<>();
    private IntFunction<? extends List<? extends LivingEntity>> spawn = wave -> List.of();
    private IntConsumer begin = wave -> {};
    private IntConsumer cleared = wave -> {};
    private Runnable done = () -> {};
    private long rest = 100;
    private long limit = Long.MAX_VALUE;
    private int wave;
    private long wait;
    private long ticks;
    private SnowTask task;

    private Waves(Plugin plugin, int count) {
        this.plugin = plugin;
        this.count = count;
    }

    /**
     * 웨이브를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param count 웨이브의 수. {@link Integer#MAX_VALUE}면 멈출 때까지
     * @return 시작 전의 웨이브
     */
    public static Waves of(Plugin plugin, int count) { return new Waves(plugin, count); }

    /**
     * 몹을 소환할 방법을 정합니다. 전역 스레드에서 부릅니다.
     *
     * @param spawner 1부터 시작하는 번호를 받아 소환한 몹을 반환할 함수
     * @return 이 웨이브
     */
    public Waves spawn(IntFunction<? extends List<? extends LivingEntity>> spawner) {
        spawn = spawner;
        return this;
    }

    /**
     * 웨이브 사이의 쉬는 시간을 정합니다. 기본값은 5초입니다.
     *
     * @param time 쉬는 시간
     * @return 이 웨이브
     */
    public Waves rest(Duration time) {
        rest = Math.max(1, time.toMillis() / 50);
        return this;
    }

    /**
     * 다 잡지 못해도 시간이 지나면 다음 웨이브를 보냅니다.
     *
     * @param time 한 웨이브의 최대 시간
     * @return 이 웨이브
     */
    public Waves limit(Duration time) {
        limit = time.toMillis() / 50;
        return this;
    }

    /**
     * 웨이브가 시작될 때 실행합니다.
     *
     * @param action 번호를 받을 작업
     * @return 이 웨이브
     */
    public Waves onStart(IntConsumer action) {
        begin = action;
        return this;
    }

    /**
     * 한 웨이브의 몹을 모두 잡으면 실행합니다.
     *
     * @param action 번호를 받을 작업
     * @return 이 웨이브
     */
    public Waves onClear(IntConsumer action) {
        cleared = action;
        return this;
    }

    /**
     * 마지막 웨이브까지 끝나면 실행합니다.
     *
     * @param action 할 일
     * @return 이 웨이브
     */
    public Waves onDone(Runnable action) {
        done = action;
        return this;
    }

    /**
     * 시작합니다. 첫 웨이브는 쉬는 시간 뒤에 나옵니다.
     *
     * @return 이 웨이브
     */
    public Waves start() {
        stop(false);
        wave = 0;
        wait = rest;
        task = SnowScheduler.of(plugin).global().runTimer(1, 5, timer -> tick());
        return this;
    }

    private void tick() {
        if (wait > 0) {
            if ((wait -= 5) > 0) return;
            wave++;
            ticks = 0;
            begin.accept(wave);
            alive.clear();
            alive.addAll(spawn.apply(wave));
            return;
        }
        ticks += 5;
        alive.removeIf(mob -> mob.isDead() || !mob.isValid());
        boolean clear = alive.isEmpty();
        if (!clear && ticks < limit) return;
        if (clear) cleared.accept(wave);
        if (wave < count) {
            wait = rest;
        } else if (clear) {
            task.cancel();
            done.run();
        }
    }

    /**
     * 그만둡니다.
     *
     * @param removeMobs 남은 몹을 없앨지 여부
     */
    public void stop(boolean removeMobs) {
        if (task != null) task.cancel();
        if (removeMobs) alive.forEach(mob -> SnowScheduler.of(plugin).runOwned(mob, mob::remove));
        alive.clear();
    }

    /** {@return 지금 웨이브의 번호. 시작하기 전이면 0} */
    public int wave() { return wave; }

    /** {@return 남은 몹의 수} */
    public int left() { return (int) alive.stream().filter(mob -> !mob.isDead()).count(); }
}
