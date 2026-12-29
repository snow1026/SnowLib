package io.github.lumpq.snowlib.platform.folia;

import io.github.lumpq.snowlib.platform.paper.PaperScheduler;
import io.github.lumpq.snowlib.scheduler.SnowExecutor;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

@SuppressWarnings("unused")
public final class FoliaScheduler extends PaperScheduler {
    public FoliaScheduler(Plugin plugin) {
        super(plugin);
    }

    @Override
    public boolean isGlobalThread() {
        return Bukkit.isGlobalTickThread();
    }

    @Override
    public boolean isOwned(Entity entity) {
        return Bukkit.isOwnedByCurrentRegion(entity);
    }

    @Override
    public boolean isOwned(Location location) {
        return Bukkit.isOwnedByCurrentRegion(location);
    }

    @Override
    public SnowExecutor region(World world, int chunkX, int chunkZ) {
        var scheduler = Bukkit.getRegionScheduler();
        return new SnowExecutor() {
            @Override
            public SnowTask run(Runnable task) {
                return wrap(scheduler.run(plugin, world, chunkX, chunkZ, t -> task.run()));
            }

            @Override
            public SnowTask runLater(long delay, Runnable task) {
                return wrap(scheduler.runDelayed(plugin, world, chunkX, chunkZ, t -> task.run(), ticks(delay)));
            }

            @Override
            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
                return wrap(scheduler.runAtFixedRate(plugin, world, chunkX, chunkZ, t -> task.accept(wrap(t)), ticks(delay), ticks(period)));
            }
        };
    }

    @Override
    public SnowExecutor entity(Entity entity, Runnable retired) { return entity instanceof Player player ? online(player, retired) : owned(entity, retired); }

    /**
     * 나갈 때까지 이어지는 플레이어의 작업. 엔티티 스케줄러의 작업은 플레이어가 죽어서 사라지면 끝나므로, 전역 스레드에서 시간을 재고 그때마다 플레이어의 스레드로 넘김.
     * 죽어 있는 동안에는 받아 줄 스레드가 없어 쉬었다가 부활하면 이어짐
     */
    private SnowExecutor online(Player player, Runnable retired) {
        SnowExecutor clock = global();
        return new SnowExecutor() {
            @Override
            public SnowTask run(Runnable task) { return runLater(1, task); }

            @Override
            public SnowTask runLater(long delay, Runnable task) {
                return repeat(delay, 1, handle -> {
                    handle.cancel();
                    task.run();
                });
            }

            @Override
            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) { return repeat(delay, period, task); }

            private SnowTask repeat(long delay, long period, Consumer<SnowTask> task) {
                AtomicBoolean waiting = new AtomicBoolean(); // 넘긴 작업이 아직 돌지 않았음
                return clock.runTimer(delay, period, handle -> {
                    if (!player.isOnline()) {
                        handle.cancel();
                        if (retired != null) retired.run();
                        return;
                    }
                    if (!waiting.compareAndSet(false, true)) return;
                    var given = player.getScheduler().run(plugin, now -> {
                        waiting.set(false);
                        if (!handle.isCancelled()) task.accept(handle);
                    }, () -> waiting.set(false));
                    if (given == null) waiting.set(false);
                });
            }
        };
    }

    // Folia에서는 동기 teleport가 막혀 있어 항상 비동기 이동
    @Override
    public CompletableFuture<Boolean> teleport(Entity entity, Location destination) {
        return entity.teleportAsync(destination);
    }
}
