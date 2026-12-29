package io.github.lumpq.snowlib.core.perf;

import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.scheduler.SnowExecutor;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** 실행하는 작업의 시간을 플러그인과 클래스별로 잼 */
public record TimedScheduler(SnowScheduler real, String owner) implements SnowScheduler {
    private record Timed(SnowExecutor real, String owner) implements SnowExecutor {
        private Runnable wrap(Runnable task) {
            return () -> {
                if (!PerfImpl.on()) {
                    task.run();
                    return;
                }
                try (Perf.Span ignored = PerfImpl.span("task", owner + " " + PerfImpl.origin(task))) {
                    task.run();
                }
            };
        }

        @Override
        public SnowTask run(Runnable task) { return real.run(wrap(task)); }

        @Override
        public SnowTask runLater(long delay, Runnable task) { return real.runLater(delay, wrap(task)); }

        @Override
        public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
            return real.runTimer(delay, period, handle -> {
                if (!PerfImpl.on()) {
                    task.accept(handle);
                    return;
                }
                try (Perf.Span ignored = PerfImpl.span("task", owner + " " + PerfImpl.origin(task))) {
                    task.accept(handle);
                }
            });
        }
    }

    private SnowExecutor timed(SnowExecutor executor) { return new Timed(executor, owner); }

    @Override
    public SnowExecutor global() { return timed(real.global()); }

    @Override
    public SnowExecutor async() { return timed(real.async()); }

    @Override
    public SnowExecutor region(Location location) { return timed(real.region(location)); }

    @Override
    public SnowExecutor region(World world, int chunkX, int chunkZ) { return timed(real.region(world, chunkX, chunkZ)); }

    @Override
    public SnowExecutor entity(Entity entity) { return timed(real.entity(entity)); }

    @Override
    public SnowExecutor entity(Entity entity, Runnable retired) { return timed(real.entity(entity, retired)); }

    @Override
    public void cancelAll() { real.cancelAll(); }

    @Override
    public boolean isGlobalThread() { return real.isGlobalThread(); }

    @Override
    public boolean isOwned(Entity entity) { return real.isOwned(entity); }

    @Override
    public boolean isOwned(Location location) { return real.isOwned(location); }

    @Override
    public CompletableFuture<Boolean> teleport(Entity entity, Location destination) { return real.teleport(entity, destination); }
}
