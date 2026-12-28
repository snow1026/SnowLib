[← README](../README.md)

# 게임 구성 요소

능력치, 기술, 목표처럼 게임을 이루는 부품을 제공합니다. 완성된 직업이나 던전이 들어 있는 것이 아니라, 부품을 조합해 원하는 게임을 만드는 방식입니다. 하나만 골라 써도 되고, 필요 없으면 config.yml의 `systems.enabled`를 `false`로 두면 모두 꺼집니다.

모든 부품은 같은 방법으로 정의합니다. `plugins/SnowLibrary/content/<종류>/*.yml`에 적거나, 같은 이름의 설정을 Java로 적습니다.

| 종류(폴더) | 타입 | 만들 수 있는 것 |
| --- | --- | --- |
| `stats` | `Stat` | 힘, 치명타, 저항. 더하기 → 퍼센트 → 곱하기 순서로 합산하고 바닐라 속성에 연결 |
| `gauges` | `Gauge` | 마나, 기력, 분노처럼 쓰고 차오르는 값 |
| `statuses` | `Status` | 출혈, 기절, 축복. 중첩, 주기 효과, 행동 막기 |
| `damage_types`, `damage_stages` | `DamageType`, `Damage` | 속성과 치명타, 방어, 흡혈 같은 피해 계산 |
| `abilities` | `Ability` | 조건·대가·대기시간·시전·대상·효과를 묶은 기술과 패시브 |
| `tracks` | `Track` | 레벨, 숙련도, 평판 |
| `unlocks` | `UnlockTree` | 기술 나무, 연구, 도감 |
| `profiles` | `Profile` | 직업, 종족, 진영처럼 하나만 고르는 묶음 |
| `currencies` | `Currency` | 돈, 점수. Vault 제공과 거래 기록 |
| `affixes`, `slots`, `sets` | `ItemData`, `EquipSlot`, `ItemSet` | 무작위 옵션, 강화, 보석, 반지 칸, 세트 효과 |
| `objectives` | `Objective`, `Activity` | 퀘스트, 업적, 일일 임무 |
| `groups` | `GroupType`, `Group` | 파티, 길드, 팀 |
| `instances` | `InstanceType`, `Instance` | 던전, 보스전, 미니게임 |
| `leaderboards` | `Leaderboard` | 접속하지 않은 사람도 남는 순위표 |
| `schedules` | | 정해진 시각이나 간격마다 실행하는 액션 |

`snowlib-example`은 이 부품을 모두 쓰는 모의 플러그인입니다. 각 종류의 yml 예시는 [snowlib-example/src/main/resources/content](../snowlib-example/src/main/resources/content)에 있습니다.

## yml과 Java

```yaml
# content/abilities/fire.yml
fire_slash:
  name: "<gold>화염 베기"
  cost: {mana: 20 + level * 2}
  cooldown: 8 / (1 + stat.haste / 100)
  target: {type: cone, range: 5, angle: 90}
  run:                                        # 쓸 때 한 번
    - sound entity.blaze.shoot                # 액션과 효과를 섞어 적을 수 있음
  effects:                                    # 대상마다
    - {type: damage, element: fire, amount: stat.power * 1.8}
    - {type: status, status: burning, chance: 50}
```

```java
Ability.builder(plugin, "fire_slash")
        .name("<gold>화염 베기")
        .cost("mana", "20 + level * 2")
        .cooldown(Duration.ofSeconds(8))
        .target(Targets.cone(5, 90))
        .onHit(Effects.damage("fire", "stat.power * 1.8"),
                Effects.control(Control.STUN, Duration.ofSeconds(1)),
                context -> { /* 직접 만든 효과 */ })
        .set("if", "stat.power >= 10")        // yml의 이름으로도 정할 수 있음
        .register();

Ability.Result result = Ability.fromId("fire_slash").cast(player);
```

모든 종류에 이름 있는 builder가 있습니다. 숫자를 받는 인수에는 숫자와 수식을, 시간에는 `Duration`과 초 단위 수식을 모두 쓸 수 있습니다.

| 타입 | 자주 쓰는 메서드 |
| --- | --- |
| `Stat` | `name` `base` `range` `format` `attribute` |
| `Gauge` | `max` `start` `regen` `regenDelay` `resetOnDeath` `onEmpty` `onFull` |
| `Status` | `buff` `debuff` `duration` `stacks` `prevent` `potion` `stat` `ability` `onStart` `onTick` `onEnd` `persistent` |
| `Ability` | `cost` `cooldown` `charges` `castTime` `after` `target` `requireTarget` `passive` `chance` `onStart` `onCast` `onHit` |
| `Track` | `levels` `xp` `source` `reward` `onLevelUp` `vanillaBar` |
| `Objective` | `goal` `requires` `auto` `repeat` `ordered` `timeLimit` `share` `onComplete` |
| `Currency` | `format` `start` `max` `vault` `logged` |
| 그 밖 | `DamageType` `Profile` `UnlockTree` `GroupType` `InstanceType` `ItemSet` `EquipSlot` `Leaderboard` |

정의하지 않고 코드에서 바로 쓰는 공격과 상태는 [전투와 스킬](combat.md)을 참고하세요.

ID는 yml이면 `snowlib:이름`, 코드면 `플러그인이름:이름`입니다. 짧은 이름만 적으면 `snowlib`에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 찾습니다. 플러그인의 yml은 `SnowContent.define(config, "abilities")`로, yml 없이 한 항목만 등록할 때는 `SnowContent.define(plugin, "abilities", "이름", Map.of(...))`로 등록합니다.

## 수식

숫자를 적는 곳에는 대부분 수식을 쓸 수 있습니다.

- 연산: `+ - * / % ^`, 비교 `> >= < <= == !=`, `&& || !`, `조건 ? 참 : 거짓`
- 함수: `min max clamp floor ceil round abs sqrt pow log exp sin cos random(최소, 최대) lerp(시작, 끝, 0~1) reduce(피해, 방어력, 절반이 되는 방어력) softcap(값, 기준, 넘는 만큼의 비율)`
- 변수: `health` `max_health` `missing_health` `health_ratio` `shield` `combo`(3초 안에 이어진 타격) `fighting`(10초 안에 싸웠으면 1) `controlled` `controlled.stun` `level` `exp_level` `mob_level` `distance` `x` `y` `z` `time` `stat.이름` `gauge.이름` `gauge.이름.max` `status.이름` `ability.이름` `track.이름` `balance.이름` `profile.이름` `group.종류` `group.종류.저장한값` `var.이름` `attribute.이름`
- 상대의 값은 앞에 `target.`을 붙입니다: `target.stat.defense`
- `<placeholder>`도 숫자로 바꿔 씁니다. 이름에 `/`가 있으면 `{stat.example/power}`처럼 감쌉니다.

0으로 나누거나 계산할 수 없는 값, 알 수 없는 변수는 0이 되고, 알 수 없는 변수는 콘솔에 한 번 알립니다.

## 효과와 대상

효과는 기술, 상태, 피해 단계, 보상에서 똑같이 쓰입니다.

| 효과 | 설정 |
| --- | --- |
| `damage` | `amount`, `element`(피해 종류), `knockback`, `tags`, `vary`(±퍼센트), `critical-chance`, `critical-damage`(배수), `behind`(뒤에서 맞혔을 때의 배수), `lifesteal`(퍼센트) |
| `true-damage` `execute` | `amount`(갑옷과 보호막 무시) / `percent`(체력이 이보다 적으면 처치) |
| `control` `release` | `control`(stun, root, silence, disarm, sleep, wound), `duration` / `control` 또는 `all` |
| `shield` `modify` `protect` | `amount`, `duration` / `modifier`(dealt, taken, lifesteal, reflect, healing), `percent`, `duration` / `duration`(무적) |
| `taunt` | `duration`. 몹이 시전자를 노리게 함 |
| `heal` `gauge` `ignite` `potion` | `amount` / `gauge`, `amount` / `duration` / `effect`, `duration`, `level` |
| `status` `cure` | `status`, `duration`, `stacks` / `status`(이름, 태그, `all`) |
| `stat` | `stat`, `value`(`5`, `10%`, `x1.5`), `duration`, `source` |
| `knockback` `dash` `blink` `teleport` | `strength`, `up` / `strength`, `vertical` / `distance` / `swap` |
| `pull` `lift` `leap` | `strength`, `to-center` / `height` / `height`(시전자가 효과의 위치로 뜀) |
| `beam` | `range`, `width`, `particle`, `effects`, `end` |
| `telegraph` | `shape`(circle, ring, cone, line), `radius`, `inner`, `range`, `angle`, `width`, `warning`(피할 시간), `color`, `filter`, `effects`, `end` |
| `shake` `vignette` `block` | `duration` / `strength`, `duration` / `block`, `radius`, `duration`(빈 곳에 잠시 놓음) |
| `projectile` | `speed`, `range`, `size`, `amount`, `spread`, `pierce`, `bounce`, `gravity`, `homing`, `through-walls`, `item`, `particle`, `hit`, `end` |
| `zone` | `radius`, `duration`, `every`, `follow`, `filter`, `particle`, `effects`, `end` |
| `summon` `explosion` | `mob`, `amount`, `level`, `duration` / `power`, `fire`, `break-blocks` |
| `particle` `sound` `text` `animation` | `particle`, `shape`(point, ring, disc, sphere, line, cone, helix, arc, star, square, spiral, tornado, heart), `size`, `count`, `color` / `sound`, `volume`, `pitch` / `text`, `duration` / `name` |
| `cast` `cooldown` | `ability`, `level` / `ability`, `seconds`, `reset` |
| `xp` `currency` `give` `activity` | `track`, `amount` / `currency`, `amount` / `item`, `amount` / `activity`, `subject`, `amount` |
| `actions` `group` `random` `choose` | `run` / `effects` / `choices`(`weight`, `effects`) / `when`, `then`, `else` |

모든 효과에 `target`, `if`, `chance`, `delay`, `times`, `every`를 함께 적을 수 있습니다.

대상 종류는 `self` `current` `looking` `cursor` `location` `radius` `ring`(`inner`, `radius`) `attacker`(마지막으로 때린 엔티티) `area` `cone` `line` `nearest` `chain` `group`이고, `filter`(enemies, allies, players, mobs, all), `limit`, `sort`(nearest, farthest, lowest-health, random), `through-walls`를 함께 적을 수 있습니다. `enemies`는 플레이어에게는 같은 편이 아닌 모든 생물, 몹에게는 플레이어와 플레이어가 소환한 몹입니다. NPC와 관전자는 고르지 않습니다.

## 새로운 종류 추가

다른 플러그인이 추가한 종류는 yml에서도 바로 쓸 수 있고, 플러그인이 꺼지면 함께 사라집니다.

```java
SnowSystems systems = Snow.get().systems();
systems.effectType(plugin, "chain_spark", settings -> {
    Formula count = settings.number("count", "12");      // 설정은 한 번만 읽음
    return context -> draw(context.caster(), context.target(), (int) context.number(count));
});
systems.targetType(plugin, "guild_enemies", settings -> context -> ...);
systems.variable(plugin, "guild", (entity, name) -> ...);          // guild.level
systems.function(plugin, "soft", args -> args[0] * args[1] / (args[0] + args[1]));
systems.condition(plugin, "weather", (context, args) -> ...);      // if: weather rain
systems.damageStage(plugin, "armor_break", 250, damage -> ...);
systems.statProvider(plugin, "guild", (entity, output) -> output.stat("defense", Operation.ADD, 5));
```

효과나 대상을 쓰는 yml보다 먼저 등록해야 합니다.

## 피해 계산

피해는 `order`가 작은 단계부터 차례로 계산합니다. 단계와 종류를 하나도 정의하지 않으면 바닐라 피해를 건드리지 않습니다.

```yaml
# content/damage_stages/combat.yml
critical:
  order: 200
  types: [physical]                 # 종류의 이름이나 태그. 생략하면 모든 피해
  chance: stat.crit_chance
  amount: damage * (1 + stat.crit_damage / 100)
  tag: critical
defense:
  order: 300
  amount: damage * 100 / (100 + target.stat.defense)
lifesteal:
  order: 900
  attacker-effects: [{type: heal, amount: damage * 0.1}]   # 피해를 준 뒤에 실행
```

무기의 `damage-type`, 커스텀 몹의 `damage-type`, 종류의 `causes` 순서로 종류를 정합니다. `Damage.of(20).type("fire").attacker(player).deal(target)`으로 직접 줄 수도 있습니다. 효과로 준 피해에는 `effect` 태그가 붙습니다.

## 아이템의 능력치

커스텀 아이템 yml에 `stats`, `abilities`, `damage-type`, `require`, `equip`, `affixes`, `upgrade`, `sockets`, `gem`을 적을 수 있습니다. `equip`을 적지 않은 아이템은 갑옷이면 입었을 때, 아니면 주 손에 들었을 때 적용됩니다.

```yaml
flame_sword:
  material: golden_sword
  name: "<gold>불꽃 검"
  lore: ["<gray>불타는 검", "<stats>", "<affixes>", "<sockets>"]   # 자리를 적지 않으면 맨 아래에 표시
  stats: {power: 8, crit_chance: 5}
  affixes: {weapon: 1-3}                    # weapon 묶음에서 1~3개를 무작위로
  sockets: [red, "*"]
  upgrade: {max: 10, chance: 100 - level * 8, cost: {gold: 20 * level}, fail: keep, stats: {power: level * 2}}
```

아이템마다 다른 값은 `ItemData.of(stack)`으로 읽고 `data.level(3).apply(stack)`으로 바꿉니다. 커스텀 인챈트, 천장과 보호가 있는 강화, 강화 창은 [인챈트와 강화](growth.md)를 보세요.

## 목표와 활동

목표와 트랙은 플레이어가 한 일(활동)을 셉니다. `kill break place craft smelt enchant pickup fish breed consume damage damaged death talk region cast level objective currency spend unlock upgrade instance move playtime`은 라이브러리가 알리고, 직접 만든 일은 `Activity.report(player, "이름", "대상", 1)`로 알립니다. `match`에는 바닐라 이름, 커스텀 ID, `#tag`를 적습니다. 플레이어가 놓은 블록을 다시 캔 것은 세지 않으며, `ignore-placed: false`로 바꿀 수 있습니다.

## 인스턴스

빈 월드 하나를 멀리 떨어진 자리로 나누어 전용 공간을 만들고, 끝나면 사라집니다. 건물은 `/snowlib region pos1`, `pos2`로 두 모서리를 정하고 `/snowlib structure 이름`으로 저장한 뒤 `structure: 이름`으로 씁니다. `layout`에 [방 배치](structures.md#방을-이어-만들기)를 적으면 매번 모양이 달라집니다. 구조물이 없으면 `platform`으로 평평한 바닥을 만듭니다. 단계는 `mobs`, `goals`, `clear`, `time`을 모두 만족하면 다음으로 넘어가고, 아무것도 적지 않은 단계는 코드나 `instance stage 이름` 액션으로 넘깁니다. Folia에서는 월드를 만들 수 없어 지원하지 않습니다.

## 액션, 조건, 치환자

- 액션: `cast` `learn` `forget` `bind` `ability-bar` `gauge` `stat` `status` `cure` `xp` `track-level` `currency` `unlock` `unlocks` `unlock-reset` `profile` `objective` `objectives` `activity` `equipment` `item-upgrade` `item-reroll` `item-socket` `item-unsocket` `item-enchant` `enchant-book` `pet` `instance` `teleport` `broadcast`, 몹은 `mob-cast` `mob-status`
- 조건: `gauge` `stat` `status` `ability` `track` `balance` `profile` `unlocked` `objective` `group` `instance` `worn` `formula` `enchanted` `pet` `owns-pet`. 비교에 `stat.power >= 10`처럼 변수를 바로 쓸 수 있고, `cost gauge mana 10`, `cost currency gold 100`으로 대가를 받습니다.
- 치환자: `<stat:이름>` `<gauge:이름>` `<gauge_max:이름>` `<gauge_bar:이름:10:■:□>` `<track:이름>` `<track_xp:이름>` `<track_need:이름>` `<money:이름>` `<balance:이름>` `<profile:slot>` `<statuses>` `<status:이름>` `<ability:이름>` `<cooldown:이름>` `<objectives:1>` `<unlocked:묶음:노드>` `<group:종류:name>` `<instance:goal>` `<top:순위표:1:name>` `<top:순위표:1:value>` `<formula:수식>`

`/snowlib action 플레이어 액션`은 액션 하나를 바로 실행합니다. 예: `/snowlib action Steve currency gold +100`. `/snowlib inspect 플레이어`는 값을 한눈에 보여 줍니다.

## 저장

플레이어의 값은 config.yml의 `storage`에 정한 SQLite나 MySQL에 저장합니다. 몹의 값은 살아 있는 동안만 유지됩니다. 여러 서버가 함께 쓰려면 MySQL과 [네트워크](network.md)를 켜세요. 네트워크 없이 MySQL만 함께 쓰면 서버를 옮길 때 저장되기 전의 값을 읽을 수 있고, 그룹은 서버를 다시 켤 때 맞춰집니다.
