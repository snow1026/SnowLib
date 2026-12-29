package io.github.lumpq.snowlib.ledger;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.player.Items;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * 재화와 아이템이 누구에게서 누구에게로 갔는지 남기고 되돌립니다. 재화, 상점, 거래, 우편, 강화로 부서진 아이템은 알아서 남습니다.
 *
 * <pre>{@code
 * Ledger.item(player, sword, 1, "보스 보상");                       // 플러그인이 준 아이템
 * Ledger.group("경매", seller, buyer, () -> {                      // 함께 일어난 일을 묶음
 *     gold.take(buyer, 1000);
 *     gold.give(seller, 1000);
 * });
 *
 * Ledger.find().player(uuid).last(Duration.ofHours(1)).list().thenAccept(entries -> ...);
 * Ledger.undo(1234).thenAccept(result -> ...);
 * }</pre>
 *
 * <p>기록은 모아서 1초마다 저장하므로 자주 불러도 서버를 느리게 하지 않습니다. 상자에 넣거나 바닥에 버린 아이템처럼 라이브러리를 거치지 않은 움직임은 남지 않습니다.
 */
@SuppressWarnings("unused")
public final class Ledger {
    private Ledger() {}

    static SnowLedger access() { return SnowProvider.get().ledger(); }

    /** {@return config.yml에서 기록을 켰는지. 꺼져 있으면 남기는 메서드는 아무 일도 하지 않음} */
    public static boolean enabled() { return access().enabled(); }

    /**
     * 플러그인이 정한 종류의 값을 남깁니다. 되돌리기는 {@code currency}와 {@code item}만 할 수 있습니다.
     *
     * @param player 플레이어
     * @param kind 종류. 예: {@code point}
     * @param key 무엇인지
     * @param amount 늘었으면 양수, 줄었으면 음수
     * @param reason 이유
     */
    public static void write(OfflinePlayer player, String kind, String key, double amount, String reason) { access().write(player, kind, key, amount, Double.NaN, reason, null); }

    /**
     * 아이템을 얻거나 잃은 것을 남깁니다. 아이템을 직접 주거나 뺏지는 않습니다.
     *
     * @param player 플레이어
     * @param item 아이템
     * @param amount 얻었으면 양수, 잃었으면 음수
     * @param reason 이유
     */
    public static void item(Player player, ItemStack item, int amount, String reason) {
        if (Items.isEmpty(item) || amount == 0 || !enabled()) return;
        String id = io.github.lumpq.snowlib.item.SnowItem.idOf(item);
        access().write(player, "item", id != null ? id : item.getType().getKey().getKey(), amount, Double.NaN, reason, item);
    }

    /**
     * 작업하는 동안 남는 기록을 한 묶음으로 하고 이유를 함께 적습니다. 묶음은 {@link LedgerQuery#group}으로 한 번에 되돌릴 수 있습니다.
     *
     * @param reason 이유
     * @param action 이 스레드에서 바로 실행할 작업
     */
    public static void group(String reason, Runnable action) { group(reason, null, null, action); }

    /**
     * 두 사람 사이의 일을 한 묶음으로 합니다. 기록마다 상대가 함께 적힙니다.
     *
     * @param reason 이유
     * @param first 한 사람; 없으면 {@code null}
     * @param second 다른 사람; 없으면 {@code null}
     * @param action 이 스레드에서 바로 실행할 작업
     */
    public static void group(String reason, OfflinePlayer first, OfflinePlayer second, Runnable action) {
        group(reason, first, second, () -> {
            action.run();
            return null;
        });
    }

    /**
     * 두 사람 사이의 일을 한 묶음으로 하고 결과를 돌려줍니다.
     *
     * @param reason 이유
     * @param first 한 사람; 없으면 {@code null}
     * @param second 다른 사람; 없으면 {@code null}
     * @param action 이 스레드에서 바로 실행할 작업
     * @param <T> 결과의 타입
     * @return 작업의 결과
     */
    public static <T> T group(String reason, OfflinePlayer first, OfflinePlayer second, Supplier<T> action) {
        return access().group(reason, id(first), id(second), action);
    }

    private static UUID id(OfflinePlayer player) { return player == null ? null : player.getUniqueId(); }

    /** {@return 기록을 찾을 새 조건} */
    public static LedgerQuery find() { return new LedgerQuery(); }

    /**
     * 기록 하나를 되돌립니다.
     *
     * @param id {@link LedgerEntry#id()}
     * @return 되돌린 결과
     */
    public static CompletableFuture<LedgerUndo> undo(long id) { return find().id(id).undo(); }

    /**
     * 한 번에 일어난 일을 모두 되돌립니다. 상점에서 산 것을 되돌리면 물건을 거두고 값을 돌려줍니다.
     *
     * @param group {@link LedgerEntry#group()}
     * @return 되돌린 결과
     */
    public static CompletableFuture<LedgerUndo> undoGroup(String group) { return find().group(group).undo(); }
}
