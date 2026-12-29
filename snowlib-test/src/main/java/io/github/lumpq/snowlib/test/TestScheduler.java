package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.scheduler.SnowExecutor;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** SnowTest의 틱에 맞춰 모든 작업을 시험 스레드에서 차례로 실행함. 비동기 작업도 순서가 늘 같음 */
final class TestScheduler implements SnowScheduler {
    /** 모든 플러그인의 작업 */
    static final class Clock {
        private final List<Job> jobs = new ArrayList<>();
        private long now;

        synchronized void add(Job job) { jobs.add(job); }

        void tick() {
            List<Job> due;
            List<Runnable> retired = new ArrayList<>();
            synchronized (this) {
                now++;
                jobs.removeIf(job -> {
                    if (job.cancelled) return true;
                    if (job.entity == null || job.entity.isValid()) return false;
                    if (job.retired != null) retired.add(job.retired);
                    return true;
                });
                due = jobs.stream().filter(job -> job.next <= now).toList();
            }
            retired.forEach(Runnable::run);
            for (Job job : due) {
                if (job.cancelled) continue;
                if (job.period <= 0) job.cancelled = true;
                else job.next = now + job.period;
                try {
                    job.action.accept(job);
                } catch (RuntimeException | Error e) {
                    throw new AssertionError(job.plugin.getName() + "이(가) 예약한 작업에서 오류가 났습니다: " + e, e);
                }
            }
        }

        synchronized void cancel(Plugin plugin) { jobs.stream().filter(job -> job.plugin == plugin).forEach(Job::cancel); }
    }

    private static final class Job implements SnowTask {
        final Plugin plugin;
        final Entity entity;
        final long period;
        final Consumer<SnowTask> action;
        long next;
        volatile boolean cancelled;
        final Runnable retired;

        Job(Plugin plugin, Entity entity, long next, long period, Consumer<SnowTask> action, Runnable retired) {
            this.retired = retired;
            this.plugin = plugin;
            this.entity = entity;
            this.next = next;
            this.period = period;
            this.action = action;
        }

        @Override public void cancel() { cancelled = true; }

        @Override public boolean isCancelled() { return cancelled; }
    }

    private final Plugin plugin;
    private final Clock clock;

    TestScheduler(Plugin plugin, Clock clock) {
        this.plugin = plugin;
        this.clock = clock;
    }

    private SnowExecutor executor(Entity entity) { return executor(entity, null); }

    private SnowExecutor executor(Entity entity, Runnable retired) {
        return new SnowExecutor() {
            private SnowTask add(long delay, long period, Consumer<SnowTask> action) {
                Job job = new Job(plugin, entity, clock.now + Math.max(1, delay), period, action, retired);
                clock.add(job);
                return job;
            }

            @Override public SnowTask run(Runnable task) { return add(1, 0, job -> task.run()); }

            @Override public SnowTask runLater(long delay, Runnable task) { return add(delay, 0, job -> task.run()); }

            @Override public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) { return add(delay, Math.max(1, period), task); }
        };
    }

    @Override public SnowExecutor global() { return executor(null); }

    @Override public SnowExecutor async() { return executor(null); }

    @Override public SnowExecutor region(Location location) { return executor(null); }

    @Override public SnowExecutor entity(Entity entity) { return executor(entity); }

    @Override public SnowExecutor entity(Entity entity, Runnable retired) { return executor(entity, retired); }

    @Override public boolean isOwned(Entity entity) { return true; }

    @Override public boolean isOwned(Location location) { return true; }

    @Override public void cancelAll() { clock.cancel(plugin); }
}
