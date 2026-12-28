[← README](../README.md)

# 도구 모음

게임을 만들 때 되풀이해서 짜게 되는 것들을 모았습니다. 서로 의존하지 않으므로 필요한 것만 골라 쓰면 됩니다.

- [SnowKit](#snowkit)
- [연출](#연출)
- [확률과 성장](#확률과-성장)
- [흐름](#흐름)
- [블록과 지형](#블록과-지형)
- [플레이어와 인벤토리](#플레이어와-인벤토리)
- [상점, 거래, 우편](#상점-거래-우편)
- [글과 숫자](#글과-숫자)

## SnowKit

플러그인마다 하나 만들어 두면 메서드마다 `plugin`을 넘기지 않아도 됩니다.

```java
private final SnowKit kit = SnowKit.of(this);

kit.command("heal", command -> command.playerOnly().executes(ctx -> SnowPlayer.of(ctx.player()).heal()));
kit.on(PlayerJoinEvent.class, event -> SnowPlayer.of(event.getPlayer()).title("<gold>환영합니다", ""));
kit.every(Duration.ofMinutes(5), task -> SnowText.of("<yellow>자동 저장").broadcast());
kit.ability("nova").cost("mana", 20).onHit(Effects.damage(8)).register();
```

## 연출

`fx` 패키지입니다. 리소스팩이 없어도 됩니다.

```java
Shape seal = Shape.circle(3, 60).plus(Shape.star(5, 3, 1.2, 12));                 // 마법진
Brush.of(Particle.FLAME).flat(seal, player.getLocation());                         // 바닥에 한 번
Brush.dust("#b070ff", 1).animate(plugin, seal, at, Duration.ofSeconds(1));         // 차례로 그려짐
Brush.dust("#ffffff", "#4060ff", 0.8).follow(plugin, Shape.wings(1.3, 40), player, Duration.ofSeconds(10), 0);
```

| 타입 | 하는 일 |
| --- | --- |
| `Shape` | 점으로 된 모양. `circle` `arc` `disc` `sphere` `line` `path` `polygon` `star` `helix` `spiral` `tornado` `box` `torus` `heart` `wings`, 그리고 `scale` `move` `rotateX/Y/Z` `plus` `repeat` `part` |
| `Brush` | 파티클로 점, 선, 모양, 길을 그림. 일부 플레이어에게만 보이기(`to`) |
| `Curve` | 두 점이나 여러 점을 지나는 길. `line` `arc` `bezier` `through` |
| `Easing` | 빠르기의 변화. `IN` `OUT` `IN_OUT` `OUT_BACK` `OUT_ELASTIC` `OUT_BOUNCE` |
| `Motion` | `push` `pull` `lift` `leap`(정한 자리에 떨어지는 도약) `along`(길 따라가기) `orbit` `hover` |
| `Prop` | 공중에 뜬 아이템, 블록, 글을 부드럽게 옮기고 돌림 |
| `Screen` | `shake`(흔들림) `vignette`(붉은 가장자리) `blind` `type`(한 글자씩 적기) |

```java
Prop sword = Prop.item(plugin, at, new ItemStack(Material.DIAMOND_SWORD)).scale(1.5).glow("#66ccff");
sword.orbit(player, 1.8, 1, Duration.ofSeconds(2), 0);
sword.expire(Duration.ofSeconds(8));

Motion.leap(boss, target.getLocation(), 3);     // 3블록 높이로 정확히 뛰기
```

## 확률과 성장

`math` 패키지입니다. 서버 상태와 관계없는 계산이라 어디서든 쓸 수 있습니다.

```java
Chance.percent(25);                             // 25%
Chance.around(20, 10);                          // 18~22

Weighted<String> box = Weighted.<String>of().add("일반", 90).add("희귀", 9).add("전설", 1);
box.pick();                                     // 뽑기
box.chance("전설");                             // 표시할 확률 1.0

Pity legendary = Pity.of(0.6).rising(74, 6).guaranteed(90);   // 74번째부터 확률 상승, 90번째 확정
// .saved(plugin, "legendary")를 붙이면 실패한 횟수가 서버를 다시 켜도 이어짐
legendary.roll(player.getUniqueId());

Growth xp = Growth.power(100, 1.5);             // 100 * 레벨^1.5
xp.at(10);                                      // 10 → 11레벨에 필요한 양
xp.levelOf(totalXp, 100);                       // 모은 양으로 레벨 계산
```

| 타입 | 하는 일 |
| --- | --- |
| `Growth` | 레벨에 따른 값. `linear` `power` `compound` `saturating` `table` |
| `Maths` | 방어력 감소(`reduce`), 관통(`penetrate`), 소프트캡(`softCap`), 거리 감쇠(`falloff`), 퍼센트 곱합(`stack`) |
| `Rating` | Elo 방식의 실력 점수 |

## 흐름

`flow` 패키지입니다.

```java
enum Phase { WAITING, PLAYING, ENDING }

StateMachine.<Phase>of(plugin)
        .state(Phase.WAITING, s -> s.when(() -> players.size() >= 4, Phase.PLAYING))
        .state(Phase.PLAYING, s -> s.enter(this::spawnAll).tick(t -> checkWinner()).after(Duration.ofMinutes(5), Phase.ENDING))
        .state(Phase.ENDING, s -> s.enter(this::showResult).after(Duration.ofSeconds(10), Phase.WAITING))
        .start(Phase.WAITING);

Channel.of(plugin, player, Duration.ofSeconds(3)).title("<aqua>귀환 중")
        .breakOnMove(0.5).breakOnDamage()
        .onDone(() -> player.teleport(home))
        .start();

Flow.async(plugin, () -> loadFromWeb())                      // 비동기
        .entity(player, result -> show(player, result))      // 플레이어의 스레드
        .onError(error -> SnowText.of("<red>실패했습니다").send(player));
```

| 타입 | 하는 일 |
| --- | --- |
| `StateMachine` | 한 번에 한 상태만 가지는 진행. 미니게임의 단계 |
| `Countdown` | 초 단위 카운트다운. 멈춤, 연장, 조건부 취소 |
| `Channel` | 집중해야 끝나는 행동. 귀환, 채집, 시전 |
| `Flow` | 비동기와 서버 스레드 작업을 차례로 잇기 |
| `Limiter` | 연달아 일어난 일을 한 번만(`debounce`), 간격마다 한 번만(`throttle`) |
| `MatchQueue` | 파티를 유지하고 실력이 비슷한 사람끼리 묶는 대기열 |

## 블록과 지형

`world` 패키지입니다.

```java
Box arena = Box.of(first, second);
BlockEdit.of(plugin).fill(arena, Material.STONE_BRICKS).perTick(2000).run()   // 여러 틱에 나누어 바꿈
        .thenAccept(undo -> kit.later(Duration.ofMinutes(5), undo::run));     // 5분 뒤 되돌림

Blocks.connected(ore, 64, other -> other.getType() == ore.getType())          // 광맥 한 번에 캐기
        .forEach(block -> block.breakNaturally(tool));
Blocks.random(plugin, spawn, 500, 5000, 20).thenAccept(at -> ...);            // 안전한 무작위 위치
List<Location> path = PathFinder.find(player.getLocation(), quest, 4000);     // 걸어갈 수 있는 길
```

`BlockEdit`의 되돌리기는 상자나 표지판의 내용물을 복구하지 않습니다. `Blocks.temporary`로 잠시 바꾼 블록은 되돌리기 전에 서버가 꺼지면 그대로 남습니다.

## 플레이어와 인벤토리

`player` 패키지입니다.

```java
SnowPlayer.of(player)
        .title("<gold>레벨 업!", "<yellow><level>레벨", Map.of("level", level))
        .sound("entity.player.levelup")
        .give("diamond", 3)              // 자리가 없으면 발밑에
        .money("gold", 500)
        .heal();

if (Items.take(player.getInventory(), Items.is("myplugin:ruby"), 3)) reward(player);   // 모자라면 하나도 빼지 않음

Snapshot before = Snapshot.of(player);   // 인벤토리, 체력, 경험치, 효과
Snapshot.clear(player);
before.restore(player);
```

`Items.is("diamond")`는 바닐라 다이아몬드만 세고, 다이아몬드로 만든 커스텀 아이템은 세지 않습니다.

## 상점, 거래, 우편

`trade` 패키지입니다.

```java
Shop.of(plugin, "<gold>대장간")
        .add("iron_sword", 1, Price.currency("gold", 50), Price.currency("gold", 10))      // 사는 값, 파는 값
        .buy("myplugin:ruby", 1, Price.all(Price.currency("gold", 100), Price.item("diamond", 3)))
        .sell("rotten_flesh", 16, Price.currency("gold", 1))
        .open(player);

Trade.open(plugin, first, second).thenAccept(done -> ...);     // 두 사람의 거래 창

Mailbox mail = Mailbox.of(plugin, SnowDatabase.sqlite(plugin, "data.db"), "main");
mail.send(uuid, "<gold>이벤트 보상", "감사합니다", Duration.ofDays(30), new ItemStack(Material.DIAMOND, 5));
mail.open(player);                                             // 접속하지 않은 사람에게도 보낼 수 있음
```

한정 상품은 `limit("bread", 3, Duration.ofDays(1))`(한 사람), `stock("excalibur", 1, null)`(모두 함께)로 정하고 `saved("smith")`를 부르면 서버를 다시 켜도 이어집니다. 인챈트하거나 이름을 지은 아이템은 실수로 팔리지 않게 상점이 받지 않습니다. `ShopEvent`와 `TradeEvent`로 거래를 막거나 기록할 수 있습니다.

`Price.parse("currency:gold 100, item:diamond 2, level 5")`로 설정 파일의 값을 읽습니다. 재화는 [게임 구성 요소](systems.md)의 `Currency`로 정의합니다.

## 글과 숫자

```java
Numbers.commas(1234567);                  // 1,234,567
Numbers.korean(12_345_678);               // 1,234.5만
Numbers.time(Duration.ofSeconds(3725));   // 1시간 2분 5초
Numbers.clock(Duration.ofSeconds(125));   // 02:05
Numbers.roman(14);                        // XIV
Numbers.josa("검", "을/를");              // 검을
```
