package io.github.lumpq.snowlib.event;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

import java.util.function.Consumer;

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
}
