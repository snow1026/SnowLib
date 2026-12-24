package io.github.lumpq.snowlib.event;

import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Bukkit 이벤트를 람다 handler에 연결하기 위한 설정 builder입니다.
 *
 * <p>최종적으로 {@link #handle(Consumer)}를 호출해야 구독이 등록됩니다. 등록된 handler는 소유 플러그인에 연결됩니다.
 *
 * @param <E> 수신할 Bukkit 이벤트 타입
 */
@SuppressWarnings("unused")
public interface EventBuilder<E extends Event> {
    /**
     * Bukkit 우선순위를 지정합니다.
     *
     * @param priority 이벤트 실행 우선순위
     * @return fluent builder
     */
    EventBuilder<E> priority(EventPriority priority);

    /**
     * 취소된 이벤트를 받지 않도록 설정합니다.
     *
     * @return fluent builder
     */
    EventBuilder<E> ignoreCancelled();

    /**
     * handler 호출 전에 적용할 조건을 추가합니다. 여러 조건은 모두 참이어야 handler를 실행합니다.
     *
     * @param filter 이벤트를 받을지 판별하는 조건; {@code false}이면 이번 이벤트를 건너뜀
     * @return fluent builder
     */
    EventBuilder<E> filter(Predicate<E> filter);

    /**
     * handler가 처음 실행되기 직전에 구독을 해제하도록 설정합니다.
     *
     * @return fluent builder
     */
    EventBuilder<E> once();

    /**
     * 이벤트 handler를 등록합니다.
     *
     * @param handler 이벤트 처리 함수
     * @return 구독을 수동 해제하고 활성 여부를 확인할 수 있는 handle
     */
    EventSubscription handle(Consumer<E> handler);
}
