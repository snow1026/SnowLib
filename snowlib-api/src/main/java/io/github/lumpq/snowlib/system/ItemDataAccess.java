package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** {@link ItemData}가 쓰는 연결 지점입니다. 플러그인에서는 {@link ItemData}의 메서드를 쓰세요. */
public interface ItemDataAccess {
    /**
     * 아이템의 값을 읽습니다.
     *
     * @param item 아이템
     * @return 커스텀 아이템이 아니면 {@code null}
     */
    ItemData read(ItemStack item);

    /**
     * 손에 든 아이템의 강화를 시도합니다.
     *
     * @param player 플레이어
     * @param protect 보호 아이템을 쓸지 여부
     * @return 결과
     */
    ItemData.UpgradeResult upgrade(Player player, boolean protect);

    /**
     * 다음 단계의 확률과 비용을 봅니다.
     *
     * @param player 플레이어
     * @param item 아이템
     * @return 강화할 수 없으면 {@code null}
     */
    ItemData.UpgradeInfo upgradeInfo(Player player, ItemStack item);

    /**
     * 강화 창을 엽니다.
     *
     * @param player 플레이어
     */
    void openUpgrade(Player player);

    /**
     * 보석을 뺍니다.
     *
     * @param player 플레이어
     * @param index 구멍의 번호
     * @return 뺐으면 {@code true}
     */
    boolean unsocket(Player player, int index);

    /**
     * 왼손의 보석을 오른손 아이템의 첫 빈 구멍에 끼웁니다.
     *
     * @param player 플레이어
     * @return 맞는 구멍이나 보석이 없으면 {@code false}
     */
    boolean socket(Player player);

    /**
     * 아이템을 쓸 조건({@code require})이 맞는지 확인합니다.
     *
     * @param player 플레이어
     * @param item 아이템
     * @return 조건이 없거나 맞으면 {@code true}
     */
    boolean usable(Player player, ItemStack item);
}
