package io.github.lumpq.snowlib.ledger;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * 찾을 기록의 조건입니다. {@link Ledger#find()}로 만들고, 정하지 않은 조건은 가리지 않습니다.
 *
 * <pre>{@code
 * Ledger.find().player(uuid).kind("currency").key("gold").last(Duration.ofDays(1)).list().thenAccept(entries -> ...);
 * Ledger.find().key("gold").last(Duration.ofHours(1)).top(10).thenAccept(rich -> ...);      // 가장 많이 번 사람
 * Ledger.find().player(uuid).reason("shop").last(Duration.ofMinutes(10)).undo();            // 되돌리기
 * }</pre>
 */
@SuppressWarnings("unused")
public final class LedgerQuery {
    private Long id;
    private UUID player;
    private UUID other;
    private String kind;
    private String key;
    private String reason;
    private String about;
    private String group;
    private String server;
    private long from;
    private long to = Long.MAX_VALUE;
    private int sign;
    private double least;
    private boolean undone;
    private int limit = 100;
    private int skip;

    LedgerQuery() {}

    /**
     * 번호 하나만 찾습니다.
     *
     * @param value {@link LedgerEntry#id()}
     * @return 이 조건
     */
    public LedgerQuery id(long value) {
        id = value;
        return this;
    }

    /**
     * 플레이어를 정합니다.
     *
     * @param value UUID
     * @return 이 조건
     */
    public LedgerQuery player(UUID value) {
        player = value;
        return this;
    }

    /**
     * 거래한 상대를 정합니다.
     *
     * @param value UUID
     * @return 이 조건
     */
    public LedgerQuery other(UUID value) {
        other = value;
        return this;
    }

    /**
     * 종류를 정합니다.
     *
     * @param value {@code currency}, {@code item} 또는 플러그인이 정한 이름
     * @return 이 조건
     */
    public LedgerQuery kind(String value) {
        kind = value;
        return this;
    }

    /**
     * 재화나 아이템을 정합니다. 앞의 플러그인 이름은 생략할 수 있습니다.
     *
     * @param value ID
     * @return 이 조건
     */
    public LedgerQuery key(String value) {
        key = value;
        return this;
    }

    /**
     * 이유에 들어 있는 글을 정합니다.
     *
     * @param value 이유의 일부
     * @return 이 조건
     */
    public LedgerQuery reason(String value) {
        reason = value;
        return this;
    }

    /**
     * 재화나 아이템의 ID, 또는 이유에 들어 있는 글을 정합니다. 관리자가 적은 글로 찾을 때 씁니다.
     *
     * @param value ID나 이유의 일부
     * @return 이 조건
     */
    public LedgerQuery about(String value) {
        about = value;
        return this;
    }

    /**
     * 한 번에 일어난 일을 모두 찾습니다.
     *
     * @param value {@link LedgerEntry#group()}
     * @return 이 조건
     */
    public LedgerQuery group(String value) {
        group = value;
        return this;
    }

    /**
     * 일어난 서버를 정합니다.
     *
     * @param value 서버의 이름
     * @return 이 조건
     */
    public LedgerQuery server(String value) {
        server = value;
        return this;
    }

    /**
     * 최근의 기록만 찾습니다.
     *
     * @param time 지금부터 거슬러 올라갈 시간
     * @return 이 조건
     */
    public LedgerQuery last(Duration time) {
        from = System.currentTimeMillis() - time.toMillis();
        return this;
    }

    /**
     * 기간을 정합니다.
     *
     * @param start 처음(밀리초)
     * @param end 끝(밀리초)
     * @return 이 조건
     */
    public LedgerQuery between(long start, long end) {
        from = start;
        to = end;
        return this;
    }

    /** {@return 늘어난 기록만 찾는 이 조건} */
    public LedgerQuery gains() {
        sign = 1;
        return this;
    }

    /** {@return 줄어든 기록만 찾는 이 조건} */
    public LedgerQuery losses() {
        sign = -1;
        return this;
    }

    /**
     * 이만큼 넘게 바뀐 기록만 찾습니다.
     *
     * @param amount 늘거나 줄어든 양
     * @return 이 조건
     */
    public LedgerQuery atLeast(double amount) {
        least = amount;
        return this;
    }

    /** {@return 이미 되돌린 기록까지 찾는 이 조건} */
    public LedgerQuery withUndone() {
        undone = true;
        return this;
    }

    /**
     * 찾을 수를 정합니다. 기본값은 100입니다.
     *
     * @param count 가장 많이 찾을 수
     * @return 이 조건
     */
    public LedgerQuery limit(int count) {
        limit = Math.max(1, count);
        return this;
    }

    /**
     * 나누어 볼 때 건너뛸 수를 정합니다.
     *
     * @param count 최근 것부터 건너뛸 수
     * @return 이 조건
     */
    public LedgerQuery skip(int count) {
        skip = Math.max(0, count);
        return this;
    }

    // ---- 실행 ----
    /** {@return 최근 것부터의 기록} */
    public CompletableFuture<List<LedgerEntry>> list() { return Ledger.access().list(this); }

    /** {@return 조건에 맞는 기록의 수와 합계. {@link #limit}은 쓰지 않음} */
    public CompletableFuture<LedgerTotal> total() { return Ledger.access().total(this); }

    /**
     * 플레이어마다 더해 많은 순서로 줄 세웁니다.
     *
     * @param count 볼 사람 수
     * @return 합계가 큰 순서의 플레이어
     */
    public CompletableFuture<List<LedgerTotal>> top(int count) { return Ledger.access().top(this, count); }

    /**
     * 찾은 기록을 최근 것부터 되돌립니다. 늘어난 재화와 아이템은 거두고, 줄어든 것은 돌려줍니다.
     * {@link #limit}보다 많으면 되돌리지 않고 실패하므로, 먼저 {@link #total()}로 수를 확인하세요.
     *
     * @return 되돌린 결과
     */
    public CompletableFuture<LedgerUndo> undo() { return Ledger.access().undo(this); }

    /** {@return 조건의 값} */
    public Values values() { return new Values(id, player, other, kind, key, reason, about, group, server, from, to, sign, least, undone, limit, skip); }

    /**
     * 조건의 값입니다. 구현이 읽습니다.
     *
     * @param id 번호
     * @param player 플레이어
     * @param other 상대
     * @param kind 종류
     * @param key ID
     * @param reason 이유의 일부
     * @param about ID나 이유의 일부
     * @param group 묶음
     * @param server 서버
     * @param from 처음(밀리초)
     * @param to 끝(밀리초)
     * @param sign 늘어난 것만이면 1, 줄어든 것만이면 -1, 가리지 않으면 0
     * @param least 가장 적은 양
     * @param undone 되돌린 기록도 찾는지
     * @param limit 찾을 수
     * @param skip 건너뛸 수
     */
    public record Values(Long id, UUID player, UUID other, String kind, String key, String reason, String about, String group, String server, long from, long to, int sign, double least,
                         boolean undone, int limit, int skip) {}
}
