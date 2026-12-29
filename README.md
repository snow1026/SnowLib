# SnowLibrary

Bukkit 계열 서버(Paper, Spigot, Folia)에서 게임 콘텐츠를 만드는 라이브러리 플러그인입니다. 명령어, GUI, 저장 같은 기본 작업부터 투사체, 보스전, 리소스팩 HUD까지 짧은 Java·Kotlin 코드나 yml로 만들 수 있습니다.

- **Minecraft 1.21 ~ 26.4**를 JAR 하나로 지원합니다. 서버에 맞는 모듈을 시작할 때 저절로 고릅니다.
- **정리 걱정이 없습니다.** 플러그인이 꺼지면 등록한 명령어, 이벤트, 작업, 저장소도 함께 정리됩니다.
- **부품만 제공합니다.** 정해진 직업이나 던전은 없습니다. 필요한 부품만 골라 원하는 게임을 만드세요.

```java
public final class MyPlugin extends JavaPlugin {
    private final SnowKit kit = SnowKit.of(this);

    @Override
    public void onEnable() {
        // 막대기를 들고 우클릭-좌클릭-우클릭하면 유도탄 세 발
        kit.combo().when(item -> item != null && item.getType() == Material.STICK)
                .add("RLR", player -> Shot.from(player).speed(20).homing(4).spread(3, 25)
                        .trail(Brush.of(Particle.FLAME))
                        .onHit((shot, enemy) -> Damage.of(6).attacker(player).critical(25, 1.5).deal(enemy))
                        .launch(this))
                .enable();
    }
}
```

## 목차

- [설치](#설치)
- [빠른 시작](#빠른-시작)
- [이렇게 만듭니다](#이렇게-만듭니다)
- [문서](#문서)
- [지원 버전](#지원-버전)
- [주의할 점](#주의할-점)
- [빌드](#빌드)

## 설치

**서버 관리자**는 [릴리스](https://github.com/snow1026/SnowLib/releases)의 `SnowLibrary-<버전>.jar`를 `plugins` 폴더에 넣고 서버를 다시 켜면 됩니다. `/snowlib debug`로 이 서버에서 동작하는 기능을 확인할 수 있습니다.

**플러그인 개발자**는 API를 컴파일 의존성으로 추가합니다. JAR에 함께 넣지 마세요.

```kotlin
repositories {
    mavenCentral()
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
}

dependencies {
    compileOnly("io.github.snow1026:snowlib-api:2.0.0-beta")
    compileOnly("org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT") // 지원할 가장 낮은 버전
}
```

`plugin.yml`에는 의존성을 적습니다. SnowLibrary가 먼저 켜지고, 없으면 플러그인이 켜지지 않습니다.

```yaml
name: MyPlugin
version: 1.0.0
main: example.MyPlugin
api-version: '1.21'
depend: [SnowLibrary]
```

Paper나 Folia 전용 플러그인이면 서버 API를 그 플랫폼의 것으로 바꾸세요. 아직 게시하지 않은 버전은 저장소에서 `./gradlew :snowlib-api:publishToMavenLocal`을 실행하고 `mavenLocal()`을 추가하면 쓸 수 있습니다.

## 빠른 시작

`SnowKit`은 플러그인에 묶인 도구 모음입니다. 설정, 명령어, GUI, 이벤트를 함께 쓰는 예입니다.

```java
public final class MyPlugin extends JavaPlugin {
    private final SnowKit kit = SnowKit.of(this);

    @Override
    public void onEnable() {
        SnowConfig config = SnowConfig.of(this, "config.yml")
                .defaults("welcome", "<gold>어서 오세요, <player>님!", "접속했을 때의 인사")
                .load();

        kit.on(PlayerJoinEvent.class, event -> config.text("welcome").send(event.getPlayer()));

        Argument<Player> target = Arguments.player("대상");
        kit.command("pay", command -> command.playerOnly().argument(target).argument(Arguments.integer("금액", 1, 10_000))
                .executes(ctx -> SnowText.of("<green><name>님에게 보냈습니다").with("name", ctx.get(target).getName()).send(ctx.player())));

        kit.command("menu", command -> command.playerOnly().executes(ctx -> kit.gui("<dark_aqua>메뉴").rows(3)
                .border(SnowItem.of(Material.CYAN_STAINED_GLASS_PANE).name(" "))
                .set(SnowGui.slot(2, 5), SnowItem.of(Material.DIAMOND).name("<aqua>선물 받기"), click -> {
                    SnowPlayer.of(click.player()).give("diamond", 1).sound("entity.player.levelup");
                    click.close();
                })
                .open(ctx.player())));
    }
}
```

문자열은 모두 [MiniMessage](https://docs.advntr.dev/minimessage/format.html) 형식입니다. `with`로 넣은 값의 태그는 글자 그대로 보이므로 플레이어의 입력을 넣어도 안전합니다.

## 이렇게 만듭니다

### 스킬

```java
kit.ability("fire_slash").name("<gold>화염 베기")
        .cost("mana", 20).cooldown(Duration.ofSeconds(8))
        .target(Targets.cone(5, 90))
        .onHit(Effects.damage("fire", "stat.power * 1.8"), Effects.control(Control.STUN, Duration.ofSeconds(1)))
        .register();

Ability.fromId("fire_slash").cast(player);
```

같은 기술을 yml로 적으면 서버를 끄지 않고 고칠 수 있습니다. 저장하면 바로 적용됩니다.

```yaml
# plugins/SnowLibrary/content/abilities/fire.yml
fire_slash:
  name: "<gold>화염 베기"
  cost: {mana: 20}
  cooldown: 8
  target: {type: cone, range: 5, angle: 90}
  effects:
    - {type: damage, element: fire, amount: stat.power * 1.8}
    - {type: control, control: stun, duration: 1}
```

### 보스전

```java
kit.boss(boss).bar("<red>화염 군주", BarColor.RED)
        .pattern("운석", 3, Duration.ofSeconds(6), fight -> Telegraph.circle(fight.randomPlayer().getLocation(), 4)
                .onHit(player -> Combat.damage(fight.boss(), player, 12)).start(this))
        .phase(50, phase -> phase.enter(fight -> Combat.modify(fight.boss(), Modifier.DEALT, 30, Duration.ofHours(1))))
        .onDefeat((fight, damage) -> reward(damage))
        .start();
```

### 미니게임

```java
kit.states(Phase.class)
        .state(Phase.WAITING, s -> s.when(() -> players.size() >= 4, Phase.PLAYING))
        .state(Phase.PLAYING, s -> s.enter(this::spawnAll).after(Duration.ofMinutes(5), Phase.ENDING))
        .state(Phase.ENDING, s -> s.enter(this::showResult).after(Duration.ofSeconds(10), Phase.WAITING))
        .start(Phase.WAITING);
```

### 성장과 뽑기

```java
Growth xp = Growth.power(100, 1.5);
int level = xp.levelOf(totalXp, 100);

Pity legendary = Pity.of(0.6).rising(74, 6).guaranteed(90);
if (legendary.roll(player.getUniqueId())) SnowPlayer.of(player).give("myplugin:excalibur", 1);
```

### 똑똑한 몹

```yaml
guard:
  type: zombie
  brain: {patrol: 8, detect: 16, angle: 140, chase: 1.2, attack: {damage: 4, every: 1s}, help: 12, leash: 28, flee: 20}
```

순찰하다가 보이면 쫓고, 놓치면 찾아보고, 다치면 도망칩니다. 저장하면 이미 서 있는 몹에도 바로 적용됩니다. 잘못 적으면 몇 번째 줄인지와 고치는 방법을 알려 줍니다.

### 인챈트, 펫, 무작위 던전

```java
kit.enchant("vampire").name("<red>흡혈").maxLevel(5).items("sword").chance("20 + level * 10")
        .onHit(Effects.on(Targets.self(), Effects.heal("damage * 0.1 * level"))).register();

kit.pet("bear").name("<white>흰곰").type("polar_bear").stat("defense", "level * 2").attack("3 + level", Duration.ofSeconds(1)).mount(0.35, 1).register();

RoomLayout.of(this).start(entrance).room(hall, 3).room(treasure, 1, 1).end(bossRoom).rooms(8, 12).build(corner)
        .thenAccept(layout -> layout.markers("mob").forEach(at -> guard.spawn(at)));
```

### 여러 서버와 거래 기록

```java
Network.sendToGroup(player, "lobby");                             // 가장 한가한 로비로
Network.message(friendId, "<green>같이 갈래요?");                  // 어느 서버에 있든
SharedMap<Integer> votes = SharedMap.of(this, "votes", Integer.class);
votes.update("desert", old -> old == null ? 1 : old + 1);          // 모든 서버가 함께 셈

Ledger.find().player(uuid).key("gold").last(Duration.ofHours(1)).undo();   // 한 시간 동안의 골드를 되돌리기
```

### Kotlin

```kotlin
player.launch(this) {
    val name = ask("길드 이름을 입력하세요") ?: return@launch
    repeat(3) { player.sendMini("<yellow>${3 - it}"); delay(1.seconds) }
    player.gold -= 100
    createGuild(player, name)
}
```

### 서버 없이 시험하기

```java
Zombie zombie = test.spawn(Zombie.class, 0, 5);
Ability.fromId("fire_slash").cast(player);
test.pass(Duration.ofSeconds(1));       // 기다리지 않고 1초를 보냄
assertTrue(zombie.getHealth() < 20);
```

### 새 아이템, 몹, HUD

PNG와 yml을 `plugins/SnowLibrary/pack`에 넣으면 서버가 리소스팩을 만들어 접속한 플레이어에게 보냅니다. `/snowlib pack example`로 예시 팩을, `/snowlib hud create my`로 체력 바 HUD를 만들어 보세요.

## 문서

| 문서 | 내용 |
| --- | --- |
| [전투와 스킬](docs/combat.md) | 대상 찾기, 피해, 기절과 보호막, 투사체, 장판, 예고 공격, 보스전, 웨이브, 적대감, 클릭 조합 |
| [몹의 행동](docs/ai.md) | 순찰, 발견, 추격, 수색, 도망, 동료, 직접 만든 행동 |
| [인챈트와 강화](docs/growth.md) | 커스텀 인챈트, 천장과 보호가 있는 강화, 강화 창, 보석 |
| [펫과 탈것](docs/pets.md) | 키우고 함께 싸우는 펫, 이동 키로 모는 탈것 |
| [구조물과 방 배치](docs/structures.md) | 건물 저장·회전·되돌리기, 무작위로 잇는 방 |
| [도구 모음](docs/toolkit.md) | `SnowKit`, 파티클과 화면 연출, 확률과 성장, 상태 머신, 카운트다운, 블록 편집, 길 찾기, 상점, 거래, 우편 |
| [게임 구성 요소](docs/systems.md) | 능력치, 마나, 상태, 기술, 레벨, 해금, 직업, 재화, 장비, 퀘스트, 파티와 길드, 던전, 순위표 |
| [기본 도구](docs/basics.md) | 텍스트, 여러 언어, 명령어, 설정, 아이템, GUI, 입력, 데이터 저장, 레지스트리, 이벤트, 스케줄러, 쿨다운,  |
| [커스텀 콘텐츠와 월드](docs/content.md) | 커스텀 아이템, 제작법, 가구, 몹, 드롭 테이블, 광석, 구역, NPC와 대화, 액션 조건 |
| [리소스팩](docs/pack.md) | 아이템·블록·갑옷·몹 모델, 새 블록, 글리프, 소리, 언어, 셰이더, 팩 병합과 배포 |
| [홀로그램, HUD, 컷신](docs/display.md) | 플레이어별 홀로그램, 사이드바와 이미지 HUD, 시점이 움직이는 장면 |
| [여러 서버 연동](docs/network.md) | Redis로 잇는 서버 이동, 알림, 함께 보는 값, 안전하게 이어지는 플레이어 데이터 |
| [거래 기록](docs/ledger.md) | 재화와 아이템의 기록, 찾기, 되돌리기 |
| [성능 측정](docs/performance.md) | 기술, HUD, 몹마다 쓰는 서버 시간, 느린 작업 알림 |
| [땅 보호와 Bedrock](docs/hooks.md) | WorldGuard, 직접 만든 땅 플러그인, Geyser와 Floodgate |
| [Kotlin](docs/kotlin.md) | 콜백 없이 기다리는 `launch`, 프로퍼티, 모든 기능의 DSL |
| [서버 없이 시험하기](docs/testing.md) | JUnit으로 기술, 피해, GUI, 몹의 행동 확인 |
| [서버 관리](docs/admin.md) | `/snowlib` 명령어, 자동 리로드, 기능 점검, 새 버전 알림, 웹 편집기 |
| [개발](docs/development.md) | 모듈 구조, 테스트 서버, 배포, 새 Minecraft 버전 추가 |

모든 기능을 쓰는 [모의 플러그인](snowlib-example/src/main/java/io/github/lumpq/snowexample)도 있습니다. 항목을 정의하지 않고 만드는 예는 [ExampleTools.java](snowlib-example/src/main/java/io/github/lumpq/snowexample/ExampleTools.java)를 보세요.

## 지원 버전

`mappings/version`의 각 모듈은 시작 버전부터 다음 모듈의 시작 버전 직전까지를 담당합니다. 서버보다 높은 Java를 요구하는 모듈은 선택하지 않습니다.

| 모듈 | 시작 버전 | Java |
| --- | --- | --- |
| `v1_21_R1` | 1.21 | 21 |
| `v1_21_R2` | 1.21.3 | 21 |
| `v1_21_R3` | 1.21.4 | 21 |
| `v1_21_R4` | 1.21.5 | 21 |
| `v1_21_R5` | 1.21.6 | 21 |
| `v1_21_R6` | 1.21.9 | 21 |
| `v1_21_R7` | 1.21.11 | 21 |
| `v26_1` | 26.1 | 25 |
| `v26_2` | 26.2 | 25 |
| `v26_3` | 26.3 | 25 |
| `v26_4` | 26.4 | 25 |

26.4보다 새로운 서버에서도 가장 최신 모듈인 `v26_4`가 선택됩니다. 맞는 모듈이 없거나 로드에 실패하면 경고를 남기고 기본 구현으로 동작하며, 이때 소리·속성 조회와 아래 표의 기능은 사용할 수 없습니다.

서버에 따라 동작이 달라지는 기능은 다음과 같습니다. 지원하지 않는 아이템 기능은 처음 한 번만 경고하고 무시합니다.

| 기능 | 조건 | 그 외 환경 |
| --- | --- | --- |
| `itemModel`, `tooltipStyle`, `enchantable`, `glider`, `armor` | 1.21.3 이상 | 무시 |
| `customModelData`의 여러 값 | 1.21.4 이상 | 첫 값만 정수로 적용 |
| `customModelDataStrings` | 1.21.4 이상 | 무시 |
| `GuiSession.title`로 열린 창의 제목 변경 | Paper·Folia, 또는 26.1 이상 | 변화 없음 |
| `SnowInput`, `SnowForm`의 Dialog 화면 | Paper·Folia 1.21.7 이상 | 모루 또는 채팅으로 입력 |
| 대화의 Dialog 화면 | Paper·Folia 1.21.7 이상 | 상자 창으로 표시 |
| 플레이어 모습의 NPC | 1.21.9 이상 | 주민으로 표시 |
| 몹의 행동(`brain`) | Paper·Folia는 서버의 길찾기 | Spigot은 직접 길을 찾아 이동 |
| 사이드바 HUD | Paper·Spigot | Folia는 스코어보드를 지원하지 않아 표시하지 않음 |
| click·hover·gradient·font·lang 등 MiniMessage 효과 | Paper·Folia | 효과를 제거하고 텍스트만 출력 |

## 주의할 점

- **스레드:** 월드와 엔티티는 서버 스레드에서만 다루세요. 비동기 결과는 `Flow`나 `SnowScheduler`로 돌아와서 씁니다. Folia에서는 그 엔티티나 위치의 executor에서 부르세요.
- **Folia:** 인스턴스와 사이드바 HUD는 지원하지 않습니다. 플레이어 사이의 거래는 두 사람이 가까이 있어야 합니다.
- **Spigot:** gradient, hover 같은 일부 MiniMessage 효과는 글만 표시됩니다.
- **저장되는 것:** 능력치, 재화, 목표 같은 [구성 요소](docs/systems.md)와 `PlayerData`, `DataMap`, `Mailbox`는 저장됩니다. `Combat`의 상태는 메모리에만 있습니다. `Pity`와 `Cooldowns`는 `saved`로 만들면 저장됩니다.
- SnowLibrary가 꺼진 뒤에 API를 부르면 `IllegalStateException`이 발생합니다.

## 빌드

JDK 25와 JDK 21이 필요합니다. 첫 빌드는 Paper 개발 번들을 내려받아 오래 걸립니다.

```shell
./gradlew build                 # Windows PowerShell은 .\gradlew.bat build
```

`build/libs/SnowLibrary-2.0.0-beta.jar`가 서버에 설치하는 파일입니다. 자세한 내용은 [개발 문서](docs/development.md)를 참고하세요.

문제는 [이슈](https://github.com/snow1026/SnowLib/issues)로 알려 주세요. `/snowlib debug`의 결과를 함께 적어 주시면 빨리 찾을 수 있습니다. 라이선스는 [Apache License 2.0](LICENSE)입니다.
