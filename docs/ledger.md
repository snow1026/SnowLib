[← README](../README.md)

# 거래 기록과 되돌리기

재화와 아이템이 누구에게서 누구에게로 갔는지 남기고, 문제가 생기면 되돌립니다. `storage`에 정한 저장소에 기록하며 설정 없이 바로 동작합니다.

- [게임 안에서 보기](#게임-안에서-보기)
- [알아서 남는 것](#알아서-남는-것)
- [코드로 남기기](#코드로-남기기)
- [찾기와 되돌리기](#찾기와-되돌리기)
- [되돌리기의 규칙](#되돌리기의-규칙)

## 게임 안에서 보기

| 명령어 | 내용 |
| --- | --- |
| `/snowlib ledger log <플레이어> [기간] [찾을 글] [쪽]` | 기록 보기. 줄을 클릭하면 되돌리는 명령어가 채워짐. 찾을 글은 재화, 아이템, 이유의 일부이고 `*`는 모두 |
| `/snowlib ledger undo <번호>` | 그 기록과 함께 일어난 일을 모두 되돌림. 상점에서 산 것이면 물건을 거두고 값을 돌려줌 |
| `/snowlib ledger rollback <플레이어> <기간> [찾을 글]` | 그동안의 기록을 모두 되돌림. 수를 먼저 보여 주고 같은 명령을 한 번 더 쳐야 실행 |
| `/snowlib ledger top <재화나 아이템> [기간]` | 가장 많이 얻은 사람. 복사 버그를 쓰는 사람을 찾을 때 |

기간은 `30m`, `2h`, `1d12h`처럼 적습니다.

```yaml
# plugins/SnowLibrary/config.yml
ledger:
  enabled: true
  keep-days: 30      # 0이면 지우지 않음
```

## 알아서 남는 것

- 모든 재화의 변화. 재화 yml에 `log: false`를 적으면 남기지 않습니다.
- `Shop`에서 사고판 것, `Trade`로 바꾼 것, `Mailbox`에서 받은 것
- 강화에 쓴 재료와 부서진 아이템
- `/snowlib give`로 준 것

상자에 넣거나 바닥에 버린 아이템처럼 라이브러리를 거치지 않은 움직임은 남지 않습니다.

## 코드로 남기기

```java
Ledger.item(player, sword, 1, "보스 보상");                 // 준 뒤에 남김. 아이템을 주지는 않음
Ledger.write(player, "point", "vote", 3, "투표");           // 직접 정한 종류

Ledger.group("경매", seller, buyer, () -> {                 // 한 번에 되돌릴 수 있게 묶고 서로를 상대로 적음
    gold.take(buyer, 1000);
    gold.give(seller, 1000);
    Items.give(buyer, item);
    Ledger.item(seller, item, -1, "경매");
    Ledger.item(buyer, item, 1, "경매");
});
```

기록은 모아서 1초마다 저장하고, 몹을 잡을 때마다 얻는 돈처럼 이어진 같은 기록은 하나로 합칩니다.

## 찾기와 되돌리기

```java
Ledger.find().player(uuid).key("gold").last(Duration.ofDays(1)).list().thenAccept(entries -> ...);
Ledger.find().key("gold").last(Duration.ofHours(1)).gains().top(10).thenAccept(rich -> ...);
Ledger.find().player(uuid).reason("shop").atLeast(1000).total().thenAccept(total -> ...);

Ledger.undo(entry.id()).thenAccept(result -> {
    result.done();       // 되돌린 기록
    result.waiting();    // 다음에 접속할 때 처리할 기록
    result.failed();     // 되돌리지 못한 기록과 이유
});
```

결과는 저장소의 스레드에서 옵니다. 월드나 인벤토리를 바꾸려면 `SnowScheduler`로 넘기세요.

## 되돌리기의 규칙

- 늘어난 것은 거두고, 줄어든 것은 돌려줍니다. 아이템은 인챈트와 이름까지 그대로 돌아옵니다.
- 같은 기록은 두 번 되돌리지 않습니다. 관리자 두 명이 함께 눌러도 한 번입니다.
- 이미 써 버린 재화나 없어진 아이템은 되돌리지 않고 이유를 알려 줍니다. 기록은 그대로 남아 나중에 다시 할 수 있습니다.
- 접속하지 않은 사람의 재화는 바로 바뀌고, 아이템은 다음에 접속할 때 처리합니다. 그때 이미 없는 아이템은 있는 만큼만 거두고 콘솔에 알립니다.
