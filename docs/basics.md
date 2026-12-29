[← README](../README.md)

# 기본 도구

- [텍스트와 치환자](#텍스트와-치환자)
- [여러 언어](#여러-언어)
- [명령어](#명령어)
- [설정 파일](#설정-파일)
- [아이템](#아이템)
- [GUI](#gui)
- [입력 창과 폼](#입력-창과-폼)
- [데이터 저장소](#데이터-저장소)
- [레지스트리와 영속 저장](#레지스트리와-영속-저장)
- [이벤트와 스케줄러](#이벤트와-스케줄러)
- [쿨다운](#쿨다운)
- [서버 버전과 게임 데이터 조회](#서버-버전과-게임-데이터-조회)
- [Kotlin DSL](#kotlin-dsl)

## 텍스트와 치환자

`SnowText`는 MiniMessage 형식 문자열을 보관하고 `build` 또는 출력 시 변수를 적용합니다. `with(key, value)`는 값을 일반 문자열로 치환하고 MiniMessage 태그로 해석되지 않도록 이스케이프합니다. 의도적으로 MiniMessage 조각을 삽입하려면 `raw(key, miniMessage)`를 사용하세요.

```java
SnowText text = SnowText.of("<prefix><gold>안녕하세요, <name>!")
        .with("prefix", "<gray>[상점]</gray> ")
        .with("name", player.getName());

text.send(player);
text.actionBar(player);
text.title(player, SnowText.of("<gray>상점에 오신 것을 환영합니다"));
String plain = text.plain(player);
```

플러그인 치환자는 `<키>` 또는 `<키:인자1:인자2>` 형태입니다. 보통 `SnowRegistry.placeholders().register(plugin, key, resolver)`로 등록하고, 반환 문자열은 안전을 위해 일반 텍스트로 취급합니다. `registerRaw`는 반환값을 MiniMessage로 해석하므로 신뢰할 수 있는 입력에만 사용하세요. resolver의 sender는 콘솔 등에서 `null`일 수 있으며, `null` 반환은 빈 문자열이 됩니다. PlaceholderAPI가 설치되어 있고 출력 context가 플레이어일 때 `%placeholder%` 형식도 처리합니다.

`%...%`는 템플릿과 `raw` 값에서만 변환하므로 `with`로 넣은 플레이어 입력은 그대로 표시됩니다. 변환 결과는 일반 텍스트로 취급하며 `§` 색 코드만 반영합니다.

내장 플레이스홀더는 별도 등록 없이 사용할 수 있습니다.

| 태그 | 값 |
| --- | --- |
| `<player>` | sender 이름 |
| `<uuid>` | 플레이어 UUID |
| `<world>` | 플레이어의 현재 월드 이름 |
| `<x>`, `<y>`, `<z>` | 플레이어의 블록 좌표 |
| `<ping>` | 플레이어 ping |
| `<health>`, `<max_health>`, `<absorption>`, `<food>`, `<armor>`, `<level>`, `<exp>`, `<air>` | 플레이어의 상태. `<exp>`와 `<air>`는 0부터 100까지 |
| `<shield>`, `<combo>`, `<fighting:10>` | 남은 보호막, 이어진 타격 횟수, 전투가 끝날 때까지 남은 초(10초 동안 싸우지 않으면 0) |
| `<t:글 이름>`, `<locale>` | [번역](#여러-언어)한 글, 보는 사람의 언어(`ko_kr`) |
| `<gamemode>`, `<facing>` | 게임 모드, 바라보는 방향(`n`, `ne`, `e` 등) |
| `<clock>`, `<day_time>` | 월드의 시각(`06:30`), `day` 또는 `night` |
| `<glyph:이름>` | 리소스팩의 글자 이미지. 다른 플러그인의 것은 `<glyph:플러그인:이름>` |
| `<shift:-8>` | 다음 글자를 옆으로 옮김(픽셀, 음수면 왼쪽). 팩에 글리프나 GUI 이미지가 있어야 동작 |
| `<client>` | `java` 또는 `bedrock` |
| `<tps>` | 최근 5초의 초당 틱 수 |
| `<server>`, `<network_online>`, `<network_online:이름>` | [여러 서버](network.md)를 이었을 때 이 서버의 이름, 전체 접속자 수, 서버나 묶음의 접속자 수 |
| `<online>` | 현재 온라인 플레이어 수 |
| `<max_players>` | 서버 최대 플레이어 수 |

`uuid`, `world`, 좌표 및 `ping`은 플레이어 context가 없으면 빈 문자열이며, `online`과 `max_players`는 sender와 관계없이 사용할 수 있습니다.

## 여러 언어

플레이어의 Minecraft 언어에 맞춰 글을 보여 줍니다. JAR의 `lang/ko_kr.yml`, `lang/en_us.yml`에 번역을 적고 읽습니다.

```java
SnowLang lang = SnowLang.load(this, "ko_kr", "en_us"); // 처음 것이 기본 언어

lang.send(player, "shop.bought", "item", "사과", "count", 3);
lang.title(player, "boss.start");
lang.broadcast("event.start");
```

```yaml
# lang/en_us.yml
shop:
  title: "<gold>Shop"
  lore: ["Line one", "Line two"]        # 여러 줄
  bought:                               # 수에 따라 글이 다르면 count로 고름
    one: "You bought one <item>"
    other: "You bought <count> <item>s"
```

GUI, 아이템, HUD, 홀로그램, 모든 yml에서는 `<t:shop.title>`이라고 적으면 보는 사람의 언어로 바뀝니다. 다른 플러그인과 이름이 겹치면 `<t:myplugin:shop.title>`로 적고, 값은 `<t:price:500>`처럼 붙여 번역의 `<arg1>`에 넣습니다. 플러그인 없이 yml만 쓴다면 `plugins/SnowLibrary/lang`에 같은 파일을 만드세요.

- 번역이 없으면 같은 말의 다른 나라(`en_gb` → `en_us`), 그다음 기본 언어를 씁니다. `/snowlib lang`이 빠진 글을 알려 줍니다.
- 서버 관리자가 `lang` 폴더에 `ja_jp.yml`을 추가하면 그대로 쓰입니다. 플러그인을 올리며 새로 생긴 글은 JAR의 내용으로 채워집니다.
- `SnowLang.locale(player, "en_us")`나 `language en_us` 액션으로 클라이언트와 다른 언어를 고르게 할 수 있습니다. `null`과 `language auto`는 되돌립니다.
- 아이템은 만들 때의 언어로 고정됩니다. 이미 가진 아이템은 바뀌지 않습니다.

## 명령어

`Commands` 메서드는 빌더를 반환하므로 연쇄 호출할 수 있습니다. 등록은 `SnowRegistry.registerCommand(plugin, command)` 또는 `Snow.get().commands().register(plugin, command)`로 합니다.

```java
Argument<Player> target = Arguments.player("target");
Argument<String> message = Arguments.greedy("message");

Commands.of("announce")
        .description("플레이어에게 공지를 보냅니다")
        .permission("example.announce")
        .argument(target)
        .argument(message)
        .suggests(context -> java.util.List.of("환영합니다"))
        .executes(context -> {
            Player player = context.get(target);
            String text = context.get(message);
            player.sendMessage(text);
        })
        .onError((context, error) -> context.reply("&c명령 처리 중 오류가 발생했습니다."));
```

주요 구성:

- `description`, `usage`, `aliases`: 도움말과 별칭을 설정합니다.
- `permission`, `permissionMessage`, `requires`: Bukkit 권한 및 추가 실행 조건을 설정합니다.
- `senders`, `playerOnly`, `consoleOnly`: 실행 가능한 sender 유형을 제한합니다.
- `argument`, `sub`: 인자와 하위 명령어를 정의합니다. 하위 명령어에도 별도 권한·인자·실행 함수를 설정할 수 있습니다.
- `flag("silent")`: 등록한 `-silent` 토큰을 `context.has("silent")`로 읽습니다.
- `cooldown(Duration)`, `confirm(Duration)`: 실행자별 쿨다운 또는 동일 명령 재입력 확인을 설정합니다.
- `async()`: 실행 함수를 비동기 executor에서 실행합니다. Bukkit API를 호출해야 한다면 해당 API에 적합한 scheduler로 다시 전환해야 합니다.
- `suggests`, `onError`, `broadcastToOps`, `noHelp`: 자동완성, 예외 처리, 명령 방송, 자동 도움말 동작을 제어합니다.

`Arguments`에는 문자열, greedy 문자열, 정수·실수 범위, 선택지, boolean, enum, 온라인 플레이어, 엔티티 선택자, 월드, 재료, 위치, 기간 parser가 있습니다. `GameArguments`는 registry 기반 게임 타입·아이템 스택·블록 데이터·오프라인 플레이어 인자를 제공합니다. `Arguments.players`는 `*`나 선택자로 여러 명을, `Arguments.pick(name, 목록, 이름)`은 내 목록에서 하나를, `Arguments.entry`와 `Arguments.content`는 정의한 항목을 고릅니다. 사용자 정의 인자는 `Arguments.custom(name, parser)`로 만듭니다. 인자 `width`는 읽을 토큰 수이며 `0`은 남은 토큰 전체를 소비합니다. 위치 인자는 `x y z` 세 토큰을 사용하고 `~` 상대 좌표를 지원합니다.

## 설정 파일

`SnowConfig.of(plugin, fileName)`은 설정 객체를 만들며 `.load()`가 파일 생성, YAML 읽기, 누락된 기본값 병합 및 설정 registry 등록을 수행합니다. 클래스 경로에 같은 리소스 파일이 있으면 초기 파일로 복사합니다. 기본값은 기존 사용자 값을 덮어쓰지 않으며, 설정에 새 기본값이 추가된 경우 파일에 저장됩니다.

```java
SnowConfig config = SnowConfig.of(this, "settings.yml")
        .defaults("messages.prefix", "<gray>[Example]</gray> ", "메시지 공통 접두사")
        .defaults("features.shop", true)
        .onReload(() -> getLogger().info("설정이 다시 적용되었습니다"))
        .load();

boolean enabled = config.getBoolean("features.shop", true);
SnowText message = config.text("messages.welcome");
```

값이 여러 개면 record로 한 번에 읽는 것이 편합니다. 없는 값은 기본값으로 채워 파일에도 적고, 틀린 값은 `arena.reward.gold은(는) 숫자여야 합니다`처럼 알려 줍니다.

```java
record Arena(int maxPlayers, Duration time, List<String> maps, Reward reward) {}
record Reward(double gold, Material item) {}

Arena arena = config.record("arena", new Arena(8, Duration.ofMinutes(5), List.of("desert"), new Reward(100, Material.DIAMOND)));
```

`getLocation`과 `setLocation`은 위치를 다룹니다. `getString`, `getInt`, `getLong`, `getDouble`, `getBoolean`, `getStringList`, `getEnum`, `getDuration`, `section`, `keys`, `contains`, `set`으로 접근할 수 있습니다. 기간은 초 단위 숫자 또는 `1d2h30m10s` 형태의 문자열을 읽습니다. `text(path)`와 `texts(path)`는 설정 최상위의 `prefix`가 있으면 메시지에 자동으로 `<prefix>` 치환값을 넣습니다. `reload()`는 파일을 다시 읽고 성공하면 기본값을 적용한 뒤 reload listener를 실행합니다. 변경 내용을 직접 저장하려면 `save()`를 호출하세요. YAML 문법 오류로 읽기에 실패하면 사용자의 파일을 보호하기 위해 다시 읽기에 성공할 때까지 저장하지 않습니다.

## 아이템

`SnowItem.of(Material)`은 새 아이템을 만들고, `SnowItem.of(ItemStack)`은 전달된 스택을 복사해 수정합니다. 이름·lore 등 텍스트는 `SnowText`의 일반 변수 치환 규칙을 따릅니다. `build(context)`는 context 기준으로 치환된 새 `ItemStack`을 만들고, `give(player)`는 인벤토리에 넣은 결과 맵을 반환합니다. `giveOrDrop(player)`는 남은 아이템을 월드에 떨어뜨립니다.

```java
ItemStack reward = SnowItem.of(Material.DIAMOND_SWORD)
        .name("<aqua><item>")
        .with("item", "서리 검")
        .lore("<gray>강화된 검", "<white>소유자: <player>")
        .enchant(Enchantment.SHARPNESS, 5)
        .id(this, "frost_sword")
        .build(player);
```

PDC 데이터는 `data` 또는 `tag`로 저장할 수 있으며, `SnowItem.id(plugin, id)`는 플러그인 네임스페이스의 커스텀 아이템 식별자를 기록합니다. `SnowItem.hasId(stack, plugin, id)`로 확인하세요. 색상 변경은 지원하는 아이템 메타데이터(가죽 방어구 및 포션 등)에 한정됩니다. Bukkit에서 지원하지 않는 메타 유형에 색상 설정을 강제하지 않습니다.

`attribute(attribute, amount)`와 YAML `attributes`의 modifier key는 재료, 이름과 설정값으로 자동 생성되므로 투구와 흉갑처럼 서로 다른 아이템의 효과는 합산됩니다. 똑같은 아이템을 양손에 들면 key가 같아 한 번만 적용됩니다.

## GUI

GUI는 열 때마다 각 viewer 기준으로 다시 렌더링합니다. 인벤토리 슬롯은 `0`부터 시작하고, `SnowGui.slot(row, column)`의 행·열은 `1`부터 시작합니다. 레이아웃 작업은 호출 순서대로 적용되며 나중에 배치한 내용이 앞의 내용을 덮습니다.

```java
SnowGui menu = SnowGui.of(this, "<dark_blue>보상")
        .rows(3)
        .border(SnowItem.of(Material.BLUE_STAINED_GLASS_PANE).name(" "))
        .set(SnowGui.slot(2, 5), SnowItem.of(Material.CHEST).name("<gold>열기"), click -> {
            click.player().sendMessage("보상을 열었습니다.");
            click.close();
        })
        .onOpen(session -> session.data().put("opened", true))
        .clickCooldown(4);

menu.open(player);
```

`editable(slots...)`로 지정한 상단 GUI 칸은 플레이어가 아이템을 넣고 뺄 수 있습니다. 지정하지 않은 상단 슬롯은 잠겨 있습니다. 기본적으로 플레이어 인벤토리에서 shift 이동·더블클릭 모으기는 차단되며, `lockPlayerInventory()`는 플레이어 인벤토리 클릭도 모두 차단합니다. 클릭·열기·닫기 핸들러 예외는 로그에 기록되고 GUI 동작은 계속됩니다. `GuiClick.close`, `back`, `open`은 인벤토리 이벤트 도중의 조작을 피하기 위해 다음 틱에 실행됩니다.

편집 가능한 칸에 넣은 아이템은 창을 닫아도 자동으로 반환되지 않습니다. `onClose`에서 `session.inventory()`를 읽어 돌려주거나 저장하세요.

열린 창의 제목은 `session.title("<gold>새 제목")`으로 바꿀 수 있으며 아이템과 페이지는 유지됩니다. 제목에 `<page>`나 `<pages>`가 있으면 페이지를 이동할 때 함께 갱신됩니다. 둘 다 위 [지원 버전](../README.md#지원-버전) 표의 조건을 만족하는 서버에서만 동작합니다.

### YAML GUI

`SnowConfig.gui(path)` 또는 `SnowGui.fromConfig(plugin, section)`으로 GUI를 만들 수 있습니다. `SnowRegistry.guis().define(config, path)`는 GUI를 등록하고 설정 reload 시 다시 생성합니다. 예를 들어 `guis.yml`에 다음과 같이 정의할 수 있습니다.

```yaml
shop:
  title: "<gold>상점"
  rows: 3
  border:
    material: BLUE_STAINED_GLASS_PANE
    name: " "
  items:
    welcome:
      slot: 13
      material: EMERALD
      name: "<green>환영합니다, <player>"
      lore:
        - "<gray>클릭하면 메시지를 보냅니다"
      actions:
        - "message <green>상점에 오신 것을 환영합니다!"
  pagination:
    slots: "10-16"
    items:
      first:
        material: DIAMOND
        name: "<aqua>상품"
  prev-page:
    slot: 18
    material: ARROW
    name: "<yellow>이전"
  next-page:
    slot: 26
    material: ARROW
    name: "<yellow>다음"
  close-button:
    slot: 22
    material: BARRIER
    name: "<red>닫기"
```

아이템 설정은 `material`, `amount`, `name`, `item-name`, `lore`, `enchantments`, `flags`, `hide-all`, `unbreakable`, `glow`, `custom-model-data`, `item-model`, `texture`, `armor`, `max-stack-size`, `rarity`, `damage`, `repair-cost`, `color`, `skull-texture`, `potion`, `attributes`를 지원합니다. `enchantments`는 `이름: 레벨` 맵이고, `attributes`는 `attribute`, `amount`, 선택적 `operation`·`slot` 필드를 가진 목록입니다. 슬롯 지정은 `slot`, `slots`(숫자 또는 범위), `area`(시작·끝 슬롯), `position: [행, 열]`, `row`, `column`을 사용할 수 있습니다. `pattern`과 `ingredients`를 이용해 문자 레이아웃을 정의할 수도 있습니다.

GUI YAML의 주요 옵션에는 `fill`, `border`, `fill-empty`, `editable`, `lock-player-inventory`, `refresh`, `click-cooldown`, `click-sound`, `parent`, `prev-page`, `next-page`, `back-button`, `close-button`, `on-open`, `on-close`와 `actions`·`left-actions`·`right-actions`·`shift-left-actions`·`shift-right-actions`·`middle-actions`가 있습니다. 목록형 `pagination.source`는 `SnowRegistry.guis().source(plugin, name, source)`로 제공자를 등록해 연결할 수 있습니다.

SnowLibrary 플러그인에는 다음 YAML action이 기본 등록되어 있습니다. `command`와 `console` 인자에는 플레이어 placeholder를 사용할 수 있고, `message`·`actionbar`·`title`은 플레이어 context의 placeholder를 적용한 MiniMessage 텍스트로 처리됩니다.

| Action | 사용법 | 동작 |
| --- | --- | --- |
| `close` | `close` | 클릭 창 또는 플레이어 인벤토리를 닫음 |
| `back` | `back` | 부모 GUI로 돌아감(클릭 handler에서 사용) |
| `refresh` | `refresh` | 현재 GUI 다시 그림(클릭 handler에서 사용) |
| `next-page` / `prev-page` | `next-page` | 페이지 이동(클릭 handler에서 사용) |
| `open` | `open shop` 또는 `open other:shop` | 이 플러그인 또는 지정 플러그인의 GUI를 엶 |
| `message` | `message <green>안녕하세요` | 플레이어 채팅 메시지 전송 |
| `actionbar` | `actionbar <yellow>알림` | 플레이어 action bar 전송 |
| `title` | `title 제목\|부제목` | 플레이어 제목 전송; 부제목은 생략 가능 |
| `sound` | `sound ui.button.click [volume] [pitch]` | 플레이어 위치에서 소리 재생. `snowlib:boss.roar`처럼 리소스팩의 소리도 가능 |
| `give` | `give snowlib:ruby 3` | 커스텀 아이템, 새 블록, 가구나 바닐라 아이템을 줌 |
| `heal` | `heal 6` | 체력 회복 (음수면 감소) |
| `effect` | `effect speed 10 2` | 효과를 초 단위 시간과 단계로 적용 |
| `launch` | `launch 1.5` | 바라보는 방향으로 날려 보냄 |
| `control` / `cleanse` | `control stun 2` | 행동 빼앗기(stun, root, silence, disarm, sleep, wound) / 모두 풀기 |
| `shield` / `protect` | `shield 10 5` | 초 단위 시간 동안 피해를 대신 받는 보호막 / 무적 |
| `modify` | `modify dealt 20 10` | 10초 동안 주는 피해 20% 증가. dealt, taken, lifesteal, reflect, healing |
| `shake` / `vignette` | `vignette 0.8 1` | 화면 흔들기 / 화면 가장자리를 붉게 |
| `damage` / `ignite` | `damage 4` / `ignite 3` | 피해를 주거나 초 단위로 불을 붙임 |
| `set` / `add` / `unset` | `add coins 5` | 플레이어 변수를 바꿈. [`<var:coins>`](content.md#액션-조건과-변수)로 읽음 |
| `loot` | `loot daily` | 드롭 테이블에서 뽑아 줌 |
| `dialogue` | `dialogue merchant` | 대화 시작 |
| `spawn-mob` | `spawn-mob ruby_golem` | 플레이어 앞에 커스텀 몹 소환 |
| `hud` | `hud show status` / `hud hide status` | HUD를 표시하거나 숨김 |
| `cutscene` | `cutscene intro` | 컷신 재생 |
| `mob-animation` | `mob-animation boss roar` | 64블록 안에서 `boss` 스코어보드 태그가 있는 몹 모델의 움직임 재생 |
| `command` | `command spawn` | 플레이어 권한으로 명령 실행; 앞의 `/`는 선택 |
| `console` | `console say <player> joined` | console sender로 명령을 예약 실행 |

`actions` 배열에는 임의의 등록 action을 순서대로 넣을 수 있습니다. 사용자 정의 action은 `SnowRegistry.actions().register(plugin, "myplugin:action", (context, args) -> { ... })`처럼 등록하며, action 이름은 전역에서 고유해야 합니다.

## 입력 창과 폼

```java
SnowInput.of(this, "<yellow>새 이름을 입력하세요")
        .initial("루비")
        .maxLength(16)
        .validate(text -> text.isBlank() ? "<red>한 글자 이상 입력하세요" : null)
        .ask(player)
        .thenAccept(answer -> answer.ifPresent(name -> rename(player, name)));
```

`type`으로 `CHAT`, `ANVIL`, `SIGN`, `DIALOG`를 고를 수 있고, 기본값 `AUTO`는 Dialog를 쓸 수 있으면 Dialog, 아니면 모루입니다. 검사에 실패하면 이유를 보여 주고 다시 묻습니다. 닫거나 시간이 지나거나 나가면 빈 값이 전달됩니다.

여러 값은 폼으로 받습니다. Dialog가 없는 서버에서는 채팅으로 하나씩 묻습니다.

```java
SnowForm.of(this, "<gold>길드 만들기")
        .text("name", "이름", "", 16)
        .number("size", "최대 인원", 5, 50, 5, 20)
        .toggle("open", "누구나 가입", true)
        .open(player)
        .thenAccept(result -> result.ifPresent(form -> create(form.text("name"), (int) form.number("size"), form.enabled("open"))));
```

결과는 플레이어를 소유한 스레드에서 전달되므로 바로 플레이어를 바꿀 수 있습니다. 표지판 입력은 근처 빈칸에 표지판을 잠깐 놓았다가 지웁니다.

## 데이터 저장소

플레이어 데이터는 접속할 때 불러오고, 나갈 때와 5분마다 바뀐 것만 저장합니다.

```java
record Stats(int level, int coins) {}

private PlayerData<Stats> stats;

@Override
public void onEnable() {
    stats = PlayerData.builder(this, "stats", Stats.class, () -> new Stats(1, 0)).build();
}

int coins = stats.get(player).coins();
stats.update(player, old -> new Stats(old.level(), old.coins() + 10));
stats.edit(offlineUuid, old -> new Stats(old.level(), 0));   // 접속하지 않은 플레이어
```

값은 플러그인 폴더의 `data.db`에 JSON으로 저장됩니다. record, 필드가 있는 클래스, 목록, 맵, enum, UUID를 쓸 수 있고 `ItemStack`이나 `Location`은 문자열로 바꿔야 합니다. 데이터를 불러오지 못하면 원래 값을 덮어쓰지 않도록 접속을 막습니다.

MySQL을 쓰거나 표를 직접 다루려면 `SnowDatabase`를 사용하세요.

```java
SnowDatabase db = SnowDatabase.of(config, "database");   // type, file, host, port, database, user, password
PlayerData.builder(this, "stats", Stats.class, () -> new Stats(1, 0)).database(db).build();

db.update("UPDATE shops SET price = ? WHERE name = ?", 100, "ruby");
db.query("SELECT name FROM shops", row -> row.getString(1)).thenAccept(names -> { ... });
db.transaction(connection -> { ... });   // 예외가 나면 모두 취소
```

표의 구조를 바꿀 때는 `migrate`에 단계를 뒤로 더해 갑니다. 아직 실행하지 않은 단계만 차례로 실행합니다. 같은 일을 여러 번 할 때는 `batch`가 빠릅니다.

```java
db.migrate("shop",
        "CREATE TABLE shops (id VARCHAR(36) PRIMARY KEY, price INT)",
        "ALTER TABLE shops ADD COLUMN name VARCHAR(40)");           // 다음 버전에서 추가
db.batch("INSERT INTO shops (id, price) VALUES (?, ?)", rows);
```

플레이어에 속하지 않는 값은 `DataMap`으로, 블록 하나에 붙는 값은 `BlockData`로 저장합니다.

```java
DataMap<Warp> warps = DataMap.of(this, "warps", Warp.class);   // 메모리에 두고 바꿀 때마다 저장
warps.put("spawn", new Warp("world", 0, 64, 0));

BlockData.set(this, block, "owner", player.getUniqueId().toString());   // 청크와 함께 저장
String text = SnowItem.save(itemStack);                                  // 아이템 ↔ 글
```

- 작업은 전용 스레드에서 실행됩니다. 결과로 월드나 플레이어를 바꾸려면 `SnowScheduler`로 넘기세요.
- 드라이버는 서버에 든 것을 사용하며, 플러그인이 비활성화되면 남은 작업을 마치고 닫힙니다.
- 여러 서버가 같은 MySQL을 쓰면 [네트워크](network.md)를 켜세요. 켜지 않으면 프록시로 서버를 옮길 때 이전 서버가 저장하기 전에 불러올 수 있습니다.

## 레지스트리와 영속 저장

레지스트리는 등록된 기능을 관리하는 공용 저장소입니다. 키 비교는 대소문자를 구분하지 않습니다. 명령어·설정·GUI는 플러그인 소유 키(`plugin:key`)를 사용해 이름 충돌을 분리하고, 사용자 정의 registry·액션·치환자 키는 전역으로 유일해야 합니다. 플러그인 비활성화 시 해당 플러그인이 소유한 항목이 자동 해제됩니다.

사용자 정의 타입은 `Snow.get().custom(id, type, keyOf)`로 registry를 생성합니다. 같은 `id`를 다시 요청하면 같은 registry 인스턴스를 돌려주며, 기존과 다른 타입을 지정하면 예외가 발생합니다.

```java
record PlayerProfile(String name, int level) {}

CustomRegistry<PlayerProfile> profiles = Snow.get().custom(
        "profiles", PlayerProfile.class, PlayerProfile::name);

profiles.persist(this, "profiles.yml", RegistrySerializer.record(PlayerProfile.class))
        .autoSave(this, 20 * 60);

profiles.register(this, new PlayerProfile("Alex", 12));
profiles.save(this);
```

`persist`는 `<plugin data folder>/<fileName>`의 YAML을 불러오고, `RegistrySerializer`는 값과 YAML 호환 `Map<String, Object>` 사이의 변환을 맡습니다. `RegistrySerializer.record`는 record 구성요소 중 기본형, 문자열, enum, UUID, 리스트·맵을 지원합니다. Bukkit `ConfigurationSerializable` 타입에는 `RegistrySerializer.serializable`을 사용할 수 있으며, 해당 타입 등록은 Bukkit 요구사항을 따릅니다. `autoSave` 주기는 틱 단위이며 파일 쓰기는 비동기입니다. 플러그인 비활성화 시 현재 값을 먼저 저장한 다음 해당 소유 항목을 정리합니다. 이 저장은 플러그인의 `onDisable()`보다 먼저 실행되므로 `onDisable()`에서 바꾼 값은 저장되지 않습니다.

읽지 못한 항목은 경고를 남기고 건너뛰지만 파일에는 원본을 유지합니다. 같은 key로 새 값을 등록하면 새 값으로 바뀝니다.

## 이벤트와 스케줄러

람다 기반 이벤트 구독 예시:

```java
EventSubscription subscription = Snow.get()
        .listen(this, PlayerJoinEvent.class)
        .priority(EventPriority.MONITOR)
        .handle(event -> SnowText.of("<green>환영합니다, <name>!")
                .with("name", event.getPlayer().getName())
                .send(event.getPlayer()));

// 직접 구독을 해제해야 할 때
subscription.unsubscribe();
```

builder에는 다음을 이어 적을 수 있습니다.

- `filter(조건)`, `ignoreCancelled()`, `priority(우선순위)`
- `of(entity)`: 그 플레이어나 엔티티의 이벤트만
- `once()`, `limit(횟수)`, `expire(시간)`: 저절로 그만 받기

다음 행동 하나만 기다릴 때는 `waitFor`가 편합니다.

```java
SnowText.of("<yellow>보호할 상자를 클릭하세요").send(player);
SnowEvents.waitFor(plugin, PlayerInteractEvent.class, event -> event.getPlayer() == player && event.hasBlock(), Duration.ofSeconds(20))
        .thenAccept(found -> found.ifPresent(event -> protect(event.getClickedBlock())));
```
 `SnowEvents.on(plugin, Event.class, handler)`는 단순 구독 편의 메서드입니다. Kotlin에서는 `Plugin.listen<E> { ... }`와 `Listener.unregister()` 확장 함수를 사용할 수 있습니다.

`SnowScheduler.of(plugin)`은 `global()`, `async()`, `region(location)`, `entity(entity)` executor를 제공합니다. `run`, `runLater`, `runTimer`의 지연과 반복 주기는 틱 단위이고, `Duration`을 받는 메서드도 있습니다.

```java
SnowExecutor executor = SnowScheduler.of(plugin).entity(player);
executor.after(Duration.ofSeconds(3), () -> open(player));                       // 나중에 한 번
executor.repeat(5, Duration.ofMillis(200), i -> shoot(i));                       // 다섯 번
executor.during(Duration.ofSeconds(1), 1, progress -> move(progress), this::end); // 0~1의 진행도로 1초 동안
```

순서대로 이어지는 일은 `SnowSequence`, 카운트다운과 상태 머신은 [도구 모음](toolkit.md#흐름)을 쓰세요. Folia에서 월드·엔티티 상태를 다룰 때는 해당 대상의 `region` 또는 `entity` executor를 사용하고, 임의의 비동기 executor에서 Bukkit API를 호출하지 마세요. `runOwned(entity, task)`와 `runOwned(location, task)`는 현재 실행 위치가 소유 스레드가 아니면 작업을 적절한 executor로 전달합니다. 서버 종료 또는 플러그인 비활성화 때 플러그인 소유 scheduler의 작업은 취소됩니다. `cancelAll()`을 직접 호출할 때 Paper·Folia에서는 전역·비동기 작업만 취소되므로, 리전·엔티티 작업은 반환된 `SnowTask`로 취소하세요.

## 쿨다운

`Snow.get().cooldowns(id)`는 ID별 독립 쿨다운 저장소를 돌려줍니다. 보통 UUID를 플레이어 식별자로 사용합니다. `tryUse(uuid, duration)`은 사용 가능할 때 즉시 쿨다운을 설정하고 `true`를 반환하며, 아직 대기 중이면 `false`를 반환합니다. 남은 시간은 `remaining`, 상태는 `isReady`, 초기화는 `reset` 또는 `resetAll`로 처리합니다.

한 줄로 확인과 안내를 함께 하려면 `use`를 씁니다. `set`과 `reduce`로 남은 시간을 바꿀 수도 있습니다.

```java
if (!heal.use(player, Duration.ofSeconds(30), left -> SnowText.of("<red>" + Numbers.time(left) + " 남았습니다").send(player))) return;
```

ID는 모든 플러그인이 공유하므로 `myplugin:heal`처럼 플러그인 이름을 접두사로 붙이세요. 상태는 메모리에만 있어 서버를 재시작하면 초기화됩니다. 하루에 한 번처럼 긴 대기시간은 `Cooldowns.saved(plugin, "daily")`로 만들면 이어집니다.

## 서버 버전과 게임 데이터 조회

`Snow.get().version()`은 비교 가능한 `MinecraftVersion`을 반환합니다. `Snow.get().lookup()`은 서버 버전마다 타입과 이름이 다른 소리와 속성을 같은 방법으로 찾습니다.

```java
if (Snow.get().version().isAtLeast("1.21.4")) {
    getLogger().info("1.21.4 이상의 서버입니다");
}

Snow.get().lookup().sound("ui.button.click")
        .ifPresent(sound -> player.playSound(player.getLocation(), sound, 1f, 1f));

Snow.get().lookup().attribute("attack_damage")
        .ifPresent(attribute -> getLogger().info("속성을 찾았습니다: " + attribute));
```

소리는 `ui.button.click`, `minecraft:ui.button.click`, `UI_BUTTON_CLICK` 형식을, 속성은 `attack_damage`, `generic.attack_damage`, `minecraft:attack_damage` 형식을 받습니다. 찾지 못하면 빈 `Optional`을 반환합니다. 명령어 자동완성에는 `soundKeys()`와 `attributeKeys()`를 사용할 수 있습니다.

## Kotlin DSL

`snowlib-api`에는 Kotlin 확장이 포함되어 있습니다. 콜백 없이 기다리는 `launch`를 비롯한 모든 확장은 [Kotlin 문서](kotlin.md)에 있습니다.

```kotlin
import io.github.lumpq.snowlib.kotlin.*

override fun onEnable() {
    command("hello") {
        description("플레이어에게 인사합니다")
        val target = player("target")
        runs {
            reply("안녕하세요, ${target().name}님!")
        }
    }
}
```

추가 확장에는 `Plugin.snowConfig`, `SnowConfig.value` delegate, `Plugin.listen`, `Plugin.global`·`Plugin.async`, `Entity.executor`, `Location.executor`, `SnowExecutor.later`·`every`, `String.mini`, `SnowText.vars`, `Plugin.placeholder`, `item`, `snowItem`, `ItemStack.edit`, `Plugin.gui`가 있습니다. 전투 기능에는 `Plugin.kit`, `Player.snow`, `LivingEntity.find`·`hit`·`shoot`·`aura`, `Plugin.waitFor`가 있습니다.

```kotlin
player.find { cone(5.0, 90.0).enemies().visible() }.forEach { player.hit(it, 8.0) { critical(25.0, 1.5) } }
player.shoot(plugin) { speed(25.0).homing(3.0).onHit { _, enemy -> player.hit(enemy, 6.0) } }
```
 기간 기반 scheduling DSL은 Kotlin `Duration`을 사용하며 틱 단위로 변환됩니다.
