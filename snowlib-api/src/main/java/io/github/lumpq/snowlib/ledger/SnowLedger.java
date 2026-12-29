package io.github.lumpq.snowlib.ledger;

import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** 거래 기록의 구현입니다. 보통 {@link Ledger}를 쓰세요. */
public interface SnowLedger {
    /** {@return config.yml에서 기록을 켰는지} */
    boolean enabled();

    /**
     * 기록을 남깁니다.
     *
     * @param player 플레이어
     * @param kind 종류
     * @param key ID
     * @param amount 바뀐 양
     * @param balance 바뀐 뒤의 값; 모르면 {@link Double#NaN}
     * @param reason 이유
     * @param item 되돌릴 때 쓸 아이템; 없으면 {@code null}
     */
    void write(OfflinePlayer player, String kind, String key, double amount, double balance, String reason, ItemStack item);

    /**
     * 작업하는 동안 남는 기록을 하나로 묶습니다.
     *
     * @param reason 이유
     * @param first 한 사람
     * @param second 상대; 없으면 {@code null}
     * @param action 이 스레드에서 바로 실행할 작업
     * @param <T> 결과의 타입
     * @return 작업의 결과
     */
    <T> T group(String reason, UUID first, UUID second, Supplier<T> action);

    /**
     * 기록을 찾습니다.
     *
     * @param query 조건
     * @return 최근 것부터의 기록
     */
    CompletableFuture<List<LedgerEntry>> list(LedgerQuery query);

    /**
     * 합계를 구합니다.
     *
     * @param query 조건
     * @return 합계
     */
    CompletableFuture<LedgerTotal> total(LedgerQuery query);

    /**
     * 플레이어마다의 합계를 구합니다.
     *
     * @param query 조건
     * @param count 볼 사람 수
     * @return 큰 순서의 합계
     */
    CompletableFuture<List<LedgerTotal>> top(LedgerQuery query, int count);

    /**
     * 기록을 되돌립니다.
     *
     * @param query 조건
     * @return 결과
     */
    CompletableFuture<LedgerUndo> undo(LedgerQuery query);
}
