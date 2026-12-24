package io.github.lumpq.snowlib.event;

/** 등록된 이벤트 handler 구독의 수명주기를 제어하는 handle입니다. */
@SuppressWarnings("unused")
public interface EventSubscription {
    /** handler 구독을 해제합니다. 여러 번 호출해도 안전합니다. */
    void unsubscribe();

    /**
     * 구독이 아직 활성 상태인지 확인합니다. 플러그인 비활성화로 Bukkit이 해제한 경우는 반영되지 않습니다.
     *
     * @return 활성 상태이면 {@code true}
     */
    boolean isActive();
}
