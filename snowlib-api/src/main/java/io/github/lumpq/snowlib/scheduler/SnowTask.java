package io.github.lumpq.snowlib.scheduler;

/** SnowLibrary scheduler에 등록된 작업의 취소 및 상태 조회 handle입니다. */
@SuppressWarnings("unused")
public interface SnowTask {
    /** 작업을 취소합니다. 이미 실행되었거나 완료된 단발 작업에는 효과가 없을 수 있습니다. */
    void cancel();

    /**
     * scheduler가 작업을 취소된 상태로 보고하는지 확인합니다. 단발 작업의 완료 여부와는 별개입니다.
     *
     * @return 작업이 취소된 상태이면 {@code true}
     */
    boolean isCancelled();
}
