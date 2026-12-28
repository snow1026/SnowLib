[← README](../README.md)

# 전투와 스킬

yml이나 항목을 정의하지 않고 메서드 호출만으로 전투를 만듭니다. 모두 `io.github.lumpq.snowlib.combat` 패키지에 있고, `systems.enabled`를 꺼도 동작합니다. [능력치와 피해 단계](systems.md)를 정의했다면 피해 계산에 함께 적용됩니다.

- [대상 찾기](#대상-찾기)
- [피해와 회복](#피해와-회복)
- [상태](#상태)
- [바로 쓰는 공격](#바로-쓰는-공격)
- [투사체](#투사체)
- [장판](#장판)
- [예고 공격](#예고-공격)
- [보스전](#보스전)
- [웨이브](#웨이브)
- [적대감과 기여도](#적대감과-기여도)
- [클릭 조합](#클릭-조합)
- [yml에서 쓰기](#yml에서-쓰기)

## 대상 찾기

`Find`에 모양 → 조건 → 순서 → 인원을 이어 적습니다.

```java
Find.from(player).cone(5, 90).enemies().visible().nearest().limit(3)
        .forEach(enemy -> Combat.damage(player, enemy, 8));

LivingEntity target = Find.from(player).looking(20).enemies().first();   // 바라보는 적
Location spot = Find.ground(player, 20);                                  // 바라보는 바닥
```

| 구분 | 메서드 |
| --- | --- |
| 모양 | `radius` `ring` `cone` `line` `looking` `box` |
| 조건 | `enemies` `allies` `players` `mobs` `visible` `where` `except` `includeSelf` |
| 순서 | `nearest` `farthest` `weakest` `random` `sort` |
| 결과 | `list` `first` `forEach` `count` |
| 그 밖 | `Find.chain`(가까운 대상으로 옮겨 감) `Find.block` `Find.ground` |

적은 같은 그룹, 소환수, 월드의 PVP 설정을 따라 정합니다. NPC, 갑옷 거치대, 관전자는 고르지 않습니다.

## 피해와 회복

```java
Combat.damage(player, target, 12);

Damage.of(10).attacker(player)
        .vary(10)                                          // 9~11
        .critical(25, 1.5)                                 // 25% 확률로 1.5배
        .bonus(Combat.behind(player, target), 1.5)         // 뒤에서 맞히면 1.5배
        .lifesteal(20)                                     // 준 피해의 20% 회복
        .deal(target);

Combat.trueDamage(player, target, 5);                      // 갑옷과 보호막 무시
Combat.execute(player, target, 15);                        // 체력 15% 이하면 처치
Combat.heal(player, 6);
Combat.overTime(plugin, target, 5, Duration.ofSeconds(1), () -> Combat.damage(player, target, 2)); // 5초 지속 피해
```

이 방법으로 준 피해는 바닐라의 무적 시간을 무시하고, 처치하면 전리품과 킬이 정상으로 기록됩니다.

## 상태

```java
Combat.control(target, Control.STUN, Duration.ofSeconds(2), player);
Combat.shield(player, 20, Duration.ofSeconds(8));
Combat.modify(target, Modifier.TAKEN, 25, Duration.ofSeconds(5));
Combat.protect(player, Duration.ofMillis(500));            // 구르기 무적
Combat.cleanse(player);
```

| `Control` | 막는 것 |
| --- | --- |
| `STUN` | 이동, 공격, 사용, 기술 |
| `SLEEP` | `STUN`과 같고 맞으면 풀림 |
| `ROOT` `DISARM` `SILENCE` | 이동 / 공격 / 기술 |
| `WOUND` | 체력 회복 |

| `Modifier` | 값의 뜻(퍼센트) |
| --- | --- |
| `DEALT` `TAKEN` | 갑옷까지 계산한 최종 피해를 늘리거나 줄임 |
| `LIFESTEAL` `REFLECT` | 준 피해로 회복 / 받은 피해를 돌려줌 |
| `HEALING` | 받는 회복량 |

같은 수치나 보호막을 여러 곳에서 걸 때는 출처(`key`)를 정하세요. 출처가 같으면 바뀌고, 다르면 더해집니다. 저항이나 면역은 `ControlEvent`에서 시간을 바꾸거나 취소해 만듭니다. 이 상태들은 메모리에만 있고, 죽거나 나가면 사라집니다. 이름과 아이콘이 있는 상태는 [`Status`](systems.md)로 정의하세요.

`Combat.inFight(player, Duration.ofSeconds(10))`로 전투 중인지, `Combat.combo(player, Duration.ofSeconds(3))`로 이어진 타격 횟수를 읽습니다.

## 바로 쓰는 공격

```java
Combat.slash(player, 4, 120, Brush.of(Particle.CRIT), enemy -> Combat.damage(player, enemy, 6));             // 휘두르기
Combat.beam(player, 20, 0.8, Brush.dust("#66ccff", 1.3), enemy -> Combat.damage(player, enemy, 7));          // 광선

LivingEntity first = Find.from(player).looking(20).enemies().first();                                       // 연쇄 번개
if (first != null) Find.chain(first, 4, 6, enemy -> Combat.enemies(player, enemy)).forEach(enemy -> Combat.damage(player, enemy, 4));
```

## 투사체

```java
Shot.from(player).speed(25).range(30)       // 1초에 25블록, 30블록까지
        .homing(3).pierce(2).bounce(1)      // 유도, 관통, 튕김
        .spread(3, 15)                      // 세 발을 15도 간격으로
        .trail(Brush.of(Particle.FLAME))
        .item(new ItemStack(Material.FIRE_CHARGE))
        .onHit((shot, enemy) -> Combat.damage(player, enemy, 8))
        .onBlock((shot, block) -> shot.stop())
        .onEnd(shot -> explode(shot.at()))
        .launch(plugin);
```

함정이나 포탑은 `Shot.from(null, 위치)`로 쏘고, 맞을 대상은 `targets(조건)`으로 바꿉니다. 날아가는 동안 `onTick`에서 `shot.velocity(...)`로 방향을 바꿀 수 있습니다.

## 장판

```java
Zone.at(player, spot).radius(4).time(Duration.ofSeconds(6)).every(Duration.ofSeconds(1))
        .brush(Brush.dust("#66ff66", 1))
        .onEnter(enemy -> Combat.modify(enemy, Modifier.TAKEN, 20, Duration.ofSeconds(6)))
        .onTick(enemy -> Combat.damage(player, enemy, 2))
        .start(plugin);

Zone.around(player).radius(5).targets(near -> near instanceof Player)...   // 따라다니는 치유 오라
```

## 예고 공격

바닥에 위험한 자리를 보여 주고 시간이 지나면 공격합니다. 모양은 `circle`, `ring`(가운데가 안전), `cone`, `line`입니다.

```java
Telegraph.circle(target.getLocation(), 4).delay(Duration.ofMillis(1500))
        .onHit(player -> Combat.damage(boss, player, 20))
        .onEnd(at -> at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1, 1))
        .start(plugin);
```

기본으로 플레이어만 맞습니다. 플레이어의 기술로 쓰려면 `targets(entity -> Combat.enemies(player, entity))`를 적으세요.

## 보스전

```java
BossFight.of(plugin, boss)
        .bar("<red>화염 군주", BarColor.RED)
        .rest(Duration.ofSeconds(2))                                              // 패턴 사이의 쉬는 시간
        .pattern("휩쓸기", 3, Duration.ofSeconds(4), fight -> sweep(fight))       // 이름, 가중치, 재사용 대기
        .pattern("돌진", 2, Duration.ofSeconds(6), fight -> charge(fight.randomPlayer()))
        .phase(50, phase -> phase                                                  // 체력 50% 이하
                .enter(fight -> fight.say("<red>이제 진심이다!"))
                .pattern("운석", 5, Duration.ofSeconds(5), fight -> meteor(fight.players())))
        .enrage(Duration.ofMinutes(5), fight -> Combat.modify(fight.boss(), Modifier.DEALT, 100, Duration.ofHours(1)))
        .onDefeat((fight, damage) -> reward(damage))                              // 플레이어마다의 피해량
        .onReset(fight -> fight.boss().remove())                                  // 10초 동안 아무도 없음
        .start();
```

같은 패턴을 두 번 이어 쓰지 않고, 기절한 동안에는 쉽니다. 오래 걸리는 패턴 안에서는 `fight.pause(시간)`으로 다음 패턴을 늦추세요.

## 웨이브

```java
Waves.of(plugin, 10).rest(Duration.ofSeconds(5))
        .spawn(wave -> spawnZombies(3 + wave * 2, Growth.compound(20, 12).at(wave)))   // 소환한 몹의 목록을 반환
        .onStart(wave -> SnowText.of("<red>웨이브 " + wave).broadcast())
        .onDone(this::win)
        .start();
```

## 적대감과 기여도

```java
Threat threat = Combat.threat(boss).manage(true);    // 피해량만큼 쌓이고, 가장 높은 대상을 노림
threat.taunt(tank, Duration.ofSeconds(4));           // 도발
threat.add(healer, 30);

Combat.contributions(boss).forEach((id, damage) -> ...);   // 많이 때린 순서. 죽음 이벤트 안에서도 읽을 수 있음
```

## 클릭 조합

`L`(좌클릭), `R`(우클릭), `S`(웅크리기), `F`(손 바꾸기)를 순서대로 눌러 기술을 씁니다.

```java
KeyCombo.of(plugin)
        .when(item -> item != null && item.getType() == Material.BLAZE_ROD)
        .add("RLR", player -> Ability.fromId("fireball").cast(player))
        .add("SR", player -> dash(player))
        .show(true)                                  // 누른 순서를 액션바에 표시
        .enable();
```

## yml에서 쓰기

같은 기능을 [효과](systems.md#효과와-대상)와 [액션](basics.md#yaml-gui)으로도 쓸 수 있습니다.

```yaml
meteor:
  cost: {mana: 40}
  cooldown: 12
  target: {type: cursor, range: 20}
  effects:
    - type: telegraph
      radius: 4
      warning: 1.5
      effects:
        - {type: damage, element: fire, amount: stat.power * 3, critical-chance: stat.crit_chance}
        - {type: control, control: stun, duration: 1}
      end:
        - {type: particle, particle: explosion, shape: disc, size: 3, count: 12}
```
