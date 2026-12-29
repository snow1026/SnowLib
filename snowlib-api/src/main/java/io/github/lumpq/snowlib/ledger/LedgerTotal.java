package io.github.lumpq.snowlib.ledger;

import java.util.UUID;

/**
 * 한 플레이어의 합계입니다.
 *
 * @param player 플레이어
 * @param name 마지막으로 알려진 이름
 * @param amount 합계
 * @param count 기록의 수
 */
public record LedgerTotal(UUID player, String name, double amount, long count) {}
