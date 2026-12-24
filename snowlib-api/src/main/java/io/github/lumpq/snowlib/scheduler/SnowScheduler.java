package io.github.lumpq.snowlib.scheduler;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.CompletableFuture;

/**
 * 플러그인 소유의 플랫폼별 scheduler facade입니다.
 *
 * <p>Folia에서는 world/entity가 소유한 execution context를 선택해야 합니다. Paper와 Spigot에서는
 * 플랫폼 어댑터가 지원하는 범위에서 global 및 async 실행을 제공합니다. 플러그인 종료 시 이 객체의 작업은 정리됩니다.
 *
 * <pre>{@code
 * SnowScheduler scheduler = SnowScheduler.of(plugin);
 * scheduler.async().run(() -> {
 *     int coins = database.load(player.getUniqueId());
 *     scheduler.entity(player).run(() -> player.sendMessage("코인: " + coins));
 * });
 * }</pre>
 */
@SuppressWarnings("unused")
public interface SnowScheduler {
    /**
     * 지정 플러그인의 scheduler를 가져옵니다.
     *
     * @param owner 작업을 소유할 플러그인
     * @return 플랫폼별 scheduler facade
     */
    static SnowScheduler of(Plugin owner) {
        return SnowProvider.get().scheduler(owner);
    }

    /**
     * 서버 전역 tick context에서 실행하는 executor를 반환합니다.
     *
     * @return global executor
     */
    SnowExecutor global();

    /**
     * Bukkit 비동기 executor를 반환합니다.
     *
     * @return async executor
     */
    SnowExecutor async();

    /**
     * 위치가 속한 region에서 실행하는 executor를 반환합니다.
     *
     * @param location region을 결정할 위치
     * @return 해당 위치 실행기; 플랫폼에 region 개념이 없으면 global executor
     */
    SnowExecutor region(Location location);

    /**
     * 엔티티 소유 context에서 실행하는 executor를 반환합니다.
     *
     * <p>엔티티가 제거되면 예약된 작업은 실행되지 않습니다.
     *
     * @param entity 대상으로 삼을 엔티티
     * @return 해당 엔티티 실행기
     */
    SnowExecutor entity(Entity entity);

    /**
     * 플러그인의 예약 작업을 취소합니다. Bukkit scheduler에 직접 등록한 같은 플러그인의 작업도 포함될 수 있습니다.
     *
     * <p>Paper·Folia에서는 global과 async 작업만 취소합니다. region·entity 작업은 반환된 {@link SnowTask}로 직접 취소하세요.
     */
    void cancelAll();

    // ---- 아래는 Folia에서 의미가 있고, Paper/Spigot에서는 메인 스레드 기준의 기본 구현으로 동작 ----

    /**
     * 월드와 chunk 좌표로 region 실행기를 가져옵니다.
     *
     * <p>Folia에서는 지정 chunk의 region에서 실행합니다. Paper/Spigot의 기본 구현은 global executor입니다.
     *
     * @param world 대상 월드
     * @param chunkX chunk X 좌표
     * @param chunkZ chunk Z 좌표
     * @return 해당 region 실행기
     */
    default SnowExecutor region(World world, int chunkX, int chunkZ) {
        return global();
    }

    /**
     * 제거된 경우 별도 callback을 받을 수 있는 엔티티 executor를 반환합니다.
     *
     * <p>Folia 어댑터에서는 작업이 실행되기 전에 엔티티 scheduler가 retired 상태가 되면 callback을 호출합니다.
     * 다른 플랫폼의 기본 구현은 {@link #entity(Entity)}로 위임합니다.
     *
     * @param entity 대상 엔티티
     * @param retired 엔티티가 작업 실행 전에 retire될 때 처리할 callback
     * @return 엔티티 실행기
     */
    default SnowExecutor entity(Entity entity, Runnable retired) {
        return entity(entity);
    }

    /**
     * 현재 thread가 플랫폼의 global thread인지 확인합니다.
     *
     * @return global thread이면 {@code true}
     */
    default boolean isGlobalThread() {
        return Bukkit.isPrimaryThread();
    }

    /**
     * 현재 thread가 지정 엔티티를 안전하게 다룰 수 있는 소유 context인지 확인합니다.
     *
     * @param entity 검사할 엔티티
     * @return 현재 thread가 해당 엔티티를 소유하면 {@code true}
     */
    default boolean isOwned(Entity entity) {
        return Bukkit.isPrimaryThread();
    }

    /**
     * 현재 thread가 지정 위치를 안전하게 다룰 수 있는 소유 context인지 확인합니다.
     *
     * @param location 검사할 위치
     * @return 현재 thread가 해당 위치를 소유하면 {@code true}
     */
    default boolean isOwned(Location location) {
        return Bukkit.isPrimaryThread();
    }

    /**
     * 현재 thread가 엔티티를 소유하면 inline으로, 아니면 엔티티 executor에 작업을 예약합니다.
     *
     * @param entity 작업 대상 엔티티
     * @param task 실행할 작업
     */
    default void runOwned(Entity entity, Runnable task) {
        if (isOwned(entity)) task.run();
        else entity(entity).run(task);
    }

    /**
     * 현재 thread가 위치를 소유하면 inline으로, 아니면 위치 region executor에 작업을 예약합니다.
     *
     * @param location 작업 위치
     * @param task 실행할 작업
     */
    default void runOwned(Location location, Runnable task) {
        if (isOwned(location)) task.run();
        else region(location).run(task);
    }

    /**
     * 엔티티를 목적지로 이동시키고 성공 여부를 future로 반환합니다.
     *
     * <p>Folia에서는 비동기 teleport API를 사용합니다. 완료 callback은 entity-owned thread가 아닐 수 있으므로
     * 이후 엔티티를 다루려면 {@link #runOwned(Entity, Runnable)}을 사용하세요.
     *
     * @param entity 이동할 엔티티
     * @param destination 목적지 위치
     * @return teleport 성공 여부가 완료되는 future
     */
    default CompletableFuture<Boolean> teleport(Entity entity, Location destination) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        runOwned(entity, () -> result.complete(entity.teleport(destination)));
        return result;
    }
}
