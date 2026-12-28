package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;

/**
 * 커스텀 아이템 하나하나가 따로 가진 값입니다. 무작위 옵션, 강화 단계, 끼운 보석, 직접 정한 값이 들어 있습니다. 아이템에 저장되므로 서버를 옮겨도 유지됩니다.
 *
 * <pre>{@code
 * ItemData data = ItemData.of(stack);
 * if (data != null) player.getInventory().setItemInMainHand(data.level(data.level() + 1).apply(stack));
 * }</pre>
 */
public interface ItemData {
    /**
     * 무작위로 붙은 옵션입니다.
     *
     * @param id {@code content/affixes}의 ID
     * @param stats 능력치 ID와 값; {@code 5}, {@code 10%}, {@code x1.5} 형식
     */
    record Affix(String id, Map<String, String> stats) {}

    /**
     * 아이템의 값을 읽습니다.
     *
     * @param item 아이템
     * @return 커스텀 아이템이 아니면 {@code null}
     */
    static ItemData of(ItemStack item) { return SnowProvider.get().systems().items().read(item); }

    /** {@return 강화 단계} */
    int level();

    /** {@return 붙은 옵션} */
    List<Affix> affixes();

    /** {@return 보석 구멍; 빈 구멍은 {@code null}} */
    List<String> gems();

    /** {@return 직접 정한 값} */
    Map<String, String> values();

    /**
     * 강화 단계를 바꿉니다.
     *
     * @param level 새 단계
     * @return 바뀐 값
     */
    ItemData level(int level);

    /**
     * 옵션을 바꿉니다.
     *
     * @param affixes 새 옵션
     * @return 바뀐 값
     */
    ItemData affixes(List<Affix> affixes);

    /**
     * 옵션을 정의에 따라 다시 뽑습니다.
     *
     * @return 바뀐 값
     */
    ItemData reroll();

    /**
     * 구멍에 보석을 끼웁니다.
     *
     * @param index 0부터 시작하는 구멍
     * @param gem 보석의 아이템 ID; {@code null}이면 뺌
     * @return 바뀐 값
     */
    ItemData gem(int index, String gem);

    /**
     * 직접 정한 값을 저장합니다. 아이템 설명에서 {@code <data:이름>}으로 쓸 수 있습니다.
     *
     * @param key 이름
     * @param value 값; {@code null}이면 지움
     * @return 바뀐 값
     */
    ItemData value(String key, String value);

    /**
     * 값을 아이템에 적고 이름과 설명을 다시 씁니다.
     *
     * @param item 원래 아이템; 바뀌지 않음
     * @return 새 아이템
     */
    ItemStack apply(ItemStack item);

    /**
     * 아이템 정의의 {@code upgrade}에 따라 손에 든 아이템의 강화를 시도합니다. 재화를 쓰고 아이템을 바꿔 놓습니다.
     *
     * @param player 플레이어
     * @return 결과
     */
    static UpgradeResult upgrade(Player player) { return upgrade(player, false); }

    /**
     * 손에 든 아이템의 강화를 시도합니다.
     *
     * @param player 플레이어
     * @param protect yml의 {@code protect}에 적은 아이템을 하나 써서, 실패해도 내려가거나 부서지지 않게 할지 여부
     * @return 결과
     */
    static UpgradeResult upgrade(Player player, boolean protect) { return SnowProvider.get().systems().items().upgrade(player, protect); }

    /**
     * 다음 단계의 확률과 비용을 미리 봅니다.
     *
     * @param player 비용과 확률의 수식을 계산할 플레이어
     * @param item 아이템
     * @return 강화할 수 없는 아이템이면 {@code null}
     */
    static UpgradeInfo upgradeInfo(Player player, ItemStack item) { return SnowProvider.get().systems().items().upgradeInfo(player, item); }

    /**
     * 손에 든 아이템의 확률, 비용, 다음 단계의 모습을 보며 강화하는 창을 엽니다.
     *
     * @param player 플레이어
     */
    static void openUpgrade(Player player) { SnowProvider.get().systems().items().openUpgrade(player); }

    /**
     * 손에 든 아이템에서 보석을 빼 돌려줍니다.
     *
     * @param player 플레이어
     * @param index 구멍의 번호, 0부터
     * @return 보석이 있어 뺐으면 {@code true}
     */
    static boolean unsocket(Player player, int index) { return SnowProvider.get().systems().items().unsocket(player, index); }

    /**
     * 다음 단계로 가는 데 필요한 것입니다.
     *
     * @param level 지금 단계
     * @param max 최대 단계
     * @param chance 이어서 실패한 횟수까지 반영한 성공 확률(%)
     * @param currencies 재화의 ID와 양
     * @param items 아이템의 ID와 수
     * @param onFail 실패했을 때의 결과
     * @param fails 지금 단계에서 이어서 실패한 횟수
     * @param guaranteed 반드시 성공하는 도전의 순서; 없으면 0
     * @param protect 실패를 막아 주는 아이템의 ID; 없으면 {@code null}
     */
    record UpgradeInfo(int level, int max, double chance, Map<String, Double> currencies, Map<String, Integer> items, UpgradeResult onFail, int fails, int guaranteed, String protect) {}

    /** 강화 결과입니다. */
    enum UpgradeResult {
        /** 한 단계 오름 */
        SUCCESS,
        /** 실패했지만 그대로임 */
        FAILED,
        /** 실패해서 한 단계 내려감 */
        DOWNGRADED,
        /** 실패해서 아이템이 사라짐 */
        DESTROYED,
        /** 실패했지만 보호 아이템이 막아 그대로임 */
        PROTECTED,
        /** 재화나 재료가 모자람 */
        COST,
        /** 이벤트가 취소됨 */
        CANCELLED,
        /** 이미 최대 단계 */
        MAXED,
        /** 강화할 수 없는 아이템 */
        UNSUPPORTED
    }
}
