package io.github.lumpq.snowlib.ledger;

import java.time.Duration;
import java.util.UUID;

/**
 * 기록 한 줄입니다. 한 플레이어의 값 하나가 얼마나 늘거나 줄었는지를 나타냅니다.
 *
 * @param id 번호
 * @param time 일어난 때(밀리초)
 * @param server 일어난 서버; 네트워크를 켜지 않았으면 {@code local}
 * @param player 플레이어
 * @param name 그때의 이름; 접속하지 않은 채 바뀌었으면 빈 글
 * @param kind 종류. {@code currency}, {@code item} 또는 플러그인이 정한 이름
 * @param key 재화나 아이템의 ID
 * @param amount 늘었으면 양수, 줄었으면 음수
 * @param balance 바뀐 뒤의 값; 모르면 {@link Double#NaN}
 * @param reason 이유
 * @param other 거래한 상대; 없으면 {@code null}
 * @param group 한 번에 일어난 일을 묶는 이름; 없으면 {@code null}
 * @param item 되돌리는 데 쓰는, 글로 바꾼 아이템; 없으면 {@code null}
 * @param undone 되돌린 기록인지
 */
public record LedgerEntry(long id, long time, String server, UUID player, String name, String kind, String key, double amount, double balance, String reason, UUID other,
                          String group, String item, boolean undone) {
    /** {@return 일어난 뒤 지난 시간} */
    public Duration age() { return Duration.ofMillis(Math.max(0, System.currentTimeMillis() - time)); }
}
