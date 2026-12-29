package io.github.lumpq.snowlib.platform.spigot;

import io.github.lumpq.snowlib.scheduler.SnowExecutor;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.function.Consumer;

final class SpigotScheduler implements SnowScheduler {
    private final Plugin plugin;

    SpigotScheduler(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public SnowExecutor global() {
        return executor(false);
    }

    @Override
    public SnowExecutor async() {
        return executor(true);
    }

    // Spigot은 리전 개념이 없어 메인 스레드에서 실행
    @Override
    public SnowExecutor region(Location location) {
        return global();
    }

    @Override
    public SnowExecutor entity(Entity entity) { return entity(entity, null); }

    @Override
    public SnowExecutor entity(Entity entity, Runnable retired) {
        SnowExecutor main = global();
        return new SnowExecutor() {
            public SnowTask run(Runnable task) { return main.run(() -> once(task)); }

            public SnowTask runLater(long delay, Runnable task) { return main.runLater(delay, () -> once(task)); }

            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
                return main.runTimer(delay, period, handle -> {
                    if (!gone(entity)) {
                        task.accept(handle);
                        return;
                    }
                    handle.cancel();
                    if (retired != null) retired.run();
                });
            }

            private void once(Runnable task) {
                if (!gone(entity)) task.run();
                else if (retired != null) retired.run();
            }
        };
    }

    /** 죽은 플레이어는 곧 부활하므로 나갔을 때만 사라진 것으로 봄 */
    private static boolean gone(Entity entity) { return entity instanceof Player player ? !player.isOnline() : entity.isDead(); }

    @Override
    public void cancelAll() {
        Bukkit.getScheduler().cancelTasks(plugin);
    }

    private SnowExecutor executor(boolean async) {
        var s = Bukkit.getScheduler();
        return new SnowExecutor() {
            public SnowTask run(Runnable task) {
                Handle handle = new Handle();
                handle.set(async ? s.runTaskAsynchronously(plugin, task) : s.runTask(plugin, task));
                return handle;
            }
            public SnowTask runLater(long delay, Runnable task) {
                Handle handle = new Handle();
                handle.set(async ? s.runTaskLaterAsynchronously(plugin, task, delay) : s.runTaskLater(plugin, task, delay));
                return handle;
            }
            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
                Handle handle = new Handle();
                Runnable body = () -> task.accept(handle);
                handle.set(async ? s.runTaskTimerAsynchronously(plugin, body, delay, period) : s.runTaskTimer(plugin, body, delay, period));
                return handle;
            }
        };
    }

    private static final class Handle implements SnowTask {
        private BukkitTask task;
        private boolean cancelled;

        synchronized void set(BukkitTask task) {
            this.task = task;
            if (cancelled) task.cancel();
        }

        public synchronized void cancel() {
            cancelled = true;
            if (task != null) task.cancel();
        }

        public synchronized boolean isCancelled() {
            return cancelled;
        }
    }
}
