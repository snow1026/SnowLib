package io.github.lumpq.snowlib.gui;

import io.github.lumpq.snowlib.item.SnowItem;

import java.util.List;
import java.util.function.Consumer;

/**
 * YAML GUI pagination에 표시할 동적 항목 목록 공급자입니다.
 * {@code SnowRegistry.guis().source(plugin, name, source)}로 등록하고 YAML의 {@code pagination.source}에서 이름으로 참조합니다.
 */
public interface GuiSource {
    /**
     * GUI 페이지에 표시할 아이템과 선택적 클릭 handler의 쌍입니다.
     *
     * @param item 페이지 슬롯에 렌더링할 item builder
     * @param onClick 해당 항목 클릭 시 실행할 handler; {@code null}이면 항목 전용 handler 없음
     */
    record Entry(SnowItem item, Consumer<GuiClick> onClick) {
        /**
         * 항목 클릭 handler 없이 페이지 item을 생성합니다.
         *
         * @param item 렌더링할 item builder
         * @return 클릭 handler가 없는 entry
         */
        public static Entry of(SnowItem item) {
            return new Entry(item, null);
        }
    }

    /**
     * 표시할 항목 목록을 반환합니다.
     *
     * <p>렌더링과 페이지 수 계산 중 여러 번 호출되므로 빠르게 반환해야 합니다. 파일이나 DB 조회 결과는 미리 캐시하세요.
     *
     * @return 페이지에 표시할 item entry 목록
     */
    List<Entry> entries();
}
