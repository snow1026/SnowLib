package io.github.lumpq.snowlib.flow;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * 비동기 작업과 서버 스레드 작업을 차례로 잇습니다. 데이터베이스나 웹 요청의 결과를 게임에 반영할 때 씁니다.
 *
 * <pre>{@code
 * Flow.async(plugin, () -> database.loadHomes(id))       // 비동기
 *         .entity(player, homes -> openMenu(player, homes)) // 플레이어의 스레드
 *         .onError(error -> SnowText.of("<red>불러오지 못했습니다").send(player));
 * }</pre>
 *
 * <p>오류를 처리하지 않으면 콘솔에 남기고 다음 단계는 실행하지 않습니다.
 *
 * @param <T> 이전 단계의 결과 타입
 */
public final class Flow<T> {
    private final Plugin plugin;
    private final CompletableFuture<T> future;
    private boolean handled;

    private Flow(Plugin plugin, CompletableFuture<T> future) {
        this.plugin = plugin;
        this.future = future;
        future.whenComplete((value, error) -> {
            // 이어진 단계가 있으면 그쪽에서 알림
            if (error != null && !handled) plugin.getLogger().log(Level.SEVERE, "이어진 작업을 실행하지 못했습니다.", unwrap(error));
        });
    }

    /**
     * 비동기로 값을 구하며 시작합니다. 이 안에서는 월드나 엔티티를 다루지 마세요.
     *
     * @param plugin 소유 플러그인
     * @param work 값을 구할 함수
     * @param <T> 값의 타입
     * @return 이어 붙일 수 있는 흐름
     */
    public static <T> Flow<T> async(Plugin plugin, Supplier<T> work) { return of(plugin, CompletableFuture.completedFuture(null)).async(ignored -> work.get()); }

    /**
     * 이미 있는 future에 이어 붙입니다.
     *
     * @param plugin 소유 플러그인
     * @param future 기다릴 작업
     * @param <T> 값의 타입
     * @return 이어 붙일 수 있는 흐름
     */
    public static <T> Flow<T> of(Plugin plugin, CompletableFuture<T> future) { return new Flow<>(plugin, future); }

    private <R> Flow<R> next(Consumer<Runnable> executor, Function<T, R> work) {
        handled = true;
        CompletableFuture<R> result = new CompletableFuture<>();
        Flow<R> next = new Flow<>(plugin, result);
        future.whenComplete((value, error) -> {
            if (error != null) {
                result.completeExceptionally(unwrap(error));
                return;
            }
            try {
                executor.accept(() -> {
                    try {
                        result.complete(work.apply(value));
                    } catch (Throwable thrown) {
                        result.completeExceptionally(thrown);
                    }
                });
            } catch (RuntimeException rejected) { // 플러그인이 꺼진 경우
                result.completeExceptionally(rejected);
            }
        });
        return next;
    }

    private static Throwable unwrap(Throwable error) { return error instanceof CompletionException && error.getCause() != null ? error.getCause() : error; }

    /**
     * 비동기로 이어서 실행합니다.
     *
     * @param work 이전 결과를 받아 다음 값을 구할 함수
     * @param <R> 다음 값의 타입
     * @return 다음 흐름
     */
    public <R> Flow<R> async(Function<T, R> work) { return next(task -> SnowScheduler.of(plugin).async().run(task), work); }

    /**
     * 서버의 전역 스레드에서 이어서 실행합니다.
     *
     * @param work 이전 결과를 받아 다음 값을 구할 함수
     * @param <R> 다음 값의 타입
     * @return 다음 흐름
     */
    public <R> Flow<R> map(Function<T, R> work) { return next(task -> SnowScheduler.of(plugin).global().run(task), work); }

    /**
     * 서버의 전역 스레드에서 결과를 씁니다.
     *
     * @param work 이전 결과를 받을 작업
     * @return 같은 결과를 이어 주는 흐름
     */
    public Flow<T> sync(Consumer<T> work) { return map(pass(work)); }

    /**
     * 엔티티의 스레드에서 결과를 씁니다. 엔티티가 사라졌으면 실행하지 않습니다.
     *
     * @param entity 대상 엔티티
     * @param work 이전 결과를 받을 작업
     * @return 같은 결과를 이어 주는 흐름
     */
    public Flow<T> entity(Entity entity, Consumer<T> work) { return next(task -> SnowScheduler.of(plugin).entity(entity).run(task), pass(work)); }

    private static <T> Function<T, T> pass(Consumer<T> work) {
        return value -> {
            work.accept(value);
            return value;
        };
    }

    /**
     * 앞의 어느 단계에서든 오류가 나면 전역 스레드에서 실행합니다. 마지막에 적으세요.
     *
     * @param handler 오류를 받을 작업
     * @return 이 흐름
     */
    public Flow<T> onError(Consumer<Throwable> handler) {
        handled = true;
        future.whenComplete((value, error) -> {
            if (error != null) SnowScheduler.of(plugin).global().run(() -> handler.accept(unwrap(error)));
        });
        return this;
    }

    /**
     * 결과를 future로 받습니다.
     *
     * @return 이 단계의 결과
     */
    public CompletableFuture<T> future() {
        handled = true;
        return future;
    }
}
