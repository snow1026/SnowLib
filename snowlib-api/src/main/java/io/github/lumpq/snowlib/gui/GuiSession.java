package io.github.lumpq.snowlib.gui;

import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.Map;

/**
 * GUI가 한 번 열렸을 때 생성되는 viewer별 상태입니다.
 *
 * <p>session data는 GUI 인스턴스가 아니라 이 창에만 속하므로, 같은 GUI를 연 플레이어끼리 값이 공유되지 않습니다.
 */
@SuppressWarnings("unused")
public interface GuiSession {
    /**
     * session을 연 플레이어를 반환합니다.
     *
     * @return 플레이어 context 없이 직접 build한 경우 {@code null}
     */
    Player viewer();

    /**
     * 이 session의 GUI 정의를 반환합니다.
     *
     * @return GUI builder
     */
    SnowGui gui();

    /**
     * 이 session에 연결된 Bukkit 인벤토리를 반환합니다.
     *
     * @return 현재 GUI inventory
     */
    Inventory inventory();

    /**
     * 현재 페이지 번호를 반환합니다.
     *
     * @return 0부터 시작하는 페이지 번호
     */
    int page();

    /**
     * 현재 페이지를 설정하고 새로 고칩니다. 요청 페이지는 유효 범위로 제한됩니다.
     * 제목에 {@code <page>}나 {@code <pages>}가 있으면 {@link #title(String)}을 지원하는 서버에서 함께 갱신됩니다.
     *
     * @param page 이동할 0 기반 페이지 번호
     */
    void page(int page);

    /**
     * 현재 목록 공급자 기준 전체 페이지 수를 반환합니다.
     *
     * @return pagination이 없으면 1, 그 외에는 항목 수와 슬롯 수로 계산한 페이지 수
     */
    int pageCount();

    /** 현재 session 인벤토리를 다시 렌더링합니다. */
    void refresh();

    /** viewer가 있는 경우 해당 GUI를 닫습니다. */
    void close();

    /**
     * onOpen, onClick 및 onClose handler 사이에서 값을 공유하는 session 범위 저장소입니다.
     *
     * @return 이 session에만 속하는 mutable 데이터 맵
     */
    Map<String, Object> data();

    /**
     * 창을 다시 열지 않고 제목을 바꿉니다. 아이템, 페이지와 {@link #data()}는 유지됩니다.
     *
     * <p>문자열은 MiniMessage로 해석하며 viewer 기준으로 placeholder를 적용하고, {@code <page>}, {@code <pages>}와
     * GUI에 지정한 변수도 사용할 수 있습니다. GUI 정의의 제목은 바뀌지 않으므로
     * 다음에 열 때는 원래 제목이 표시됩니다.
     *
     * <p>Paper·Folia 또는 26.1 이상의 서버에서만 동작합니다. 그 외 환경이거나 viewer가 없으면 아무 일도 하지 않습니다.
     *
     * @param mini 새 제목의 MiniMessage 템플릿
     */
    void title(String mini);
}
