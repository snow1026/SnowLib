[← README](../README.md)

# 몹의 행동

순찰하다가 발견하면 쫓고, 놓치면 찾아보고, 위험하면 도망치는 몹을 yml이나 메서드 몇 개로 만듭니다. 바닐라 몹에도 넣을 수 있습니다.

- [빠르게 시작하기](#빠르게-시작하기)
- [행동과 순서](#행동과-순서)
- [yml로 쓰기](#yml로-쓰기)
- [Java로 쓰기](#java로-쓰기)
- [직접 만든 행동](#직접-만든-행동)
- [주의할 점](#주의할-점)

## 빠르게 시작하기

```yaml
# content/mobs/guard.yml
guard:
  type: zombie
  brain: guard 8     # 8칸 안을 돌아다니고, 16칸까지 발견하고, 24칸까지 쫓음
rabbit:
  type: rabbit
  brain: coward 8    # 8칸 안으로 다가가면 도망
```

```java
MobBrain.guard(8).attack(5, Duration.ofSeconds(1)).apply(plugin, zombie);
MobBrain.coward(8).apply(plugin, cow);
MobBrain.companion(player).attack(4, Duration.ofSeconds(1)).apply(plugin, wolf); // 따라다니며 함께 싸움
```

## 행동과 순서

매번 하고 싶은 행동 중 우선순위가 가장 높은 하나만 합니다. 지금 행동의 이름은 `Mind.of(mob).state()`로 읽습니다.

| 이름 | 우선순위 | 하는 때 |
| --- | --- | --- |
| `flee` | 100 | 체력이 `flee`의 비율 이하이고 가까이에 위협이 있음 |
| `return` | 80 | 처음 자리에서 `leash`보다 멀어짐, 또는 순찰하지 않는 몹이 찾기를 포기함 |
| `chase` | 60 | 대상이 있음. 닿으면 공격 |
| `search` | 40 | 대상을 놓침. 마지막으로 본 곳에 가서 두리번거림 |
| `follow` | 30 | 따라다닐 엔티티에서 멀어짐 |
| `patrol` | 10 | 다른 할 일이 없음 |
| `idle` | | 순찰도 하지 않음 |

기절과 속박에 걸리면 모든 행동이 멈춥니다. `Threat`의 도발과 적대감으로 정한 대상도 그대로 따릅니다.

## yml로 쓰기

```yaml
soldier:
  type: zombie
  brain:
    patrol: 8                # 돌아다닐 거리. 대신 route: [[10, 64, 5], [20, 64, 5]]로 길을 정할 수 있음
    walk: 0.8                # 순찰하는 빠르기
    rest: 3s                 # 도착해서 쉬는 시간
    detect: 16               # 발견하는 거리
    angle: 140               # 시야각. 뒤로 다가가면 들키지 않음
    sneak: 50                # 웅크리면 거리를 50%로 봄
    walls: false             # true면 벽 너머도 알아차림
    targets: players         # players, monsters, animals, all, villager 같은 종류. 목록도 가능
    chase: 1.2               # 쫓는 빠르기
    attack: {damage: 4, every: 1s}
    remember: 4s             # 보이지 않아도 쫓는 시간
    help: 12                 # 이 거리의 같은 몹도 함께 공격
    leash: 28                # 이보다 멀어지면 포기
    heal-on-return: true     # 포기하고 돌아가면 체력 회복
    flee: {below: 30, speed: 1.4, range: 16}
    retaliate: true          # 맞으면 되받아침
    states:                  # 행동이 시작될 때 실행할 액션
      chase: ["mob-sound entity.pillager.ambient", "actionbar <red>들켰습니다!"]
  skills:
    rush: {when: timer, every: 5s, if: mob-state chase, mob: ["mob-leap 0.9"]}
```

`attack`에는 `damage`(없으면 공격력 속성), `reach`(몸과 몸 사이의 거리), `every`와 다음을 쓸 수 있습니다.

| 값 | 공격 |
| --- | --- |
| `arrow: 1.8` | 이 빠르기로 화살을 쏨. `keep-distance: 6`을 함께 쓰면 거리를 둠 |
| `cast: 기술` | [기술](systems.md)을 씀 |
| `run: [액션]` | 액션을 실행. `mob-`로 시작하는 액션도 가능 |

`preset: guard 8`을 적고 필요한 값만 바꿀 수도 있습니다. 파일을 저장하면 이미 소환한 몹에도 바로 적용됩니다.

## Java로 쓰기

```java
Mind mind = MobBrain.builder()
        .route(a, b, c)                                         // 길을 차례로 돎
        .detect(20).angle(120)
        .targets(MobBrain.targets("players", "villager"))
        .chase(1.1).keepDistance(6)
        .attack(14, Duration.ofMillis(1500), MobBrain.arrow(4, 1.8))
        .flee(30, 1.5).leash(32)
        .onEnter("chase", each -> each.mob().getWorld().playSound(each.mob().getLocation(), Sound.ENTITY_PILLAGER_AMBIENT, 1, 1))
        .apply(plugin, skeleton);

mind.state();             // "patrol"
mind.target(player);      // 보이지 않아도 쫓게 함
mind.walk(location, 1);   // 직접 움직이기
mind.remove();            // 바닐라의 행동으로 되돌림
```

`attack`의 마지막 값은 `(mind, target) -> ...`이므로 `Shot`, `Telegraph`, `Ability`를 그대로 쓸 수 있습니다. 행동이 바뀌면 `MobStateEvent`가 호출됩니다.

## 직접 만든 행동

```java
.behavior(Behavior.of("sleep", 50,
        mind -> mind.mob().getWorld().getTime() > 13000,       // 하고 싶은 때
        Mind::stop))                                           // 하는 동안 4틱마다
```

값을 기억해야 하면 `mind.memory()`를 쓰고, 시작과 끝에 할 일이 있으면 `Behavior`를 구현해 `start`와 `stop`을 채우세요.

## 주의할 점

- 규칙을 넣은 몹은 바닐라의 이동과 대상 찾기를 하지 않습니다. 크리퍼의 폭발이나 스켈레톤의 활처럼 이동과 묶인 바닐라 공격도 멈추므로 `attack`으로 정하세요. 물에 뜨기와 햇빛에 타기는 그대로입니다.
- 주민, 피글린, 워든, 염소처럼 바닐라가 다른 방식으로 움직이는 몹은 원래 행동이 섞일 수 있습니다.
- 코드로 넣은 규칙은 청크가 내려가면 사라집니다. `EntitiesLoadEvent`에서 다시 넣거나 yml로 적으세요. yml의 몹은 처음 자리까지 기억합니다.
- 서버의 길찾기는 Paper와 Folia에서만 쓸 수 있습니다. Spigot에서는 라이브러리가 직접 길을 찾아 밀어 주므로 움직임이 덜 자연스럽습니다.
