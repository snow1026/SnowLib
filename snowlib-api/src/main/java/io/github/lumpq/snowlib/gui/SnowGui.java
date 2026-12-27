package io.github.lumpq.snowlib.gui;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.component.SnowComponent;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.GuiTexture;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.*;

/**
 * 플레이어별로 렌더링되는 Bukkit 인벤토리 GUI builder입니다.
 *
 * <p>{@link #slot(int, int)}에서 행과 열은 1부터 시작하지만 일반 슬롯 인덱스는 0부터 시작합니다.
 * 레이아웃 연산은 호출 순서대로 적용되며 뒤에 추가한 연산이 앞선 배치를 덮습니다.
 * 제목은 inventory를 만들 때, 아이템은 열거나 새로 고칠 때 viewer context 기준으로 처리합니다.
 *
 * <pre>{@code
 * SnowGui.of(plugin, "<gold>상점 <page>/<pages>")
 *         .rows(6)
 *         .border(SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" "))
 *         .paginate(() -> products, SnowGui.area(10, 43),
 *                 (viewer, product) -> product.icon(),
 *                 (click, product) -> product.buy(click.player()))
 *         .prevPage(45, SnowItem.of(Material.ARROW).name("이전"))
 *         .nextPage(53, SnowItem.of(Material.ARROW).name("다음"))
 *         .open(player);
 * }</pre>
 *
 * <p>하나의 GUI를 여러 플레이어에게 열 수 있으며, 페이지와 data는 창마다 별도의 {@link GuiSession}에 보관됩니다.
 * 이 객체는 가변이므로 변형을 만들려면 {@link #copy()}를 사용하세요. 이미 열린 창에는 {@link #refreshAll()} 후에 반영됩니다.
 */
@SuppressWarnings("unused")
public interface SnowGui extends SnowComponent<SnowGui, Inventory> {
    /**
     * 제목으로 새 chest GUI builder를 생성합니다.
     *
     * @param plugin GUI와 예약 갱신 작업의 소유 플러그인
     * @param title MiniMessage 제목 템플릿
     * @return 새 GUI builder
     */
    static SnowGui of(Plugin plugin, String title) {
        return SnowProvider.get().gui(plugin, title);
    }

    /**
     * 1부터 시작하는 행·열 좌표를 0부터 시작하는 chest 슬롯으로 변환합니다.
     *
     * @param row 행 번호(1부터 시작)
     * @param column 열 번호(1부터 시작, 최대 9)
     * @return 0부터 시작하는 슬롯 번호
     */
    static int slot(int row, int column) {
        return (row - 1) * 9 + (column - 1);
    }

    /**
     * 두 chest 슬롯을 양 끝점으로 하는 사각형을 행 우선 순서로 펼칩니다.
     *
     * <p>좌상단 slot은 우하단 slot보다 앞에 위치해야 하며 양 끝 슬롯을 모두 포함합니다.
     *
     * @param topLeft 사각형 좌상단 슬롯
     * @param bottomRight 사각형 우하단 슬롯
     * @return 영역에 속하는 0 기반 슬롯 배열
     */
    static int[] area(int topLeft, int bottomRight) {
        List<Integer> slots = new ArrayList<>();
        for (int row = topLeft / 9; row <= bottomRight / 9; row++) {
            for (int column = topLeft % 9; column <= bottomRight % 9; column++) {
                slots.add(row * 9 + column);
            }
        }
        return slots.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * 목록을 페이지로 나누어 보여 주는 6행 GUI를 만듭니다. 이전·다음·닫기 버튼이 들어 있습니다.
     *
     * @param plugin GUI 소유 플러그인
     * @param title GUI 제목
     * @param items 열거나 새로 고칠 때마다 읽는 목록
     * @param mapper 항목을 아이템으로 바꾸는 함수
     * @param onClick 항목을 눌렀을 때의 처리
     * @param <T> 항목의 타입
     * @return 버튼이 설정된 GUI
     */
    static <T> SnowGui list(Plugin plugin, String title, Supplier<List<T>> items, BiFunction<Player, T, SnowItem> mapper, BiConsumer<GuiClick, T> onClick) {
        return of(plugin, title).rows(6)
                .fillRow(6, SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" "))
                .paginate(items, area(slot(1, 1), slot(5, 9)), mapper, onClick)
                .prevPage(slot(6, 1), SnowItem.of(Material.ARROW).name("<yellow>이전"))
                .nextPage(slot(6, 9), SnowItem.of(Material.ARROW).name("<yellow>다음"))
                .closeButton(slot(6, 5), SnowItem.of(Material.BARRIER).name("<red>닫기"));
    }

    /**
     * 확인·취소 버튼이 있는 3행 GUI를 만듭니다.
     *
     * @param plugin GUI 소유 플러그인
     * @param title GUI 제목
     * @param onYes 확인 버튼 handler
     * @param onNo 취소 버튼 handler
     * @return 버튼과 handler가 설정된 GUI; registry에는 자동 등록되지 않음
     */
    static SnowGui confirm(Plugin plugin, String title, Consumer<GuiClick> onYes, Consumer<GuiClick> onNo) {
        return of(plugin, title).rows(3)
                .set(slot(2, 3), SnowItem.of(Material.LIME_CONCRETE).name("<green>확인"), onYes)
                .set(slot(2, 7), SnowItem.of(Material.RED_CONCRETE).name("<red>취소"), onNo);
    }

    /**
     * 설정 구역에서 GUI를 생성합니다. 이 메서드는 GUI를 registry에 등록하지 않습니다.
     *
     * @param plugin GUI 및 YAML action 소유 플러그인
     * @param section GUI 정의 구역
     * @return 구성된 GUI
     */
    static SnowGui fromConfig(Plugin plugin, ConfigurationSection section) {
        return SnowProvider.get().gui(plugin, section);
    }

    /**
     * 이 GUI를 생성한 플러그인을 반환합니다.
     *
     * @return 소유 플러그인
     */
    Plugin plugin();

    /**
     * registry에 사용할 GUI ID를 반환합니다.
     *
     * @return 설정된 ID 또는 아직 설정하지 않은 경우 {@code null}
     */
    String id();

    /**
     * registry에 등록할 GUI ID를 설정합니다.
     *
     * @param id 플러그인 범위 GUI ID
     * @return fluent GUI builder
     */
    SnowGui id(String id);

    /**
     * 부모 GUI ID를 설정합니다. 이동 시 같은 소유 플러그인의 GUI registry에서 최신 등록 객체를 조회합니다.
     *
     * @param guiId 부모 GUI의 ID
     * @return fluent GUI builder
     */
    SnowGui parent(String guiId);

    // ---- 기본 ----
    /**
     * GUI 제목을 MiniMessage 템플릿으로 설정합니다.
     *
     * @param mini 제목 템플릿
     * @return fluent GUI builder
     */
    SnowGui title(String mini);

    /**
     * GUI 제목을 치환 가능한 {@link SnowText}로 설정합니다.
     *
     * @param title 제목 텍스트
     * @return fluent GUI builder
     */
    SnowGui title(SnowText title);

    /**
     * 창에 서버 리소스팩의 배경 이미지를 그립니다. 제목은 원래 위치에 그대로 표시됩니다.
     *
     * @param texture 배경 이미지; {@code null}이면 제거
     * @return fluent GUI builder
     */
    SnowGui texture(GuiTexture texture);

    /**
     * chest GUI 행 수를 설정합니다. 기본값은 3이며, 앞서 지정한 {@link #type(InventoryType)}은 해제됩니다.
     *
     * @param rows 행 수; 1~6을 벗어나면 가까운 값으로 조정
     * @return fluent GUI builder
     */
    SnowGui rows(int rows);

    /**
     * chest 행 크기 대신 Bukkit inventory type을 사용합니다.
     *
     * @param type 생성할 Bukkit inventory type
     * @return fluent GUI builder
     */
    SnowGui type(InventoryType type);

    // ---- 배치 ----
    /**
     * handler 없이 지정 슬롯에 아이템을 배치합니다.
     *
     * @param slot 0 기반 GUI 슬롯
     * @param item 렌더링할 아이템 builder
     * @return fluent GUI builder
     */
    SnowGui set(int slot, SnowItem item);

    /**
     * 지정 슬롯에 아이템과 전용 클릭 handler를 배치합니다.
     *
     * @param slot 0 기반 GUI 슬롯
     * @param item 렌더링할 아이템 builder
     * @param onClick 해당 슬롯 클릭 handler
     * @return fluent GUI builder
     */
    SnowGui set(int slot, SnowItem item, Consumer<GuiClick> onClick);

    /**
     * ItemStack의 복사본과 클릭 handler를 지정 슬롯에 배치합니다.
     *
     * @param slot 0 기반 GUI 슬롯
     * @param item 배치할 원본 스택
     * @param onClick 해당 슬롯 클릭 handler
     * @return fluent GUI builder
     */
    SnowGui set(int slot, ItemStack item, Consumer<GuiClick> onClick);

    /**
     * 지정한 모든 슬롯에 같은 아이템과 클릭 handler를 배치합니다.
     *
     * @param slots 0 기반 GUI 슬롯 목록
     * @param item 각 슬롯에 배치할 아이템 builder
     * @param onClick 해당 슬롯 클릭 handler
     * @return fluent GUI builder
     */
    SnowGui set(Collection<Integer> slots, SnowItem item, Consumer<GuiClick> onClick);

    /**
     * viewer마다 supplier를 다시 평가해 아이템을 그리는 슬롯을 정의합니다.
     *
     * @param slot 0 기반 GUI 슬롯
     * @param supplier 현재 viewer에 표시할 아이템 공급자
     * @param onClick 슬롯 클릭 handler
     * @return fluent GUI builder
     */
    SnowGui dynamic(int slot, Function<Player, SnowItem> supplier, Consumer<GuiClick> onClick);

    /**
     * 모든 슬롯을 아이템으로 채웁니다. 이후 배치 연산이 덮어쓸 수 있습니다.
     *
     * @param item 모든 슬롯에 사용할 아이템 builder
     * @return fluent GUI builder
     */
    SnowGui fill(SnowItem item);

    /**
     * 현재까지 배치되지 않은 슬롯만 채웁니다. 보통 레이아웃 설정 마지막에 호출합니다.
     *
     * @param item 빈 슬롯에 사용할 아이템 builder
     * @return fluent GUI builder
     */
    SnowGui fillEmpty(SnowItem item);

    /**
     * GUI의 바깥 테두리 행과 열을 아이템으로 채웁니다.
     *
     * @param item 테두리에 사용할 아이템 builder
     * @return fluent GUI builder
     */
    SnowGui border(SnowItem item);

    /**
     * 1 기반 행 전체를 아이템으로 채웁니다.
     *
     * @param row 1 기반 행 번호
     * @param item 행에 배치할 아이템 builder
     * @return fluent GUI builder
     */
    SnowGui fillRow(int row, SnowItem item);

    /**
     * 1 기반 열 전체를 아이템으로 채웁니다.
     *
     * @param column 1 기반 열 번호
     * @param item 열에 배치할 아이템 builder
     * @return fluent GUI builder
     */
    SnowGui fillColumn(int column, SnowItem item);

    /**
     * 행마다 최대 9개 문자를 슬롯에 대응시킵니다. {@link #ingredient(char, SnowItem)}로 정의하지 않은 문자는
     * 건너뛰므로 앞서 배치한 내용이 그대로 남습니다. 문자는 렌더링할 때 찾으므로 정의 순서는 상관없습니다.
     *
     * @param rows 위에서 아래 순서의 패턴 행
     * @return fluent GUI builder
     */
    SnowGui pattern(String... rows);

    /**
     * 패턴 문자에 해당하는 아이템을 정의합니다.
     *
     * @param symbol pattern에서 사용할 문자
     * @param item 해당 문자 위치에 그릴 아이템 builder
     * @return fluent GUI builder
     */
    SnowGui ingredient(char symbol, SnowItem item);

    /**
     * 패턴 문자에 해당하는 아이템과 클릭 handler를 정의합니다.
     *
     * @param symbol pattern에서 사용할 문자
     * @param item 해당 문자 위치에 그릴 아이템 builder
     * @param onClick 해당 문자 위치의 클릭 handler
     * @return fluent GUI builder
     */
    SnowGui ingredient(char symbol, SnowItem item, Consumer<GuiClick> onClick);

    // ---- 페이지 ----
    /**
     * item supplier의 결과를 지정 슬롯에 페이지 단위로 그립니다.
     *
     * <p>supplier는 GUI를 그릴 때 다시 호출됩니다. mapper는 현재 viewer와 항목을 받아 표시 아이템을 만듭니다.
     * 페이지 항목 클릭 시 {@code onClick}을 호출하며, {@code null}이면 전용 handler를 설정하지 않습니다.
     *
     * @param items 페이지에 표시할 현재 항목 공급자
     * @param slots 항목을 배치할 슬롯(배열 순서대로 채움); 하나 이상이어야 함
     * @param mapper viewer 및 항목을 표시용 아이템으로 변환
     * @param onClick 클릭과 원본 항목을 전달받는 handler
     * @param <T> 목록 항목 타입
     * @return fluent GUI builder
     * @throws IllegalArgumentException {@code slots}가 비어 있는 경우
     */
    <T> SnowGui paginate(Supplier<List<T>> items, int[] slots, BiFunction<Player, T, SnowItem> mapper, BiConsumer<GuiClick, T> onClick);

    /**
     * 현재 목록을 고정 supplier로 사용하는 {@link #paginate(Supplier, int[], BiFunction, BiConsumer)} 편의 오버로드입니다.
     *
     * @param items 페이지에 표시할 목록
     * @param slots 항목을 배치할 슬롯
     * @param mapper viewer 및 항목을 표시용 아이템으로 변환
     * @param onClick 클릭과 원본 항목을 받는 handler
     * @param <T> 목록 항목 타입
     * @return fluent GUI builder
     */
    default <T> SnowGui paginate(List<T> items, int[] slots, BiFunction<Player, T, SnowItem> mapper, BiConsumer<GuiClick, T> onClick) {
        return paginate(() -> items, slots, mapper, onClick);
    }

    /**
     * 이전 페이지가 있을 때만 표시되는 버튼을 지정합니다. 이름·lore의 {@code <page>}와 {@code <pages>}는 1 기반으로 치환됩니다.
     *
     * @param slot 버튼 슬롯
     * @param item 버튼 아이템
     * @return fluent GUI builder
     */
    SnowGui prevPage(int slot, SnowItem item);

    /**
     * 다음 페이지가 있을 때만 표시되는 버튼을 지정합니다. 이름·lore에 {@code <page>}와 {@code <pages>}를 사용할 수 있습니다.
     *
     * @param slot 버튼 슬롯
     * @param item 버튼 아이템
     * @return fluent GUI builder
     */
    SnowGui nextPage(int slot, SnowItem item);

    // ---- 이동 ----
    /**
     * 직접 전달된 GUI 인스턴스를 부모로 지정합니다.
     *
     * @param parent 부모 GUI
     * @return fluent GUI builder
     */
    SnowGui parent(SnowGui parent);

    /**
     * 설정된 부모 GUI를 반환합니다. ID로 지정한 부모가 registry에 없으면 {@code null}입니다.
     *
     * @return 부모 GUI 또는 부모가 지정되지 않았거나 조회되지 않으면 {@code null}
     */
    SnowGui parent();

    /**
     * 부모가 있을 때만 표시하고 클릭하면 부모로 돌아가는 버튼을 배치합니다.
     *
     * @param slot 버튼 슬롯
     * @param item 버튼 아이템
     * @return fluent GUI builder
     */
    SnowGui backButton(int slot, SnowItem item);

    /**
     * 클릭하면 현재 GUI를 닫는 버튼을 배치합니다.
     *
     * @param slot 버튼 슬롯
     * @param item 버튼 아이템
     * @return fluent GUI builder
     */
    SnowGui closeButton(int slot, SnowItem item);

    // ---- 동작 ----
    /**
     * 상단 인벤토리를 클릭하면 슬롯 전용 handler 다음에 호출되는 공통 handler를 추가합니다.
     * 빈 슬롯도 포함하며, {@link #clickCooldown(int)}에 걸린 클릭에는 호출되지 않습니다.
     *
     * @param handler 공통 클릭 handler
     * @return fluent GUI builder
     */
    SnowGui onClick(Consumer<GuiClick> handler);

    /**
     * GUI가 열릴 때 실행할 session handler를 추가합니다.
     *
     * @param handler open session handler
     * @return fluent GUI builder
     */
    SnowGui onOpen(Consumer<GuiSession> handler);

    /**
     * GUI가 닫힐 때 실행할 session handler를 추가합니다.
     *
     * @param handler close session handler
     * @return fluent GUI builder
     */
    SnowGui onClose(Consumer<GuiSession> handler);

    /**
     * 지정한 상단 슬롯을 사용자 편집 가능하게 엽니다. 그 외 상단 슬롯은 잠겨 있습니다.
     *
     * <p>편집 가능한 슬롯은 렌더링하지 않으므로 {@code set} 등으로 배치한 아이템이 표시되지 않습니다. 창을 닫아도 넣은
     * 아이템은 자동으로 반환되지 않으니 {@link #onClose(Consumer)}에서 {@link GuiSession#inventory()}를 읽어 처리하세요.
     *
     * @param slots 편집을 허용할 0 기반 상단 슬롯
     * @return fluent GUI builder
     */
    SnowGui editable(int... slots);

    /**
     * 플레이어 인벤토리의 모든 클릭과 드래그를 차단합니다. 기본 동작은 shift 이동과 더블클릭 수집만 차단합니다.
     *
     * @return fluent GUI builder
     */
    SnowGui lockPlayerInventory();

    /**
     * 연속 클릭 handler 실행 사이의 최소 간격을 틱으로 설정합니다.
     *
     * @param ticks 최소 클릭 간격(틱)
     * @return fluent GUI builder
     */
    SnowGui clickCooldown(int ticks);

    /**
     * GUI 슬롯 클릭 시 재생할 소리와 볼륨·피치를 설정합니다.
     *
     * @param sound 재생할 sound
     * @param volume sound volume
     * @param pitch sound pitch
     * @return fluent GUI builder
     */
    SnowGui clickSound(Sound sound, float volume, float pitch);

    /**
     * 기본 볼륨과 피치(각각 1)를 사용하는 클릭 소리를 설정합니다.
     *
     * @param sound 재생할 sound
     * @return fluent GUI builder
     */
    default SnowGui clickSound(Sound sound) { return clickSound(sound, 1f, 1f); }

    /**
     * 열려 있는 동안 전체 GUI를 주기적으로 다시 그리는 간격을 틱으로 설정합니다. 0 이하는 주기 갱신을 끕니다.
     *
     * @param ticks refresh 간격(틱); 0 이하면 비활성화
     * @return fluent GUI builder
     */
    SnowGui refreshEvery(int ticks);

    // ---- 열기와 관리 ----
    /**
     * 지정 플레이어에게 GUI를 엽니다. Folia에서는 해당 플레이어 소유 스레드로 작업을 전달합니다.
     *
     * @param player GUI를 열 플레이어
     */
    void open(Player player);

    /**
     * 이 GUI를 열고 있는 지정 플레이어의 창을 닫습니다.
     *
     * @param player 창을 닫을 플레이어
     */
    void close(Player player);

    /** 이 GUI를 열고 있는 모든 플레이어의 창을 닫습니다. */
    void closeAll();

    /**
     * 지정 플레이어의 열린 GUI를 다시 렌더링합니다.
     *
     * @param player 새로 고칠 플레이어
     */
    void refresh(Player player);

    /** 현재 열려 있는 모든 session의 GUI를 다시 렌더링합니다. */
    void refreshAll();

    /**
     * 현재 이 GUI를 열고 있는 플레이어의 스냅샷을 반환합니다.
     *
     * @return 현재 viewer 목록
     */
    Collection<Player> viewers();
}
