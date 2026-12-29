package io.github.lumpq.snowlib.platform.paper;

import io.github.lumpq.snowlib.scheduler.SnowExecutor;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@SuppressWarnings("unused")
public class PaperScheduler implements SnowScheduler {
    public final Plugin plugin;

    protected PaperScheduler(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public SnowExecutor global() {
        var s = Bukkit.getGlobalRegionScheduler();
        return new SnowExecutor() {
            public SnowTask run(Runnable task) {
                return wrap(s.run(plugin, t -> task.run()));
            }
            public SnowTask runLater(long delay, Runnable task) {
                return wrap(s.runDelayed(plugin, t -> task.run(), ticks(delay)));
            }
            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
                return wrap(s.runAtFixedRate(plugin, t -> task.accept(wrap(t)), ticks(delay), ticks(period)));
            }
        };
    }

    @Override
    public SnowExecutor async() {
        var s = Bukkit.getAsyncScheduler();
        return new SnowExecutor() {
            public SnowTask run(Runnable task) {
                return wrap(s.runNow(plugin, t -> task.run()));
            }
            public SnowTask runLater(long delay, Runnable task) {
                return wrap(s.runDelayed(plugin, t -> task.run(), ticks(delay) * 50, TimeUnit.MILLISECONDS));
            }
            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
                return wrap(s.runAtFixedRate(plugin, t -> task.accept(wrap(t)), ticks(delay) * 50, ticks(period) * 50, TimeUnit.MILLISECONDS));
            }
        };
    }

    @Override
    public SnowExecutor region(Location location) {
        var s = Bukkit.getRegionScheduler();
        Location at = location.clone();
        return new SnowExecutor() {
            public SnowTask run(Runnable task) {
                return wrap(s.run(plugin, at, t -> task.run()));
            }
            public SnowTask runLater(long delay, Runnable task) {
                return wrap(s.runDelayed(plugin, at, t -> task.run(), ticks(delay)));
            }
            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
                return wrap(s.runAtFixedRate(plugin, at, t -> task.accept(wrap(t)), ticks(delay), ticks(period)));
            }
        };
    }

    @Override
    public SnowExecutor entity(Entity entity) { return entity(entity, null); }

    @Override
    public SnowExecutor entity(Entity entity, Runnable retired) { return entity instanceof Player player ? online(player, retired) : owned(entity, retired); }

    /** 나갈 때까지 이어지는 플레이어의 작업. 엔티티 스케줄러는 플레이어가 죽어서 사라지면 끝나 부활한 뒤에도 HUD와 상태가 멈추므로 쓰지 않음 */
    private SnowExecutor online(Player player, Runnable retired) {
        SnowExecutor main = global();
        return new SnowExecutor() {
            public SnowTask run(Runnable task) { return main.run(() -> once(task)); }

            public SnowTask runLater(long delay, Runnable task) { return main.runLater(delay, () -> once(task)); }

            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
                return main.runTimer(delay, period, handle -> {
                    if (player.isOnline()) {
                        task.accept(handle);
                        return;
                    }
                    handle.cancel();
                    if (retired != null) retired.run();
                });
            }

            private void once(Runnable task) {
                if (player.isOnline()) task.run();
                else if (retired != null) retired.run();
            }
        };
    }

    /** 엔티티가 있는 스레드에서 실행함 */
    protected final SnowExecutor owned(Entity entity, Runnable retired) {
        var s = entity.getScheduler();
        return new SnowExecutor() {
            public SnowTask run(Runnable task) {
                return accepted(s.run(plugin, t -> task.run(), retired));
            }
            public SnowTask runLater(long delay, Runnable task) {
                return accepted(s.runDelayed(plugin, t -> task.run(), retired, ticks(delay)));
            }
            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
                return accepted(s.runAtFixedRate(plugin, t -> task.accept(wrap(t)), retired, ticks(delay), ticks(period)));
            }
            // 이미 제거된 엔티티면 예약하지 않고 null을 돌려주며 retired도 부르지 않음
            private SnowTask accepted(ScheduledTask task) {
                if (task == null && retired != null) retired.run();
                return wrap(task);
            }
        };
    }

    @Override
    public void cancelAll() {
        Bukkit.getGlobalRegionScheduler().cancelTasks(plugin);
        Bukkit.getAsyncScheduler().cancelTasks(plugin);
    }

    // Folia는 0틱 지연을 허용하지 않음
    protected static long ticks(long value) {
        return Math.max(1, value);
    }

    // 엔티티가 이미 제거됐으면 task가 null
    protected static SnowTask wrap(ScheduledTask task) {
        return new SnowTask() {
            public void cancel() {
                if (task != null) task.cancel();
            }
            public boolean isCancelled() {
                return task == null || task.isCancelled();
            }
        };
    }
}
