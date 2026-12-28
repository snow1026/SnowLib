[← README](../README.md)

# 홀로그램, HUD, 컷신

- [홀로그램](#홀로그램)
- [HUD](#hud)
- [컷신](#컷신)

## 홀로그램

게임에서 `/snowlib hologram create <이름> <글>`로 만들면 `content/holograms/created.yml`에 저장됩니다. 줄은 `|`로 나누고, 같은 이름으로 다시 실행하면 글이 바뀝니다. `move`는 서 있는 곳으로 옮기고 `delete`는 지웁니다.

```yaml
welcome:
  location: {world: world, x: 0.5, y: 102, z: 0.5}
  lines:
    - "<gold>환영합니다, <player>님"
    - "<gray>접속 <online>명"
  per-player: true       # 플레이어마다 치환자를 따로 계산
  refresh: 1s            # 글을 다시 계산할 간격. 생략하면 per-player는 1초, 나머지는 갱신 안 함
  billboard: center      # center, vertical, horizontal, fixed(location의 yaw와 pitch 사용)
  scale: 1
  background: default    # default, none, #RRGGBB, #AARRGGBB
  shadow: false
  see-through: false
  range: 48
  permission: myserver.vip   # 이 권한이 있어야 보임 (선택)
```

```java
Hologram board = Hologram.builder(this, "board", location).lines("<gold>순위").build();
board.lines("<gold>순위", "1. Alex");
board.remove();
```

`per-player`나 `permission`을 쓰면 근처의 플레이어마다 엔티티가 하나씩 생깁니다. 모두에게 같은 글이면 끄세요.

## HUD

```yaml
status:
  type: sidebar          # sidebar, bossbar, actionbar
  title: "<gold>내 정보"
  lines:                 # sidebar만. 최대 15줄
    - "<gray>체력 <red><health>"
    - "<bar:health:10:■:□>"
  refresh: 1s
  auto: true             # false면 hud 액션이나 코드로 켤 때만 표시
  worlds: [world]        # 생략하면 모든 월드
  permission: myserver.hud
  priority: 0            # 액션바와 사이드바는 가장 높은 하나만 표시

boss:
  type: bossbar
  title: "<glyph:heart> <health>/<max_health>"
  progress: "<health>/<max_health>"   # 0.5, 50%, 값/최댓값
  color: red
  style: segmented_10
```

`<health>`, `<max_health>`, `<food>`, `<armor>`, `<level>`, `<exp>` 치환자를 쓸 수 있습니다. `<bar:health:10:■:□>`은 비율만큼 앞의 글자로 채우며 `health`, `food`, `armor`, `exp`, `air`를 지원합니다. `@heart`처럼 적으면 글자 대신 글리프를 씁니다.

- 코드에서는 `Hud.builder(...)`, `hud.show(player)`, `hud.hide(player)`를 사용합니다.
- `SnowText.actionBar`와 `actionbar` 액션으로 보낸 메시지는 약 2.5초 동안 액션바 HUD가 덮지 않습니다. 다른 플러그인이 직접 보낸 메시지는 덮일 수 있습니다.
- 사이드바가 보이는 동안 플레이어는 전용 스코어보드를 사용하므로 메인 스코어보드의 팀 색과 목표가 보이지 않습니다. Spigot에서는 줄 오른쪽에 숫자가 보입니다.

### 이미지로 만드는 HUD

체력 바, 배고픔, 게이지, 버프와 디버프 목록을 직접 그린 이미지로 화면의 원하는 자리에 표시합니다. 셰이더를 쓰지 않아 모든 지원 버전에서 같은 파일을 씁니다.

```text
/snowlib hud create myhud      체력 바와 효과 목록이 있는 HUD를 만들어 바로 적용
```

`pack/hud/myhud.yml`과 `pack/hud/myhud/*.png`가 생깁니다. 고친 뒤 `/snowlib pack build`를 실행하면 적용되고, 게임을 켜지 않고도 위치를 볼 수 있게 `pack/output/hud/myhud.png`에 미리보기가 저장됩니다. 미리보기에서 바닐라 글꼴과 아이콘은 회색 칸으로 보이고, `when`이 있는 요소는 빠집니다.

```yaml
# pack/hud/myhud.yml
anchor: bottom                    # bottom: 아래 가운데 기준, top: 위 가운데 기준
auto: true                        # false면 hud 액션이나 명령어로 켤 때만
gamemodes: [survival, adventure]  # worlds, permission, when, priority도 사용 가능
hide: [health, food, effects]     # 가릴 바닐라 요소

elements:                         # 적은 순서대로 겹쳐 그림
  health:
    type: bar
    at: health                    # 바닐라 체력 자리
    empty: bar                    # myhud/bar.png
    full: health
    trail: lost                   # 깎인 만큼이 천천히 따라 줄어드는 막대
  mana:
    type: bar
    x: -186                       # 가운데에서 왼쪽으로 186
    y: -20                        # 화면 아래에서 위로 20
    full: mana
    value: gauge mana
  name:
    type: text
    x: 0
    y: -60
    align: center
    font: title                   # pack/font/title.ttf. 한글에는 필요함
    text: "<profile:class>"
  effects:
    type: effects
    x: 100
    y: -32
    columns: 5
    rows: 2
    buff-background: buff
    debuff-background: debuff
```

| `type` | 하는 일 | 설정 |
| --- | --- | --- |
| `bar` | 값만큼 채우는 막대 | `full`, `empty`, `trail`, `direction`(`right`, `left`, `up`, `down`), `steps`, `smooth`, `inset: [x, y]` |
| `icons` | 하트처럼 늘어놓는 이미지 | `full`, `half`, `empty`, `count`, `rows`, `spacing`, `row-spacing`, `per`(하나가 나타내는 값), `direction` |
| `image` | 이미지 한 장, 움직이는 이미지, 값에 따라 바뀌는 이미지 | `image`, `images` 또는 세로로 이어 붙인 `frames: 4`, `interval`, `value`, `choice`와 `cases` |
| `text` | 치환자를 쓰는 글 | `text`, `font`, `align`, `shadow` |
| `effects` | 물약 효과와 상태의 아이콘, 남은 시간, 단계 | `size`, `columns`, `rows`, `spacing`, `show`(`all`, `buff`, `debuff`), `source`(`potions`, `statuses`), `exclude`, `images`, `background`, `time`, `level`, `blink`, `sort` |

- **공통 설정:** `at` 또는 `x`, `y`, `when`(액션의 `if`와 같은 조건), `color`, `scale`. 이미지와 막대, `icons`는 `align`으로 x가 가운데나 오른쪽 끝을 뜻하게 할 수 있습니다.
- **`at`:** `health`, `food`, `armor`, `air`, `experience`, `hotbar`, `offhand`, `message`. 함께 적은 `x`, `y`만큼 옮깁니다.
- **`value`:** `health`, `absorption`, `shield`, `food`, `saturation`, `armor`, `air`, `experience`, `attack`, `mount`, `gauge 이름`, `track 이름`, `cooldown 기술`, `status 상태`, `"<치환자>/100"`, `50%`, `stat.power` 같은 수식. `max`로 최댓값을 따로 적을 수 있습니다.
- **`hide`:** `health`, `food`, `armor`, `air`, `experience`, `hotbar`, `crosshair`, `mount-health`, `jump-bar`, `locator-bar`, `effects`. `effects`는 HUD가 보이는 플레이어에게만 적용되고, **나머지는 팩에서 지우므로 HUD를 끈 플레이어에게도 보이지 않습니다.** 경험치 레벨의 숫자는 숨길 수 없습니다.
- **효과 아이콘:** `pack/hud/effects/speed.png`처럼 효과 이름의 PNG를 두면 그 이미지를 쓰고, 없으면 바닐라 이미지를 씁니다. `myhud/effects`에 두면 그 HUD에만 적용됩니다. `statuses` 콘텐츠의 상태는 같은 이름의 이미지가 있을 때만 보이며, `tags`에 `buff`나 `debuff`를 적어 구분합니다.
- **바닐라 이미지:** `image: minecraft:item/apple`처럼 쓸 수 있습니다. 크기가 다르면 `size: [가로, 세로]`를 적으세요.

```java
HudLayout.builder(this, "energy")
        .images(TextureSource.resource(this, "hud/energy"))     // JAR 안의 폴더
        .element("mana", Map.of("type", "bar", "x", -186, "y", -20, "empty", "frame", "full", "mana", "value", "gauge mana"))
        .register();
Hud.fromId("myplugin:energy").hide(player);
```

알아 둘 점:

- 위치는 화면 가운데를 기준으로만 정할 수 있습니다. 창 크기에 따라 달라지는 왼쪽 끝이나 오른쪽 끝에는 고정할 수 없습니다.
- 이미지는 가로 256픽셀까지이고, 화면 아래에서 321픽셀보다 위에는 그릴 수 없습니다. 기본 글꼴은 영문, 숫자, 기호만 되고 화면 아래에서 73픽셀까지입니다. TTF를 쓰면 두 제한이 없지만 Spigot에서는 쓸 수 없습니다.
- `bottom`은 액션바로 그립니다. SnowLibrary로 보낸 액션바 메시지는 HUD와 함께 보이지만, 다른 플러그인이 직접 보낸 메시지는 HUD와 번갈아 보일 수 있습니다.
- `top`은 노란 보스바로 그리며 노란 막대는 투명해집니다. 다른 색은 `pack.hud.bossbar-color`에서 고르세요. 다른 보스바가 먼저 떠 있으면 그만큼 내려갑니다.
- 팩을 적용하지 않은 플레이어에게는 표시하지 않습니다. `pack.delivery.enabled: false`로 팩을 직접 배포하면 적용 여부를 알 수 없어 모두에게 표시합니다.
- 1.21.4 미만에서는 이미지 뒤에 옅은 그림자가 생깁니다.

## 컷신

원하는 곳에서 `/snowlib cutscene point <이름> [초]`를 실행할 때마다 지금 보는 위치가 장면 끝에 추가됩니다. 초는 앞 위치에서 여기까지 걸리는 시간입니다. `/snowlib cutscene play <장면> [대상]`으로 재생합니다.

```yaml
intro:
  world: world
  points:
    - {at: 0, pos: [0.5, 120, 0.5], yaw: 0, pitch: 30}
    - {at: 4, pos: [20, 110, 20], yaw: 90, pitch: 10}
  events:
    - at: 2
      run:
        - title <gold>깨어난 골렘
        - mob-animation boss roar
        - sound snowlib:boss.roar
  smooth: true       # false면 직선
  skippable: true    # 웅크리면 건너뜀
  return: true       # false면 마지막 위치에 남음
```

```java
Cutscene.fromId("intro").play(player).thenAccept(finished -> { ... }); // 원래 자리로 돌아온 뒤 실행
```

보는 동안 관전 모드가 되고, 끝나면 원래 자리와 게임 모드로 돌아갑니다. 도중에 나가거나 서버가 꺼져도 다시 접속할 때 되돌립니다. 한 장면은 한 월드 안에서만 움직입니다.
