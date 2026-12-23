package io.github.lumpq.snowlib.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * SnowLibrary GUI에서 발생한 상단 인벤토리 클릭의 정보와 제어 기능입니다.
 *
 * @see SnowGui#set(int, io.github.lumpq.snowlib.item.SnowItem, java.util.function.Consumer)
 */
@SuppressWarnings("unused")
public interface GuiClick {
    /**
     * 클릭한 플레이어를 반환합니다.
     *
     * @return 이벤트를 발생시킨 플레이어
     */
    Player player();

    /**
     * 클릭한 GUI 슬롯의 인덱스를 반환합니다.
     *
     * @return 0 기반 슬롯 번호
     */
    int slot();

    /**
     * Bukkit click type을 반환합니다.
     *
     * @return 클릭 종류
     */
    ClickType type();

    /**
     * 원본 Bukkit click event를 반환합니다.
     *
     * @return 처리 중인 이벤트
     */
    InventoryClickEvent event();

    /**
     * 클릭 슬롯의 아이템을 반환합니다.
     *
     * @return 해당 슬롯의 아이템; 빈 슬롯이면 {@code null}
     */
    ItemStack clicked();

    /**
     * 이 클릭이 속한 session을 반환합니다.
     *
     * @return GUI session
     */
    GuiSession session();

    /**
     * 클릭이 왼쪽 버튼으로 발생했는지 확인합니다.
     *
     * @return 왼쪽 클릭이면 {@code true}
     */
    default boolean isLeft() { return type().isLeftClick(); }

    /**
     * 클릭이 오른쪽 버튼으로 발생했는지 확인합니다.
     *
     * @return 오른쪽 클릭이면 {@code true}
     */
    default boolean isRight() { return type().isRightClick(); }

    /**
     * 클릭에 shift 키가 포함되었는지 확인합니다.
     *
     * @return shift 클릭이면 {@code true}
     */
    default boolean isShift() { return type().isShiftClick(); }

    /** 현재 session의 GUI를 즉시 다시 렌더링합니다. */
    void refresh();

    /** 클릭 이벤트 처리 중 인벤토리 조작을 피하기 위해 다음 틱에 현재 창을 닫습니다. */
    void close();

    /** 다음 틱에 부모 GUI로 돌아갑니다. 부모가 없으면 동작하지 않습니다. */
    void back();

    /**
     * 다음 틱에 지정 GUI를 플레이어에게 엽니다.
     *
     * @param gui 열 GUI
     */
    void open(SnowGui gui);

    /** 현재 session을 다음 페이지로 이동하고 다시 렌더링합니다. */
    void nextPage();

    /** 현재 session을 이전 페이지로 이동하고 다시 렌더링합니다. */
    void prevPage();
}
