package io.github.lumpq.snowlib.ledger;

import java.util.List;
import java.util.Map;

/**
 * 되돌린 결과입니다.
 *
 * @param done 되돌린 기록
 * @param waiting 접속하지 않아 다음에 접속할 때 돌려주거나 거두는 기록
 * @param failed 되돌리지 못한 기록과 그 이유. 되돌리지 않은 채로 남아 나중에 다시 할 수 있음
 */
public record LedgerUndo(List<LedgerEntry> done, List<LedgerEntry> waiting, Map<LedgerEntry, String> failed) {}
