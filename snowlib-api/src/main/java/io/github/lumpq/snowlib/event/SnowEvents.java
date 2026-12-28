package io.github.lumpq.snowlib.event;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * listener 클래스를 직접 작성하지 않고 Bukkit 이벤트를 람다로 구독하는 정적 편의 API입니다.
 * 등록된 이벤트 listener는 지정 플러그인 소유이며 플러그인 비활성화 시 Bukkit이 해제합니다.
 */
@SuppressWarnings("unused")
public interface SnowEvents {
    /**
     * 이벤트 구독 옵션을 구성할 builder를 생성합니다.
     *
     * @param plugin 구독 소유 플러그인
     * @param type 이벤트 클래스
     * @param <E> 이벤트 타입
     * @return 이벤트 builder
     */
    static <E extends Event> EventBuilder<E> on(Plugin plugin, Class<E> type) {
        return SnowProvider.get().listen(plugin, type);
    }

    /**
     * 기본 설정으로 이벤트 handler를 바로 등록합니다.
     *
     * @param plugin 구독 소유 플러그인
     * @param type 이벤트 클래스
     * @param handler 이벤트 처리 함수
     * @param <E> 이벤트 타입
     * @return 수동 해제에 사용할 구독 handle
     */
    static <E extends Event> EventSubscription on(Plugin plugin, Class<E> type, Consumer<E> handler) {
        return on(plugin, type).handle(handler);
    }

    /**
     * 조건에 맞는 이벤트가 일어날 때까지 기다립니다. 다음 행동을 한 번만 받으면 될 때 씁니다.
     *
     * <pre>{@code
     * SnowText.of("<yellow>보호할 상자를 클릭하세요").send(player);
     * SnowEvents.waitFor(plugin, PlayerInteractEvent.class, event -> event.getPlayer() == player && event.hasBlock(), Duration.ofSeconds(20))
     *         .thenAccept(found -> found.ifPresentOrElse(event -> protect(event.getClickedBlock()), () -> tooLate(player)));
     * }</pre>
     *
     * @param plugin 구독 소유 플러그인
     * @param type 이벤트 클래스
     * @param filter 기다릴 조건
     * @param timeout 최대로 기다릴 시간
     * @param <E> 이벤트 타입
     * @return 이벤트; 시간이 지나면 빈 값. 이벤트가 일어난 스레드에서 완료됨
     */
    static <E extends Event> CompletableFuture<Optional<E>> waitFor(Plugin plugin, Class<E> type, Predicate<E> filter, Duration timeout) {
        CompletableFuture<Optional<E>> result = new CompletableFuture<>();
        EventSubscription subscription = on(plugin, type).filter(filter).once().handle(event -> result.complete(Optional.of(event)));
        SnowScheduler.of(plugin).global().after(timeout, () -> {
            subscription.unsubscribe();
            result.complete(Optional.empty());
        });
        return result;
    }
}
