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

    // 플레이어마다 스레드가 다르므로 메인 스레드로 모을 수 없음
    @Override
    public SnowExecutor entity(Entity entity, Runnable retired) { return owned(entity, retired); }

    // Folia에서는 동기 teleport가 막혀 있어 항상 비동기 이동
    @Override
    public CompletableFuture<Boolean> teleport(Entity entity, Location destination) {
        return entity.teleportAsync(destination);
    }
}
