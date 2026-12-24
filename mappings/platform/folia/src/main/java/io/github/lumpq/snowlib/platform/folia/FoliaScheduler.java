package io.github.lumpq.snowlib.platform.folia;

import io.github.lumpq.snowlib.platform.paper.PaperScheduler;
import io.github.lumpq.snowlib.scheduler.SnowExecutor;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.CompletableFuture;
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
    public SnowExecutor entity(Entity entity, Runnable retired) {
        var scheduler = entity.getScheduler();
        return new SnowExecutor() {
            @Override
            public SnowTask run(Runnable task) {
                return wrap(scheduler.run(plugin, t -> task.run(), retired));
            }

            @Override
            public SnowTask runLater(long delay, Runnable task) {
                return wrap(scheduler.runDelayed(plugin, t -> task.run(), retired, ticks(delay)));
            }

            @Override
            public SnowTask runTimer(long delay, long period, Consumer<SnowTask> task) {
                return wrap(scheduler.runAtFixedRate(plugin, t -> task.accept(wrap(t)), retired, ticks(delay), ticks(period)));
            }
        };
    }

    // Folia에서는 동기 teleport가 막혀 있어 항상 비동기 이동
    @Override
    public CompletableFuture<Boolean> teleport(Entity entity, Location destination) {
        return entity.teleportAsync(destination);
    }
}
