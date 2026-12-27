# SnowLibrary

SnowLibrary는 Bukkit 계열 서버 플러그인에서 반복되는 명령어, 설정, 텍스트, 아이템, GUI, 이벤트, 스케줄링, 데이터 저장 작업을 일관된 Java/Kotlin API로 제공하는 라이브러리 플러그인입니다. Paper·Spigot·Folia 플랫폼 어댑터를 포함하며, 서버 플랫폼은 시작 시 자동으로 감지됩니다.

하나의 JAR에 Minecraft 버전별 모듈이 함께 들어 있으며, 서버 버전에 맞는 모듈이 시작 시 자동으로 선택됩니다. 자세한 범위는 [지원 버전](#지원-버전)을 참고하세요.

## 목차

- [주요 기능](#주요-기능)
- [지원 버전](#지원-버전)
- [프로젝트 모듈](#프로젝트-모듈)
- [빌드 및 서버 설치](#빌드-및-서버-설치)
- [다른 플러그인에서 API 사용](#다른-플러그인에서-api-사용)
- [빠른 시작](#빠른-시작)
- [텍스트와 치환자](#텍스트와-치환자)
- [명령어](#명령어)
- [설정 파일](#설정-파일)
- [아이템](#아이템)
- [GUI](#gui)
- [리소스팩](#리소스팩)
- [커스텀 콘텐츠](#커스텀-콘텐츠)
- [액션 조건과 변수](#액션-조건과-변수)
- [드롭 테이블](#드롭-테이블)
- [커스텀 몹](#커스텀-몹)
- [광석 생성](#광석-생성)
- [구역](#구역)
- [NPC와 대화](#npc와-대화)
- [게임 구성 요소](#게임-구성-요소)
- [웹 편집기](#웹-편집기)
- [홀로그램](#홀로그램)
- [HUD](#hud)
- [컷신](#컷신)
- [입력 창과 폼](#입력-창과-폼)
- [데이터 저장소](#데이터-저장소)
- [레지스트리와 영속 저장](#레지스트리와-영속-저장)
- [이벤트와 스케줄러](#이벤트와-스케줄러)
- [쿨다운](#쿨다운)
- [서버 버전과 게임 데이터 조회](#서버-버전과-게임-데이터-조회)
- [Kotlin DSL](#kotlin-dsl)
- [내장 관리 기능](#내장-관리-기능)
- [개발 및 검증](#개발-및-검증)

## 주요 기능

| 영역 | 기능 |
| --- | --- |
| 텍스트 | MiniMessage, 안전한 변수 치환, 플러그인 치환자, PlaceholderAPI 연동, 채팅·액션바·타이틀 전송 |
| 명령어 | 체이닝 빌더, 하위 명령어, 타입화 인자와 자동완성, 권한·실행자 제한, 확인·쿨다운 |
| 설정 | YAML 기본값과 주석 병합, 타입 변환, reload listener, 설정 기반 아이템·GUI |
| 아이템 | 이름·lore·인챈트·속성·PDC·포션·가죽 색·머리 텍스처 등의 빌더 |
| GUI | 슬롯 레이아웃, 패턴, 페이지, 동적 아이템, 클릭 처리, 이동, 주기적 갱신, YAML 정의 |
| 레지스트리 | 명령어·설정·GUI·액션·치환자·사용자 정의 데이터의 플러그인 소유 등록 및 해제 |
| 리소스팩 | PNG·모델 JSON·bbmodel을 서버 버전에 맞는 팩으로 자동 변환, 외부 팩 병합, 자동 배포, 아이템·블록·갑옷·몹 모델과 애니메이션, 새 블록 추가, GUI 배경, 글리프, 소리, 언어, 셰이더. 새 블록의 단단함·도구·빛, 몹의 부위별 피해 |
| 커스텀 콘텐츠 | 동작이 있는 아이템, 커스텀 아이템 제작법, 앉을 수 있는 가구를 YAML이나 코드로 정의 |
| 월드와 몹 | 기술·보스바·드롭이 있는 커스텀 몹, 드롭 테이블, 광석 생성, 구역, NPC와 선택지 대화 |
| 게임 구성 요소 | 수식으로 정하는 능력치·게이지·상태·피해 계산·기술, 레벨과 해금, 무작위 옵션과 장비 칸, 목표, 재화, 그룹, 인스턴스, 순위표 |
| 편집 | 브라우저에서 아이템·제작법·GUI를 미리 보며 고치는 웹 편집기 |
| 화면과 연출 | 플레이어별 홀로그램, 보스바·액션바·사이드바 HUD, 이미지로 그리는 체력 바와 효과 목록, 시점이 움직이는 컷신 |
| 입력 | 채팅·모루·표지판·Dialog로 글 받기, 여러 값을 받는 폼 |
| 데이터 저장 | SQLite·MySQL 비동기 저장소, 플레이어 데이터 자동 로드와 저장 |
| 실행 | 전역·비동기·리전·엔티티 단위 실행 추상화와 이벤트 람다 구독 |
| 버전 호환 | 서버 버전 비교, 소리·속성 이름 조회, 버전별 아이템 기능 자동 처리 |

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
| 사이드바 HUD | Paper·Spigot | Folia는 스코어보드를 지원하지 않아 표시하지 않음 |
| click·hover·gradient·font·lang 등 MiniMessage 효과 | Paper·Folia | 효과를 제거하고 텍스트만 출력 |

## 프로젝트 모듈

| 모듈 | 역할 |
| --- | --- |
| `snowlib-api` | 플러그인이 컴파일 시 사용하는 공개 Java API 및 Kotlin 확장 DSL |
| `snowlib-pack` | 리소스팩 변환 엔진. Bukkit에 의존하지 않아 서버 없이 테스트 가능 |
| `snowlib-core` | 명령어, 설정, GUI, 아이템, 레지스트리 등 플랫폼 공통 구현 |
| `snowlib-plugin` | 서버에 설치하는 `SnowLibrary` 플러그인; 공개 API와 플랫폼 구현을 단일 shaded JAR로 묶음 |
| `snowlib-example` | 공개 API만 써서 만든 모의 플러그인. 배포하지 않음 |
| `mappings:platform:paper` | Paper 명령·텍스트·스케줄러 어댑터 |
| `mappings:platform:paper-dialog` | Paper 1.21.7 이상의 Dialog 화면 |
| `mappings:platform:spigot` | Spigot 명령·텍스트·스케줄러 어댑터 |
| `mappings:platform:folia` | Folia 리전·엔티티 스케줄러 어댑터 |
| `mappings:version:*` | Minecraft 버전별 아이템·registry·인벤토리 구현 |

## 빌드 및 서버 설치

빌드에는 JDK 25와 JDK 21이 필요합니다. 공통 모듈과 1.21 계열 모듈은 Java 21 바이트코드로, 26.x 모듈은 Java 25 바이트코드로 컴파일됩니다. 첫 빌드에서는 버전 모듈마다 Paper 개발 번들을 내려받으므로 시간이 걸립니다.

저장소 루트에서 플러그인을 빌드합니다.

```shell
./gradlew build
```

Windows PowerShell에서는 다음 명령을 사용합니다.

```powershell
.\gradlew.bat build
```

빌드 결과 `build/libs/SnowLibrary-1.1.0.jar`를 서버의 `plugins/` 디렉터리에 넣고 서버를 시작합니다. `snowlib-plugin` 모듈의 `shadowJar`가 API, core, 리소스팩 엔진, 세 플랫폼 어댑터와 모든 버전 모듈을 포함합니다. 이 JAR을 별도로 다시 shading할 필요는 없습니다.

## 다른 플러그인에서 API 사용

SnowLibrary는 **라이브러리 플러그인**으로 먼저 서버에 설치해야 합니다. 이를 사용하는 플러그인은 API를 컴파일 의존성으로 지정하고 `plugin.yml`에서 SnowLibrary를 의존하도록 선언합니다.

저장소에서 API를 로컬 Maven 저장소에 게시하려면:

```shell
./gradlew :snowlib-api:publishToMavenLocal
```

소비 플러그인의 Gradle 설정 예시:

```kotlin
repositories {
    mavenLocal()
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
}

dependencies {
    compileOnly("io.github.snow1026:snowlib-api:1.1.0")
    compileOnly("org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT") // 지원할 가장 낮은 버전
}
```

Paper 또는 Folia를 대상으로 하는 플러그인은 소비 플러그인의 서버 API 의존성을 해당 플랫폼이 제공하는 API로 맞추세요. `snowlib-api`는 Bukkit 클래스를 포함하거나 서버 API를 소비 플러그인에 전이하지 않습니다.

소비 플러그인의 `src/main/resources/plugin.yml`에는 다음 의존성을 추가합니다.

```yaml
name: ExamplePlugin
version: 1.0.0
main: example.plugin.ExamplePlugin
api-version: '1.21'
depend:
  - SnowLibrary
```

SnowLibrary의 플러그인 이름은 `plugin.yml`에 선언된 `SnowLibrary`입니다. `depend`를 사용하면 SnowLibrary가 먼저 활성화되어 `Snow.get()` 및 관련 정적 팩토리를 안전하게 사용할 수 있습니다. SnowLibrary가 비활성화된 시점에 API를 호출하면 `IllegalStateException`이 발생합니다.

## 빠른 시작

다음 예시는 기본 설정을 생성하고 명령어를 등록하는 Java 플러그인 코드입니다.

```java
package example.plugin;

import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExamplePlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        SnowConfig config = SnowConfig.of(this, "config.yml")
                .defaults("prefix", "<gray>[Example]</gray> ", "채팅 메시지 접두사")
                .load();

        Argument<Player> target = Arguments.player("target");
        Commands hello = Commands.of("hello")
                .description("접속 중인 플레이어에게 인사합니다")
                .argument(target)
                .executes(context -> SnowText.of("<prefix><green>Hello, <target>!")
                        .raw("prefix", config.getString("prefix", ""))
                        .with("target", context.get(target).getName())
                        .send(context.sender()));

        SnowRegistry.registerCommand(this, hello);
    }
}
```

SnowLibrary API의 정적 진입점은 `Snow.get()`이며, `Commands.of`, `SnowConfig.of`, `SnowItem.of`, `SnowText.of`, `SnowGui.of`, `SnowScheduler.of` 같은 편의 팩토리도 제공합니다. 리소스가 플러그인별로 소유되는 기능은 항상 현재 `Plugin` 인스턴스를 전달해 등록하세요. 소유 플러그인이 비활성화되면 해당 플러그인의 등록 항목과 예약 작업은 정리됩니다.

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
| `<gamemode>`, `<facing>` | 게임 모드, 바라보는 방향(`n`, `ne`, `e` 등) |
| `<clock>`, `<day_time>` | 월드의 시각(`06:30`), `day` 또는 `night` |
| `<glyph:이름>` | 리소스팩의 글자 이미지. 다른 플러그인의 것은 `<glyph:플러그인:이름>` |
| `<shift:-8>` | 다음 글자를 옆으로 옮김(픽셀, 음수면 왼쪽). 팩에 글리프나 GUI 이미지가 있어야 동작 |
| `<online>` | 현재 온라인 플레이어 수 |
| `<max_players>` | 서버 최대 플레이어 수 |

`uuid`, `world`, 좌표 및 `ping`은 플레이어 context가 없으면 빈 문자열이며, `online`과 `max_players`는 sender와 관계없이 사용할 수 있습니다.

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

`Arguments`에는 문자열, greedy 문자열, 정수·실수 범위, 선택지, boolean, enum, 온라인 플레이어, 엔티티 선택자, 월드, 재료, 위치, 기간 parser가 있습니다. `GameArguments`는 registry 기반 게임 타입·아이템 스택·블록 데이터·오프라인 플레이어 인자를 제공합니다. 사용자 정의 인자는 `Arguments.custom(name, parser)`로 만듭니다. 인자 `width`는 읽을 토큰 수이며 `0`은 남은 토큰 전체를 소비합니다. 위치 인자는 `x y z` 세 토큰을 사용하고 `~` 상대 좌표를 지원합니다.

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

`getString`, `getInt`, `getLong`, `getDouble`, `getBoolean`, `getStringList`, `getEnum`, `getDuration`, `section`, `keys`, `contains`, `set`으로 접근할 수 있습니다. 기간은 초 단위 숫자 또는 `1d2h30m10s` 형태의 문자열을 읽습니다. `text(path)`와 `texts(path)`는 설정 최상위의 `prefix`가 있으면 메시지에 자동으로 `<prefix>` 치환값을 넣습니다. `reload()`는 파일을 다시 읽고 성공하면 기본값을 적용한 뒤 reload listener를 실행합니다. 변경 내용을 직접 저장하려면 `save()`를 호출하세요. YAML 문법 오류로 읽기에 실패하면 사용자의 파일을 보호하기 위해 다시 읽기에 성공할 때까지 저장하지 않습니다.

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

열린 창의 제목은 `session.title("<gold>새 제목")`으로 바꿀 수 있으며 아이템과 페이지는 유지됩니다. 제목에 `<page>`나 `<pages>`가 있으면 페이지를 이동할 때 함께 갱신됩니다. 둘 다 위 [지원 버전](#지원-버전) 표의 조건을 만족하는 서버에서만 동작합니다.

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
| `damage` / `ignite` | `damage 4` / `ignite 3` | 피해를 주거나 초 단위로 불을 붙임 |
| `set` / `add` / `unset` | `add coins 5` | 플레이어 변수를 바꿈. [`<var:coins>`](#액션-조건과-변수)로 읽음 |
| `loot` | `loot daily` | 드롭 테이블에서 뽑아 줌 |
| `dialogue` | `dialogue merchant` | 대화 시작 |
| `spawn-mob` | `spawn-mob ruby_golem` | 플레이어 앞에 커스텀 몹 소환 |
| `hud` | `hud show status` / `hud hide status` | HUD를 표시하거나 숨김 |
| `cutscene` | `cutscene intro` | 컷신 재생 |
| `mob-animation` | `mob-animation boss roar` | 64블록 안에서 `boss` 스코어보드 태그가 있는 몹 모델의 움직임 재생 |
| `command` | `command spawn` | 플레이어 권한으로 명령 실행; 앞의 `/`는 선택 |
| `console` | `console say <player> joined` | console sender로 명령을 예약 실행 |

`actions` 배열에는 임의의 등록 action을 순서대로 넣을 수 있습니다. 사용자 정의 action은 `SnowRegistry.actions().register(plugin, "myplugin:action", (context, args) -> { ... })`처럼 등록하며, action 이름은 전역에서 고유해야 합니다.

## 리소스팩

`plugins/SnowLibrary/pack`에 파일을 넣으면 서버 버전에 맞는 리소스팩을 만듭니다. 서버를 시작할 때와 `/snowlib reload`, `/snowlib pack build`를 실행할 때 빌드합니다.

```text
plugins/SnowLibrary/pack/
├─ items/    아이템 PNG, 모델 JSON, bbmodel
├─ blocks/   바닐라 블록의 새 텍스처나 모델
├─ custom-blocks/ 새로 추가할 블록
├─ armor/    입었을 때 보이는 갑옷 텍스처
├─ mobs/     몹 모델과 바닐라 몹 텍스처
├─ gui/      GUI 배경 PNG
├─ font/     글자처럼 쓰는 PNG와 TTF 글꼴
├─ hud/      체력 바, 효과 목록 등 화면에 그릴 HUD
├─ sounds/   OGG Vorbis 소리
├─ lang/     ko_kr.yml 같은 언어 파일
├─ particles/ 파티클 이미지
├─ vanilla/  그 밖의 바닐라 텍스처 교체
├─ shaders/  버전별 셰이더
├─ raw/      가공 없이 포함할 assets 폴더와 pack.png
├─ merge/    합칠 다른 리소스팩 (zip 또는 폴더)
├─ cache/    ids.lock.yml (자동 생성, 삭제 금지)
└─ output/   SnowPack-<버전>.zip과 report.txt
```

### 예시 팩으로 시작하기

모든 기능을 담은 예시 팩이 플러그인에 들어 있습니다. 파일 구조와 설정을 참고하거나 서버에서 기능을 시험할 때 사용하세요.

| 명령 | 설명 |
| --- | --- |
| `/snowlib pack example` | 예시 파일을 `pack`과 `content` 폴더에 복사하고 빌드 |
| `/snowlib pack demo` | 아이템, 제작법, 가구, 갑옷, 새 블록, 몹, 소리, 홀로그램, HUD, 입력 창, 컷신 등을 하나씩 눌러 보는 메뉴 |
| `/snowlib pack example remove` | 예시 파일을 지우고 다시 빌드. 직접 고친 파일은 남김 |

예시 팩은 스펀지, 젖은 스펀지, 죽은 관 산호 블록, 베틀, 슬라임, 해, 케밥 그림, 하트·음표 파티클, 슬라임이 뛰는 소리의 바닐라 모습도 바꿉니다. 운영 중인 서버보다는 테스트 서버에 설치하세요. 원본은 [`snowlib-plugin/src/main/resources/example-pack`](snowlib-plugin/src/main/resources/example-pack)에 있습니다.

### 파일 이름과 설정

파일 경로가 텍스처 ID가 됩니다. `items/weapon/ruby.png`의 ID는 `snowlib:weapon/ruby`이고, `snowlib:`은 생략할 수 있습니다. 파일 이름에는 영문, 숫자, `_`, `.`, `-`만 쓸 수 있으며 한글 이름은 경고를 남기고 건너뜁니다.

- **PNG만 넣으면** 모델과 정의 JSON을 자동으로 만듭니다.
- **`.json` 모델을 넣으면** 그 모델을 사용합니다. 모델이 참조하는 PNG는 같은 폴더나 `items` 아래에 두면 자동으로 연결됩니다. 대상 버전이 지원하지 않는 회전 각도는 가까운 값으로 바꾸고 경고합니다.
- **`.bbmodel`** 은 Blockbench 프로젝트를 그대로 넣으면 됩니다. 프로젝트에 포함된 텍스처를 꺼내 쓰고 그룹 회전도 계산합니다. 큐브만 지원하며 mesh가 있으면 경고하고 건너뜁니다. 모델 애니메이션은 몹에서만 재생됩니다.
- **`.png.mcmeta`** 가 있으면 함께 포함합니다.
- **같은 이름의 `.yml`** 로 세부 설정을 바꿀 수 있습니다.

| 위치 | 설정 | 의미 |
| --- | --- | --- |
| `items` | `handheld: true` | 검이나 도구처럼 쥔 모습으로 표시 |
| `items` | `materials: [diamond_sword]` | 1.21.3 미만에서 이 모양을 쓸 재료 (기본값 `paper`) |
| `gui` | `x: 0`, `y: 0` | 창 왼쪽 위 모서리 기준 이미지 위치(픽셀) |
| `hud` | [이미지로 만드는 HUD](#이미지로-만드는-hud) 참고 | yml 하나가 HUD 하나가 됨 |
| `blocks` | `blocks: [dirt, sand]` | 모양을 바꿀 블록 (기본값 파일 이름) |
| `blocks` | `alternatives: [ruby_2]` | 위치마다 무작위로 섞을 다른 블록 파일 |
| `blocks` | `random-rotation: true` | 위치마다 가로 방향을 무작위로 회전 |
| `blocks` | `states: {"facing=east": 90}` | 블록 상태별 회전. `[위아래, 가로]`로도 적을 수 있음 |

`cache/ids.lock.yml`은 파일이 늘어나도 이미 지급한 아이템이나 설치한 블록의 모양이 바뀌지 않도록 번호를 고정합니다. 서버를 옮길 때 함께 옮기세요.

### 아이템과 GUI에 적용

```java
// SnowLibrary 폴더의 텍스처
SnowItem.of(Material.DIAMOND_SWORD).texture(ItemTexture.fromId("weapon/ruby"));

// 플러그인이 제공하는 텍스처: ID는 exampleplugin:ruby_axe, exampleplugin:shop
ItemTexture axe = ItemTexture.fromResource(this, "items/ruby_axe.json");
GuiTexture shop = GuiTexture.builder(this, "shop")
        .source(TextureSource.file(this, "gui/shop.png"))
        .offset(0, 0)
        .build();

SnowGui.of(this, "<gold>상점").rows(6).texture(shop).open(player);
```

텍스처는 `fromId`, `fromPath`(data folder), `fromResource`(JAR), `fromImage`, `fromBytes`로 가져옵니다. `onEnable()`에서 등록하면 서버 시작 후 첫 빌드에 포함됩니다. 나중에 등록했다면 `Snow.get().pack().build()`를 호출하세요. YAML에서는 아이템과 GUI 정의에 `texture: weapon/ruby`처럼 적습니다.

### 블록

`blocks`에 PNG만 넣으면 같은 이름의 바닐라 텍스처(`textures/block/stone.png` 등)를 교체합니다. 모델이나 같은 이름의 `.yml`이 있으면 그 블록의 모델을 바꿉니다. **서버에 있는 그 블록 전체의 모양이 바뀝니다.** 기존 블록을 그대로 두고 추가하려면 [새 블록](#새-블록)을 사용하세요.

방향이 있는 블록은 `states`에 가능한 모든 상태를 적어야 합니다. 빠진 상태는 깨진 모델로 보입니다.

```java
BlockTexture.builder(this, "ruby_block")
        .source(TextureSource.file(this, "blocks/ruby_block.bbmodel"))
        .replaces(Material.REDSTONE_BLOCK)
        .register();
```

### 새 블록

`custom-blocks`에 PNG나 모델을 넣으면 바닐라 블록을 바꾸지 않고 새 블록이 추가됩니다. `/snowlib pack block ruby 16`으로 설치용 아이템을 받을 수 있습니다. 같은 이름의 yml에 쓸 수 있는 설정은 다음과 같습니다.

```yaml
name: "<red>루비 광석"
drop: snowlib:ruby     # diamond 같은 바닐라 아이템, 커스텀 아이템, loot:드롭테이블. self(기본값): 자기 자신, none: 없음
amount: 2
random-rotation: true
hardness: 3            # 바닐라 기준. 돌 1.5, 다이아몬드 광석 3, 흑요석 50
tool: pickaxe          # 빨리 캐는 도구: pickaxe, axe, shovel, hoe 또는 재료 이름. 목록도 가능
require-tool: true     # 위 도구로 캐야만 드롭됨
tool-tier: iron        # 이 등급 이상이어야 드롭됨 (require-tool 포함)
light: 15              # 밝기 0-15
actions:               # right-click, place, break
  right-click:
    - message <red>반짝이는 광석입니다
```

```java
CustomBlock ruby = CustomBlock.fromId("ruby");
player.getInventory().addItem(ruby.item(16));
ruby.place(block);
boolean isRuby = ruby.equals(CustomBlock.at(block));
```

`CustomBlockPlaceEvent`, `CustomBlockBreakEvent`(드롭 변경 가능), `CustomBlockInteractEvent`로 설치, 파괴, 오른쪽 클릭을 처리하거나 취소할 수 있습니다.

노트블록의 상태 중 바닐라에서 몹 머리를 올렸을 때만 쓰이는 350개를 빌려 표시합니다. 보통의 노트블록은 그대로 조율하고 연주할 수 있습니다.

- 위아래에 블록을 놓으면 클라이언트가 노트블록의 악기를 바꿔 그려 잠깐 깜빡입니다. `pack.custom-blocks.hide-flicker`(기본값 `true`)가 먼저 만든 25개의 깜빡임을 없앱니다. 대신 높은 음(24부터 차례로)으로 맞춘 보통 노트블록이 레드스톤 신호를 받는 동안 새 블록 모양으로 보일 수 있습니다. 노트블록 음악이 많은 서버에서는 `false`로 바꾸세요.
- 서버 전체에서 350개까지 만들 수 있고, 지운 블록의 번호도 `ids.lock.yml`에 남습니다.
- `hardness`와 `tool`을 적지 않으면 노트블록과 같습니다. 부수는 소리와 폭발 저항은 항상 노트블록과 같고, 피스톤으로 밀 수 없습니다.
- `light`는 블록에 붙은 빈칸에 보이지 않는 빛 블록(`minecraft:light`)을 놓아 밝힙니다. 사방이 막힌 블록은 빛나지 않습니다.
- 블록의 종류는 청크에 저장됩니다. WorldEdit처럼 블록 상태만 복사하면 모양은 같지만 새 블록으로 취급되지 않습니다.
- 노트블록 위에 몹 머리를 올리는 장식은 새 블록의 모양으로 보일 수 있습니다.

### 갑옷

`armor`에 `ruby_layer_1.png`(투구·흉갑·신발)와 `ruby_layer_2.png`(레깅스)를 넣습니다. 겉날개는 `ruby_wings.png`이며 재료가 겉날개(`ELYTRA`)인 아이템에만 적용됩니다. 없는 부분은 생략할 수 있습니다.

```java
SnowItem.of(Material.DIAMOND_CHESTPLATE).armor(ArmorTexture.fromId("ruby"));
```

YAML 아이템에는 `armor: ruby`로 적습니다. 1.21.3 이상에서만 동작하고 인벤토리 아이콘은 바뀌지 않으므로 필요하면 `texture`를 함께 지정하세요.

### 몹

`mobs`의 bbmodel과 모델 JSON은 새 몹 모델이 됩니다. 나머지 PNG는 `textures/entity` 아래의 같은 경로를 교체하므로 `mobs/zombie/zombie.png`는 좀비의 모습을 바꿉니다. 바닐라 경로는 Minecraft 버전마다 다를 수 있습니다.

```java
MobTexture golem = MobTexture.fromId("golem");
golem.apply(zombie);        // 이 좀비에만 모델 적용
MobTexture.clear(zombie);   // 원래 모습으로
```

모델은 투명하게 만든 몹에 Item Display로 태워 보여 줍니다. 적용 정보는 몹에 저장되어 재시작 후에도 유지됩니다.

bbmodel에 애니메이션이 있으면 뼈대(그룹)별로 나눠 재생합니다. 이름으로 용도가 정해집니다.

| 이름 | 재생 시점 |
| --- | --- |
| `idle` | 서 있을 때 |
| `walk` | 움직일 때 |
| `attack` | 공격할 때 |
| `shoot` | 화살 등을 쏠 때. 없으면 `attack` |
| `hurt` | 맞았을 때 |
| `spawn` | `apply`로 모델을 처음 적용할 때 |
| `death` | 죽을 때. 몹이 사라진 뒤에도 끝까지 재생 |
| 그 외 | `MobTexture.play(entity, "roar")`로 직접 재생, `MobTexture.stop(entity)`로 중지 |

회전, 이동, 크기와 linear·catmullrom·step 보간을 지원합니다. bezier는 직선으로 재생하고, `math.sin(...)` 같은 수식은 경고 후 0으로 처리합니다.

**부위별 피해**: bbmodel에서 이름이 `hitbox_`로 시작하는 그룹을 만들고 맞는 부분을 큐브로 감싸면 보이지 않는 히트박스가 되어 뼈대를 따라 움직입니다. 피해 배율은 같은 이름의 yml에 적습니다. 예를 들어 `mobs/golem.yml`은 다음과 같습니다.

```yaml
parts:
  head: 2      # hitbox_head 그룹을 맞히면 피해 2배
```

근접 공격과 화살에 적용됩니다. `MobPartDamageEvent`에서 맞은 부위를 확인하고 피해를 바꿀 수 있습니다. 몹의 판정 상자 밖으로 나온 히트박스도 맞지만, 이곳에 맞은 화살의 물약 효과와 밀치기는 적용되지 않습니다. 큐브 자체의 회전은 무시하고 똑바로 선 상자로 처리합니다.

- 큐브가 있는 그룹마다 엔티티가 하나씩 생깁니다. 몹이 많은 서버에서는 그룹 수를 줄이세요.

- 모델이 적용된 몹은 Bukkit `teleport`가 실패할 수 있습니다. `clear` 후 이동하고 다시 적용하세요.
- 몹이 맞으면 모델이 0.5초 동안 빨갛게 변합니다. 부모 모델만 참조하는 JSON처럼 자기 큐브(`elements`)가 없는 모델에는 적용되지 않습니다.
- 몹이 들고 있는 아이템과 갑옷은 그대로 보입니다.
- SnowLibrary를 제거하기 전에 `clear`하지 않은 몹은 투명한 채로 남습니다.

### 글리프와 글꼴

`font`에 PNG를 넣으면 채팅, 아이템 이름, 제목 등 모든 텍스트에 글자처럼 넣을 수 있습니다. `font/coin.png`는 `<glyph:coin>`입니다. 크기는 같은 이름의 yml에 `height`(기본값 9)와 `ascent`(기준선 위 높이, 기본값 8)로 정합니다.

```java
SnowText.of("<glyph:coin> <gold>100원").send(player);
```

TTF는 글꼴이 됩니다(Minecraft는 OTF를 읽지 못합니다). `font/title.ttf`는 `<font:snowlib:title>제목</font>`으로 사용하며, yml에 `size`, `oversample`, `shift: [x, y]`를 적을 수 있습니다.

### 소리

`sounds/boss/roar.ogg`의 ID는 `snowlib:boss.roar`입니다. OGG Vorbis만 사용할 수 있고, 거리와 방향이 적용되려면 모노여야 합니다.

```java
PackSound.fromId("boss.roar").play(boss.getLocation(), 1f, 1f);
```

YAML action에서는 `sound snowlib:boss.roar`처럼 namespace까지 적습니다. 같은 이름의 yml에 쓸 수 있는 설정은 `subtitle`, `volume`, `pitch`, `stream`(긴 음악), `alternatives`(무작위로 섞을 소리), `replaces`(바꿀 바닐라 소리)입니다.

### 언어

`lang/ko_kr.yml`에 문장을 적으면 클라이언트 언어에 맞는 문장이 보입니다. 단계로 나눠 적은 key는 `.`으로 이어집니다.

```yaml
menu:
  title: 메뉴    # <lang:menu.title>
```

### 파티클과 바닐라 텍스처

- `particles/lava.png`처럼 PNG를 바로 넣으면 같은 이름의 파티클 텍스처를 교체합니다.
- `particles/flame/0.png`, `1.png`처럼 폴더에 번호로 넣으면 `flame` 파티클이 그 이미지들을 사용합니다. 새 파티클 종류는 추가할 수 없습니다.
- 하늘, 날씨, 화면 요소처럼 전용 폴더가 없는 것은 `vanilla`에 바닐라 `textures` 폴더와 같은 경로로 넣습니다(예: `vanilla/environment/clouds.png`). 바닐라 경로는 버전마다 다를 수 있습니다. 예를 들어 해는 26.3에서 `environment/celestial/sun.png`입니다.

### 셰이더

셰이더는 버전마다 형식이 달라 자동으로 변환하지 않습니다. 버전 이름의 폴더에 넣으면 대상 버전에 맞는 것만 포함합니다.

```text
shaders/
├─ constants.yml                      BLUE: 0.8 → 파일의 ${BLUE}에 들어감
├─ 1.21.6-1.21.8/core/rendertype_text.fsh
└─ 26.1+/post_effect/creeper.json
```

폴더 이름은 `1.21.6`, `1.21.6-1.21.8`, `1.21.6+` 형식입니다. **맞지 않는 셰이더를 넣으면 클라이언트가 팩 전체의 적용에 실패할 수 있으니** 직접 시험한 버전만 적으세요. 서버가 새 후처리 효과를 켜는 공식 방법은 없으므로 바닐라 효과를 교체하는 방식만 가능합니다.

### 코드로 등록하기

위 기능은 모두 API로도 등록할 수 있습니다. `FontTexture`, `PackFont`, `PackSound`, `PackLanguage`, `ParticleTexture`, `VanillaTexture`, `ShaderPack`을 사용하세요.

```java
VanillaTexture.replace(this, "environment/clouds", TextureSource.resource(this, "clouds.png"));
ParticleTexture.replace(this, Particle.FLAME, TextureSource.resource(this, "f0.png"), TextureSource.resource(this, "f1.png"));
PackLanguage.register(this, "ko_kr", Map.of("menu.title", "메뉴"));
```

### GUI 이미지

GUI 이미지는 최대 256×256이며 6줄 상자 창은 176×222입니다. 이미지는 제목의 특수 문자로 그리므로 팩을 적용하지 않은 플레이어에게는 제목 앞에 깨진 문자가 보입니다.

### 다른 팩과 합치기

공용으로 쓸 리소스팩은 `pack/merge`에 zip이나 폴더로 넣으면 빌드할 때 합쳐집니다. 팩에 버전별 overlay가 있으면 대상 버전에 맞는 것만 적용합니다.

```yaml
pack:
  merge:
    plugins: true          # 다른 플러그인이 등록한 텍스처와 팩
    folder: true           # pack/merge 폴더
    on-conflict: priority  # error로 바꾸면 겹칠 때 빌드를 중단
    priority:              # 위에 있을수록 우선
      - folder:combat.zip
      - snowlib            # pack 폴더와 API로 만든 내용
      - plugin:MyPlugin
      - plugin:*
      - folder:*
```

언어, 소리, 폰트, atlas와 custom model data 목록은 항목끼리 합칩니다. 텍스처, 모델, 셰이더처럼 합칠 수 없는 파일이 겹치면 우선순위가 높은 것 하나만 사용하고 `output/report.txt`에 기록합니다.

플러그인은 자기 data folder의 팩을 등록할 수 있습니다.

```java
PluginPack.builder(this)
        .components("pack")        // pack/items, pack/blocks 등을 같은 규칙으로 변환
        .assets("combat.zip")      // 이미 완성된 팩
        .output("build/pack.zip")  // 이 플러그인의 내용만 담은 팩도 따로 저장
        .register();
```

모두 선택 사항입니다. `mergeIntoServer(false)`를 지정하면 서버 팩에 넣지 않고 `output`에만 저장하며, 이때는 플러그인이 직접 팩을 보내야 합니다.

### 플레이어에게 적용

기본적으로 플러그인이 HTTP 서버를 열어, 접속한 플레이어와 팩이 바뀔 때 접속 중인 플레이어에게 자동으로 보냅니다. 팩에 넣을 파일이 없으면 포트를 열지 않습니다.

| `pack.delivery` 설정 | 기본값 | 의미 |
| --- | --- | --- |
| `enabled` | `true` | 자동 배포와 HTTP 서버 사용 여부 |
| `mode` | `http` | `external`이면 HTTP 서버 대신 `url`의 파일을 사용 |
| `bind`, `port` | `0.0.0.0`, `8163` | HTTP 서버 주소. **방화벽과 공유기에서 이 포트를 열어야 합니다** |
| `public-url` | 비어 있음 | 플레이어가 접속할 주소(예: `http://pack.example.com:8163`) |
| `url` | 비어 있음 | `external` 방식에서 zip을 올려 둔 주소 |
| `required` | `false` | `true`면 팩을 거절한 플레이어의 접속을 끊음 |
| `prompt` | 안내 문구 | 적용 여부를 묻는 화면의 문구 |
| `resend-on-build` | `true` | 내용이 바뀌면 접속 중인 플레이어에게도 다시 보냄 |

`public-url`을 비우면 플레이어가 서버에 접속할 때 쓴 주소를 사용합니다. Spigot이거나 Velocity·BungeeCord 같은 프록시를 쓰면 직접 적으세요. HTTP 서버는 완성된 팩 파일만 제공합니다.

`external` 방식에서는 `output`의 zip을 직접 올려야 합니다. 다시 빌드해 내용이 바뀌면 zip도 다시 올려야 하며, 다르면 클라이언트가 적용을 거부합니다.

`pack.build.target`에 `["1.21.4", "26.4"]`처럼 버전을 적으면 버전별 zip을 만듭니다. `send`는 서버와 같은 버전의 파일을 기준으로 보냅니다.

아이템과 블록의 모델 애니메이션은 지원하지 않습니다.

## 커스텀 콘텐츠

`plugins/SnowLibrary/content`에 yml을 넣어 아이템, 제작법, 가구를 만듭니다. 파일 이름은 자유이고, 한 파일에 여러 항목을 적을 수 있으며, 항목 이름이 `snowlib:이름` 형식의 ID가 됩니다. 고친 뒤에는 `/snowlib reload`를 실행하세요. 잘못된 항목은 이유를 콘솔에 표시하고 건너뜁니다.

```text
plugins/SnowLibrary/content/
├─ items/      동작이 있는 아이템
├─ recipes/    제작법
├─ furniture/  가구
├─ holograms/  홀로그램
├─ huds/       보스바, 액션바, 사이드바
├─ cutscenes/  컷신
├─ loot/       드롭 테이블
├─ mobs/       커스텀 몹
├─ ores/       광석 생성
├─ regions/    구역
├─ npcs/       NPC
├─ dialogues/  대화
└─ guis/       GUI (snowlibrary:이름으로 열기)
```

파일을 직접 고치는 대신 [웹 편집기](#웹-편집기)를 쓸 수도 있습니다.

`/snowlib give <ID> [개수] [대상]`으로 받을 수 있고, `/snowlib pack example`로 예시를 설치할 수 있습니다.

### 커스텀 아이템

```yaml
ruby_sword:
  material: diamond_sword     # 생략하면 paper
  name: "<red>루비 검"
  texture: weapon/ruby        # 리소스팩의 items 텍스처
  attributes:
    - {attribute: attack_damage, amount: 9, slot: mainhand}
  permission: myserver.ruby   # 동작에 필요한 권한 (선택)
  actions:
    kill:                     # 액션 목록만 적거나
      - effect strength 5
    right-click:              # 세부 설정을 함께 적음
      cooldown: 3s
      consume: false          # true면 하나 소모
      cancel: true            # false면 먹기, 던지기 같은 바닐라 동작도 함
      run:
        - launch 1.4
        - sound entity.player.attack.sweep
```

모양과 능력치는 [GUI 아이템 설정](#yaml-gui)과 같은 이름을 씁니다. 동작은 `right-click`, `shift-right-click`, `left-click`, `shift-left-click`, `hit`, `kill`, `break`, `consume`이고, `shift-` 동작을 적지 않으면 웅크려도 기본 동작이 실행됩니다. 상자나 문처럼 열 수 있는 블록을 클릭하면 블록이 우선합니다.

```java
CustomItem wand = CustomItem.builder(this, "wand")
        .item(SnowItem.of(Material.STICK).name("<aqua>지팡이"))
        .on(ItemTrigger.RIGHT_CLICK, use -> use.getPlayer().launchProjectile(Snowball.class))
        .cooldown(ItemTrigger.RIGHT_CLICK, Duration.ofSeconds(3))
        .build();                          // ID: exampleplugin:wand

if (wand.matches(stack)) { ... }
```

yml로 만든 아이템도 `CustomItemUseEvent`로 처리하거나 취소할 수 있습니다.

- 아이템에는 ID만 저장합니다. 동작을 고치면 이미 지급한 아이템에도 적용되고, 이름과 능력치는 새로 만든 아이템부터 바뀝니다.
- 바닐라 제작법, 제련, 연료에 쓰이지 않습니다. 쓰게 하려면 `vanilla-crafting: true`를 적으세요. 석재 절단기, 양조기, 모루는 막지 않습니다.
- 블록 재료를 써도 설치되지 않습니다. 설치할 것은 [새 블록](#새-블록)이나 [가구](#가구)로 만드세요.
- 대기시간 안내 문구는 `config.yml`의 `content.cooldown-message`로 바꿉니다.

### 제작법

```yaml
ruby_sword:
  type: shaped
  shape:
    - "R"
    - "R"
    - "S"
  ingredients:
    R: snowlib:ruby      # 커스텀 아이템, 새 블록, 가구
    S: stick             # 바닐라 아이템. "#planks" 같은 태그도 가능
  result: snowlib:ruby_sword
  amount: 1

ruby_from_ore:
  type: [furnace, blasting]
  input: snowlib:ruby_ore
  result: snowlib:ruby
  experience: 1
  time: 10s              # 생략하면 바닐라와 같음
```

| `type` | 재료 |
| --- | --- |
| `shaped` | `shape`과 문자별 `ingredients` |
| `shapeless` | `ingredients` 목록 |
| `furnace`, `blasting`, `smoking`, `campfire` | `input`, 선택적 `experience`와 `time` |
| `smithing` | `template`, `base`, `addition`. 바탕의 인챈트와 닳은 정도를 이어받음 |
| `stonecutting` | `input` |

작업대와 대장장이의 형판·바탕은 ID로 비교하므로 이름이나 능력치를 고치기 전에 지급한 아이템도 재료로 쓸 수 있습니다. 화로류, 석재 절단기, 대장장이의 추가 재료는 정의를 고치면 새로 만든 아이템만 받습니다. 접속한 플레이어의 제작법 책에 자동으로 추가되며 `content.discover-recipes`로 끌 수 있습니다. 코드에서는 `CustomRecipe.of(plugin, name, type)`을 사용하세요.

### 가구

```yaml
chair:
  name: "<gold>의자"
  model: furniture/chair       # 리소스팩의 items 텍스처나 모델. 앞면은 북쪽
  scale: 1
  offset: [0, 0, 0]
  hitbox: {width: 0.9, height: 1.2}
  solid: true                  # 방벽으로 막음. 여러 칸은 [[0, 0, 0], [1, 0, 0]]
  seat: 0.55                   # 앉는 높이. 여러 자리는 [[-0.5, 0.5, 0], [0.5, 0.5, 0]]
  directions: 8                # 4, 8, 16
  surface: floor               # floor, wall, ceiling 또는 목록
  light: 0
  drop: self
  actions:                     # right-click, place, break
    right-click:
      - sound block.wood.place
```

가구 아이템을 들고 오른쪽 클릭하면 앞면이 플레이어를 보게 설치되고, 때리면 부서집니다. 코드에서는 `Furniture.fromId("chair").place(block, yaw)`, `Furniture.of(entity)`, `Furniture.remove(entity)`와 `FurniturePlaceEvent`, `FurnitureBreakEvent`, `FurnitureInteractEvent`를 사용합니다.

- 설치와 파괴 전에 그 자리의 블록 이벤트를 보내므로 땅 보호 플러그인의 규칙을 따릅니다. 어드벤처 모드에서는 설치하거나 부술 수 없습니다.
- 하나마다 엔티티가 두 개씩 생깁니다. 벽이나 바닥처럼 많이 놓는 것은 새 블록으로 만드세요.
- 이미 설치한 가구의 모양과 크기는 정의를 고쳐도 바뀌지 않습니다. 다시 설치하세요.
- SnowLibrary를 제거하면 가구 엔티티와 방벽이 월드에 남습니다.

### 플러그인에서 yml로 정의하기

자기 설정 파일의 최상위 항목을 한 번에 등록할 수 있습니다. ID의 namespace는 플러그인 이름이고, 설정을 다시 읽으면 함께 갱신됩니다.

```java
SnowContent content = Snow.get().content();
content.defineItems(SnowConfig.of(this, "items.yml").load());
content.defineRecipes(SnowConfig.of(this, "recipes.yml").load());
```

다른 종류는 `content.define(config, "mobs")`처럼 위 폴더 이름을 적습니다.

## 액션 조건과 변수

아이템, 블록, GUI, 컷신, 몹 기술 등 액션 목록을 쓰는 모든 곳에서 다음 줄을 쓸 수 있습니다.

```yaml
actions:
  - require cooldown daily 1d          # 아니면 여기서 멈춤
  - if cost item snowlib:ruby 3        # 가지고 있으면 빼고 참
  - give snowlib:magic_orb
  - add trades 1
  - delay 1s                           # 1초 뒤 이어서 실행
  - message <gray>지금까지 <var:trades>번 거래했습니다
  - else
  - message <red>루비가 부족합니다
  - end
```

| 줄 | 의미 |
| --- | --- |
| `if 조건`, `else`, `end` | 조건에 따라 나눔. 안에 다시 넣을 수 있음 |
| `require 조건` | 조건이 거짓이면 나머지를 실행하지 않음 |
| `delay 시간` | `0.5`, `2s`, `1m30s` 뒤에 이어서 실행. 플레이어가 나가면 멈춤 |
| `stop` | 여기서 끝냄 |

| 조건 | 참이 되는 때 |
| --- | --- |
| `<health> >= 10`, `<world> == world` | 치환자나 값을 비교. 비교 기호 앞뒤에 공백이 있어야 함 |
| `chance 30` | 30% 확률 |
| `item 아이템 [개수]`, `holding 아이템` | 인벤토리에 있거나 손에 듦 |
| `cost item 아이템 [개수]`, `cost level 5`, `cost food 4`, `cost health 4`, `cost var 이름 5` | 충분하면 그만큼 빼고 참 |
| `cooldown 이름 시간` | 플레이어의 대기시간이 끝났으면 다시 시작하고 참. 서버를 다시 켜면 초기화됨 |
| `permission 권한`, `op`, `gamemode survival`, `world 이름`, `region 이름` | 플레이어의 상태 |
| `sneaking`, `sprinting`, `flying`, `day`, `night` | 플레이어와 시간의 상태 |

`&&`, `||`로 잇고 `!`로 뒤집습니다. 변수는 플레이어 데이터에 저장되어 나갔다 와도 유지되며, `<var:이름>` 또는 `<var:이름:기본값>`으로 읽습니다. `<random:1:10>`은 실행할 때마다 다른 정수입니다.

## 드롭 테이블

```yaml
ruby_ore:
  silk-touch: snowlib:ruby_ore      # 섬세한 손길이면 이것만 나옴
  experience: 3-7                   # 새 블록을 캤을 때
  rolls: 1                          # 뽑는 횟수. 1-3도 가능
  entries:
    - {item: snowlib:ruby, amount: 1-2, fortune: true}   # fortune: 행운과 약탈로 늘어남
    - {item: emerald, chance: 5}                         # 5%
    - {item: diamond, weight: 1}                         # weight가 있는 항목은 그중 하나만 (1:3)
    - {item: gold_ingot, weight: 3, if: permission myserver.vip}
  vanilla: [chests/simple_dungeon]  # 이 바닐라 상자에도 추가 (선택)
```

새 블록, 가구, 몹의 드롭에 `loot:ruby_ore`처럼 적습니다. `item`에 다른 테이블을 적을 수도 있습니다. 코드에서는 `LootTable.fromId("ruby_ore").roll(player, tool)`을 사용합니다.

## 커스텀 몹

```yaml
ruby_golem:
  type: zombie                  # 움직임과 소리의 바탕이 되는 몹
  name: "<red>루비 골렘"
  show-name: false
  model: golem                  # 리소스팩의 mobs 모델 (선택)
  attributes: {max_health: 80, attack_damage: 6, movement_speed: 0.2}
  equipment: {hand: snowlib:ruby_sword}
  drops: [loot:golem, diamond 2]
  vanilla-drops: false
  experience: 30
  burn: false                   # 햇빛에 타지 않음
  persistent: true              # 멀어져도 사라지지 않음
  bossbar: {color: red, style: segmented_10, range: 24}
  skills:
    roar:
      when: timer               # spawn, timer, hurt, attack, death
      every: 12s                # timer의 간격. 나머지는 cooldown
      range: 8                  # 이 안에 플레이어가 있어야 씀
      chance: 80
      health-below: 50          # 체력이 50% 아래일 때만
      if: <level> >= 5          # 주된 대상이 만족할 조건
      animation: roar
      warmup: 0.4s              # 움직임을 시작한 뒤 효과까지의 시간
      target: nearby            # attacker, nearest, nearby
      mob: [mob-push 1.4 8]     # 몹이 하는 일. 한 번 실행
      run: [damage 3]           # 대상 플레이어마다 실행
  spawn:                        # 자연 스폰되는 바닐라 몹의 일부를 대신함
    replace: [zombie]
    chance: 5
    worlds: [world]
    biomes: [plains]
    height: [60, 200]
    time: night
```

`mob`에 쓸 수 있는 액션은 다음과 같습니다.

| 액션 | 동작 |
| --- | --- |
| `mob-damage 피해 [범위]`, `mob-push 세기 [범위]` | 범위 안의 플레이어에게 피해를 주거나 밀어냄. 음수면 끌어당김 |
| `mob-leap 세기`, `mob-teleport` | 대상에게 뛰어들거나 등 뒤로 이동 |
| `mob-shoot 종류 [속도]` | `arrow`, `snowball`, `egg`, `fireball`, `small_fireball`, `dragon_fireball`, `wither_skull` |
| `mob-summon 몹 [수]`, `mob-explode 세기` | 몹을 부르거나 블록을 부수지 않는 폭발 |
| `mob-heal 체력`, `mob-effect 효과 초 [단계]` | 자신에게 적용 |
| `mob-play 움직임`, `mob-sound 소리`, `mob-particle 이름 [수] [퍼짐]`, `mob-remove` | 연출과 제거 |

`level: 3-7`을 적으면 소환할 때 레벨을 고르고, `attributes`와 `stats`의 수식에서 `level`로, 이름에서 `<mob_level>`로 씁니다. 기술의 `cast: 기술`은 [게임 구성 요소](#게임-구성-요소)의 기술을 몹이 쓰게 합니다.

```yaml
wolf_king:
  type: ravager
  name: "<gray>[<mob_level>레벨] <red>늑대왕"
  level: 3-7
  attributes: {max_health: 40 + level * 12}
  stats: {power: level * 2}
  abilities: [thorns]              # 패시브
  damage-type: physical
  skills:
    howl: {when: timer, every: 10s, cast: howl}
```

`/snowlib mob spawn <몹> [개수] [레벨]`이나 `CustomMob.fromId("ruby_golem").spawn(location)`으로 소환합니다. `CustomMobSkillEvent`로 기술을 막거나 직접 만든 효과를 더할 수 있습니다. 종류는 엔티티에 저장되어 서버를 다시 켜도 유지되며, 능력치와 장비는 새로 소환한 몹부터 바뀝니다.

## 광석 생성

```yaml
ruby_ore:
  block: snowlib:ruby_ore       # 새 블록이나 바닐라 블록
  worlds: [world]               # 생략하면 모든 월드
  replace: [stone, deepslate]
  height: [-40, 30]
  veins: 2-4                    # 청크마다 광맥 수
  size: 3-6
  biomes: [plains, forest]      # 생략하면 모든 바이옴
  existing-chunks: false        # true면 이미 만들어진 청크에도 한 번 넣음
```

새로 만들어지는 청크에 넣습니다. 한번 넣은 광석은 설정을 지워도 월드에 남습니다. `existing-chunks`는 플레이어가 지은 건물의 돌도 바꿀 수 있으니 백업한 뒤 사용하세요.

## 구역

`/snowlib region pos1`, `pos2`로 두 모서리를 정하고 `/snowlib region create <이름>`으로 만듭니다.

```yaml
boss_room:
  name: 골렘의 방               # <region>에 보이는 이름
  world: world
  from: [0, 60, 0]
  to: [20, 75, 20]
  enter: [title <red>골렘의 방, "cutscene intro"]
  leave: [actionbar <gray>밖으로 나왔습니다]
  every: 5s
  run: [effect slowness 6 1]    # 안에 있는 동안 반복
  huds: [boss_info]             # 안에 있는 동안만 표시
  priority: 0
  entry: "track.combat >= 10"   # 조건이 맞아야 들어갈 수 있음
  flags: {build: false, pvp: false, mob-spawn: false, fly: true}
```

`flags`에는 `build`, `interact`, `pvp`, `damage`, `mob-damage`, `mob-spawn`, `explode`, `hunger`, `drop-items`, `keep-inventory`, `fly`를 적습니다. 겹치면 `priority`가 높은 구역을 따르고, `snowlib.region.bypass`(또는 `bypass`에 적은 권한)가 있으면 막히지 않습니다. OP는 기본으로 이 권한이 있습니다.

`RegionEnterEvent`와 `RegionLeaveEvent`를 취소하면 드나들지 못하게 할 수 있습니다.

## NPC와 대화

`/snowlib npc create <이름> [종류]`로 서 있는 곳에 만듭니다. `move`, `delete`도 있습니다.

```yaml
# npcs/마을.yml
merchant:
  location: {world: world, x: 0.5, y: 64, z: 0.5, yaw: 90}
  type: player                  # player 또는 villager 같은 몹
  skin: Notch                   # 플레이어 이름이나 textures 값
  # model: golem                # 몹 모델 (선택)
  name: "<gold>루비 상인"
  look: 8                       # 이 거리 안의 플레이어를 바라봄. false면 끔
  equipment: {hand: snowlib:ruby}
  dialogue: merchant
  left-click: [message 아야!]
```

```yaml
# dialogues/마을.yml
merchant:
  speaker: "<gold>루비 상인"
  start: hello
  pages:
    hello:
      text: ["<player>님, 어서 오세요."]
      choices:
        - text: 루비 3개를 구슬로 바꾸기
          if: cost item snowlib:ruby 3      # cost는 고를 때 확인. 다른 조건은 거짓이면 숨김
          run: [give snowlib:magic_orb]
          to: thanks
        - text: 다음에 올게요               # to가 없으면 끝
    thanks:
      text: ["고맙습니다!"]
      next: hello                           # 선택지 없이 이어짐
```

파일 이름은 자유이지만 웹 편집기에서 열려면 영문, 숫자, `_`, `-`로 지으세요. 코드에서는 `NpcInteractEvent`, `Dialogue.fromId("merchant").start(player)`를 사용합니다.

## 게임 구성 요소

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

`snowlib-example`은 이 부품을 모두 쓰는 모의 플러그인입니다. 각 종류의 yml 예시는 [snowlib-example/src/main/resources/content](snowlib-example/src/main/resources/content)에 있습니다.

### yml과 Java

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
        .set("name", "<gold>화염 베기")
        .set("cost.mana", "20 + level * 2")
        .set("target", Targets.cone(5, 90))
        .effects("effects", Effects.damage("fire", "stat.power * 1.8"),
                context -> { /* 직접 만든 효과 */ })
        .register();

Ability.Result result = Ability.fromId("fire_slash").cast(player);
```

ID는 yml이면 `snowlib:이름`, 코드면 `플러그인이름:이름`입니다. 짧은 이름만 적으면 `snowlib`에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 찾습니다. 플러그인의 yml은 `SnowContent.define(config, "abilities")`로, yml 없이 한 항목만 등록할 때는 `SnowContent.define(plugin, "abilities", "이름", Map.of(...))`로 등록합니다.

### 수식

숫자를 적는 곳에는 대부분 수식을 쓸 수 있습니다.

- 연산: `+ - * / % ^`, 비교 `> >= < <= == !=`, `&& || !`, `조건 ? 참 : 거짓`
- 함수: `min max clamp floor ceil round abs sqrt pow log exp sin cos random(최소, 최대)`
- 변수: `health` `max_health` `missing_health` `level` `exp_level` `mob_level` `distance` `x` `y` `z` `time` `stat.이름` `gauge.이름` `gauge.이름.max` `status.이름` `ability.이름` `track.이름` `balance.이름` `profile.이름` `group.종류` `group.종류.저장한값` `var.이름` `attribute.이름`
- 상대의 값은 앞에 `target.`을 붙입니다: `target.stat.defense`
- `<placeholder>`도 숫자로 바꿔 씁니다. 이름에 `/`가 있으면 `{stat.example/power}`처럼 감쌉니다.

0으로 나누거나 계산할 수 없는 값, 알 수 없는 변수는 0이 되고, 알 수 없는 변수는 콘솔에 한 번 알립니다.

### 효과와 대상

효과는 기술, 상태, 피해 단계, 보상에서 똑같이 쓰입니다.

| 효과 | 설정 |
| --- | --- |
| `damage` | `amount`, `element`(피해 종류), `knockback`, `tags` |
| `heal` `gauge` `ignite` `potion` | `amount` / `gauge`, `amount` / `duration` / `effect`, `duration`, `level` |
| `status` `cure` | `status`, `duration`, `stacks` / `status`(이름, 태그, `all`) |
| `stat` | `stat`, `value`(`5`, `10%`, `x1.5`), `duration`, `source` |
| `knockback` `dash` `blink` `teleport` | `strength`, `up` / `strength`, `vertical` / `distance` / `swap` |
| `projectile` | `speed`, `range`, `size`, `amount`, `spread`, `pierce`, `gravity`, `homing`, `item`, `particle`, `hit`, `end` |
| `zone` | `radius`, `duration`, `every`, `follow`, `filter`, `particle`, `effects`, `end` |
| `summon` `explosion` | `mob`, `amount`, `level`, `duration` / `power`, `fire`, `break-blocks` |
| `particle` `sound` `text` `animation` | `particle`, `shape`(point, ring, disc, sphere, line, cone, helix), `size`, `count`, `color` / `sound`, `volume`, `pitch` / `text`, `duration` / `name` |
| `cast` `cooldown` | `ability`, `level` / `ability`, `seconds`, `reset` |
| `xp` `currency` `give` `activity` | `track`, `amount` / `currency`, `amount` / `item`, `amount` / `activity`, `subject`, `amount` |
| `actions` `group` `random` `choose` | `run` / `effects` / `choices`(`weight`, `effects`) / `when`, `then`, `else` |

모든 효과에 `target`, `if`, `chance`, `delay`, `times`, `every`를 함께 적을 수 있습니다.

대상 종류는 `self` `current` `looking` `cursor` `location` `radius` `area` `cone` `line` `nearest` `chain` `group`이고, `filter`(enemies, allies, players, mobs, all), `limit`, `sort`(nearest, farthest, lowest-health, random), `through-walls`를 함께 적을 수 있습니다. 적은 플레이어에게는 같은 편이 아닌 모든 생물, 몹에게는 플레이어와 플레이어가 소환한 몹입니다. NPC와 관전자는 고르지 않습니다.

### 새로운 종류 추가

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

### 피해 계산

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

### 아이템의 능력치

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

아이템마다 다른 값은 `ItemData.of(stack)`으로 읽고 `data.level(3).apply(stack)`으로 바꿉니다.

### 목표와 활동

목표와 트랙은 플레이어가 한 일(활동)을 셉니다. `kill break place craft smelt enchant pickup fish breed consume damage damaged death talk region cast level objective currency spend unlock upgrade instance move playtime`은 라이브러리가 알리고, 직접 만든 일은 `Activity.report(player, "이름", "대상", 1)`로 알립니다. `match`에는 바닐라 이름, 커스텀 ID, `#tag`를 적습니다. 플레이어가 놓은 블록을 다시 캔 것은 세지 않으며, `ignore-placed: false`로 바꿀 수 있습니다.

### 인스턴스

빈 월드 하나를 멀리 떨어진 자리로 나누어 전용 공간을 만들고, 끝나면 사라집니다. 건물은 `/snowlib region pos1`, `pos2`로 두 모서리를 정하고 `/snowlib structure 이름`으로 저장한 뒤 `structure: 이름`으로 씁니다. 구조물이 없으면 `platform`으로 평평한 바닥을 만듭니다. 단계는 `mobs`, `goals`, `clear`, `time`을 모두 만족하면 다음으로 넘어가고, 아무것도 적지 않은 단계는 코드나 `instance stage 이름` 액션으로 넘깁니다. Folia에서는 월드를 만들 수 없어 지원하지 않습니다.

### 액션, 조건, 치환자

- 액션: `cast` `learn` `forget` `bind` `ability-bar` `gauge` `stat` `status` `cure` `xp` `track-level` `currency` `unlock` `unlocks` `unlock-reset` `profile` `objective` `objectives` `activity` `equipment` `item-upgrade` `item-reroll` `item-socket` `instance` `teleport` `broadcast`, 몹은 `mob-cast` `mob-status`
- 조건: `gauge` `stat` `status` `ability` `track` `balance` `profile` `unlocked` `objective` `group` `instance` `worn` `formula`. 비교에 `stat.power >= 10`처럼 변수를 바로 쓸 수 있고, `cost gauge mana 10`, `cost currency gold 100`으로 대가를 받습니다.
- 치환자: `<stat:이름>` `<gauge:이름>` `<gauge_max:이름>` `<gauge_bar:이름:10:■:□>` `<track:이름>` `<track_xp:이름>` `<track_need:이름>` `<money:이름>` `<balance:이름>` `<profile:slot>` `<statuses>` `<status:이름>` `<ability:이름>` `<cooldown:이름>` `<objectives:1>` `<unlocked:묶음:노드>` `<group:종류:name>` `<instance:goal>` `<top:순위표:1:name>` `<top:순위표:1:value>` `<formula:수식>`

`/snowlib action 플레이어 액션`은 액션 하나를 바로 실행합니다. 예: `/snowlib action Steve currency gold +100`. `/snowlib inspect 플레이어`는 값을 한눈에 보여 줍니다.

### 저장

플레이어의 값은 config.yml의 `storage`에 정한 SQLite나 MySQL에 저장합니다. 몹의 값은 살아 있는 동안만 유지됩니다. 여러 서버가 MySQL을 함께 쓰면 그룹과 순위표는 서버를 다시 켤 때 맞춰지며, 동시에 접속한 서버 사이의 실시간 공유는 지원하지 않습니다.

## 웹 편집기

`/snowlib editor`를 실행하면 나오는 주소를 브라우저에서 엽니다. 아이템은 툴팁과 텍스처, 제작법은 조합 칸, GUI는 창 모양을 보며 고치고, 나머지는 YAML로 고칩니다. 저장하면 바로 서버에 적용되고 잘못된 값은 이유를 알려 줍니다.

- **주소를 아는 사람은 액션으로 콘솔 명령까지 실행시킬 수 있습니다.** 공유하지 마세요. 명령어를 실행할 때마다 새 주소로 바뀌고, 30분 동안 쓰지 않거나 `/snowlib editor stop`을 실행하면 닫힙니다.
- 기본으로 서버가 있는 컴퓨터에서만 접속됩니다. 다른 컴퓨터에서는 SSH 터널(`ssh -L 8164:127.0.0.1:8164 서버`)을 권장합니다. `editor.bind`를 `0.0.0.0`으로 바꾸면 직접 접속할 수 있지만 내용이 암호화되지 않습니다.
- 화면이나 YAML로 저장하면 그 항목 안의 주석이 사라집니다. 주석을 남기려면 "파일 직접 편집"을 쓰세요.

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
- **`value`:** `health`, `absorption`, `food`, `saturation`, `armor`, `air`, `experience`, `attack`, `mount`, `gauge 이름`, `track 이름`, `cooldown 기술`, `status 상태`, `"<치환자>/100"`, `50%`, `stat.power` 같은 수식. `max`로 최댓값을 따로 적을 수 있습니다.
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

플레이어에 속하지 않는 값은 `DataMap`으로, 블록 하나에 붙는 값은 `BlockData`로 저장합니다.

```java
DataMap<Warp> warps = DataMap.of(this, "warps", Warp.class);   // 메모리에 두고 바꿀 때마다 저장
warps.put("spawn", new Warp("world", 0, 64, 0));

BlockData.set(this, block, "owner", player.getUniqueId().toString());   // 청크와 함께 저장
String text = SnowItem.save(itemStack);                                  // 아이템 ↔ 글
```

- 작업은 전용 스레드에서 실행됩니다. 결과로 월드나 플레이어를 바꾸려면 `SnowScheduler`로 넘기세요.
- 드라이버는 서버에 든 것을 사용하며, 플러그인이 비활성화되면 남은 작업을 마치고 닫힙니다.
- 여러 서버가 같은 MySQL을 쓰면, 프록시로 서버를 옮길 때 이전 서버가 저장하기 전에 불러올 수 있습니다. 돈처럼 여러 곳에서 바뀌는 값은 `db.update`로 직접 바꾸세요.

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

`filter(predicate)`, `ignoreCancelled()`, `once()`를 builder에 추가할 수 있습니다. `SnowEvents.on(plugin, Event.class, handler)`는 단순 구독 편의 메서드입니다. Kotlin에서는 `Plugin.listen<E> { ... }`와 `Listener.unregister()` 확장 함수를 사용할 수 있습니다.

`SnowScheduler.of(plugin)`은 `global()`, `async()`, `region(location)`, `entity(entity)` executor를 제공합니다. 지연과 반복 주기는 모두 틱 단위입니다. Folia에서 월드·엔티티 상태를 다룰 때는 해당 대상의 `region` 또는 `entity` executor를 사용하고, 임의의 비동기 executor에서 Bukkit API를 호출하지 마세요. `runOwned(entity, task)`와 `runOwned(location, task)`는 현재 실행 위치가 소유 스레드가 아니면 작업을 적절한 executor로 전달합니다. 서버 종료 또는 플러그인 비활성화 때 플러그인 소유 scheduler의 작업은 취소됩니다. `cancelAll()`을 직접 호출할 때 Paper·Folia에서는 전역·비동기 작업만 취소되므로, 리전·엔티티 작업은 반환된 `SnowTask`로 취소하세요.

## 쿨다운

`Snow.get().cooldowns(id)`는 ID별 독립 쿨다운 저장소를 돌려줍니다. 보통 UUID를 플레이어 식별자로 사용합니다. `tryUse(uuid, duration)`은 사용 가능할 때 즉시 쿨다운을 설정하고 `true`를 반환하며, 아직 대기 중이면 `false`를 반환합니다. 남은 시간은 `remaining`, 상태는 `isReady`, 초기화는 `reset` 또는 `resetAll`로 처리합니다.

ID는 모든 플러그인이 공유하므로 `myplugin:heal`처럼 플러그인 이름을 접두사로 붙이세요. 상태는 메모리에만 있어 서버를 재시작하면 초기화됩니다.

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

`snowlib-api`에는 Kotlin 확장 DSL이 포함되어 있습니다. 아래 import를 추가하면 명령어 등록을 DSL 스타일로 쓸 수 있습니다.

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

추가 확장에는 `Plugin.snowConfig`, `SnowConfig.value` delegate, `Plugin.listen`, `Plugin.global`·`Plugin.async`, `Entity.executor`, `Location.executor`, `SnowExecutor.later`·`every`, `String.mini`, `SnowText.vars`, `Plugin.placeholder`, `item`, `snowItem`, `ItemStack.edit`, `Plugin.gui`가 있습니다. 기간 기반 scheduling DSL은 Kotlin `Duration`을 사용하며 틱 단위로 변환됩니다.

## 내장 관리 기능

SnowLibrary는 `snowlib.admin` 권한(OP 기본값)이 필요한 `/snowlib` 관리 명령을 제공합니다.

| 명령 | 설명 |
| --- | --- |
| `/snowlib info` | 플랫폼, Minecraft 버전, 선택된 버전 모듈 및 명령어·설정·GUI·치환자·액션·사용자 registry 개수 표시 |
| `/snowlib debug` | 모든 기능이 이 서버에서 동작하는지 점검 |
| `/snowlib reload [플러그인]` | 등록된 설정을 다시 읽음; 플러그인 이름을 생략하면 모두 reload |
| `/snowlib save` | 저장 설정된 사용자 registry 저장 |
| `/snowlib give <ID> [개수] [대상]` | 커스텀 아이템, 새 블록, 가구 주기 |
| `/snowlib editor`, `/snowlib editor stop` | 웹 편집기 열기와 닫기 |
| `/snowlib mob spawn <몹> [개수] [레벨]`, `remove` | 커스텀 몹 소환, 주변 64블록에서 지우기 |
| `/snowlib action <대상> <액션>` | yml의 액션 하나를 바로 실행. 예: `currency gold +100` |
| `/snowlib inspect [대상]` | 능력치, 게이지, 트랙, 재화, 기술, 상태, 목표 보기 |
| `/snowlib structure <이름>` | region pos1과 pos2 사이를 인스턴스용 구조물로 저장 |
| `/snowlib npc create\|move\|delete <이름>` | NPC 만들기, 옮기기, 지우기 |
| `/snowlib region pos1`, `pos2`, `create\|delete <이름>` | 구역 만들기와 지우기 |
| `/snowlib hologram create\|move\|delete <이름>` | 홀로그램 만들기, 옮기기, 지우기 |
| `/snowlib cutscene point <이름> [초]` | 지금 보는 위치를 컷신에 추가 |
| `/snowlib cutscene play <장면> [대상]`, `stop [대상]` | 컷신 재생과 멈추기 |
| `/snowlib hud create <이름>` | 체력 바와 효과 목록이 있는 이미지 HUD를 `pack/hud`에 만들고 적용 |
| `/snowlib hud show\|hide <HUD> [대상]`, `list` | HUD 켜기와 끄기, 목록 보기 |
| `/snowlib pack build` | 리소스팩을 다시 만들고 결과와 경고 표시 |
| `/snowlib pack block <블록> [개수]` | 새 블록을 설치하는 아이템 받기 |
| `/snowlib pack info` | 마지막 빌드 결과와 배포 상태 표시 |
| `/snowlib pack send [대상]` | 플레이어에게 팩 다시 보내기 |
| `/snowlib gui <플러그인:이름> [대상]` | 등록된 GUI를 지정한 플레이어 또는 실행자에게 엶 |

### 시작 시 기능 점검

서버가 켜지고 3초 뒤에 텍스트, 아이템, GUI, 몹 모델, 리소스팩 배포 등을 실제로 한 번씩 실행해 보고 결과를 콘솔에 표시합니다. 평소에는 요약 한 줄과 실패한 항목만 나옵니다.

```yaml
startup-check: true   # false면 점검하지 않음
debug: false          # true면 모든 항목의 결과를 표시
```

실패한 항목이 있으면 그 기능만 이 서버 버전과 맞지 않는 것입니다. 오류 내용과 함께 [이슈](https://github.com/snow1026/SnowLib/issues)로 알려 주세요.

### 새 버전 알림

GitHub의 최신 정식 릴리스가 현재 버전보다 높으면 콘솔에 표시하고, `snowlib.admin` 권한이 있는 플레이어에게 접속할 때 알립니다. 서버 정보는 보내지 않습니다. `update-check.enabled`로 끌 수 있고 `update-check.interval-hours`(기본값 12)마다 다시 확인합니다.

## 개발 및 검증

전체 프로젝트는 Gradle 멀티 프로젝트입니다. 기본 검증 명령은 다음과 같습니다.

```shell
./gradlew build
```

### 테스트 서버 실행

방금 빌드한 플러그인을 넣어 Paper 서버를 켭니다. Paper는 처음 실행할 때 자동으로 내려받습니다.

```shell
./gradlew runServer                # 26.3
./gradlew runServer -Pmc=1.21.4    # 원하는 버전
```

버전마다 `.server/<버전>` 폴더에 월드와 설정을 따로 보관하며, 이 폴더는 Git에 포함되지 않습니다. 버전별로 처음 한 번은 EULA 안내와 함께 종료됩니다. [Minecraft EULA](https://aka.ms/MinecraftEULA)를 읽고 동의한다면 그 폴더의 `eula.txt`에서 `eula=true`로 바꾼 뒤 다시 실행하세요. 서버를 끄려면 콘솔에 `stop`을 입력합니다.

1.21 계열은 Java 21, 26.x는 Java 25로 실행합니다. 동작이 갈리는 버전은 다음과 같습니다.

| 버전 | 확인할 것 |
| --- | --- |
| 1.21.1 | custom model data 방식의 아이템 모델 |
| 1.21.3 | `item_model`과 갑옷이 처음 지원되는 버전 |
| 1.21.4 | 아이템 정의 파일(`items/*.json`) 방식 |
| 1.21.11 | 여러 축으로 회전한 모델 |
| 26.3 | Java 25와 최신 안정 버전 |

### 새 버전 배포

1. [gradle.properties](gradle.properties)의 `version`을 올립니다. `plugin.yml`, JAR 이름, Maven 버전에 모두 적용됩니다.
2. 커밋하고 푸시한 뒤 같은 버전의 태그를 푸시합니다. GitHub Actions가 빌드와 테스트를 거쳐 JAR을 릴리스에 올립니다.

   ```shell
   git tag v1.1.0
   git push origin v1.1.0
   ```

   **릴리스가 만들어지면 이전 버전을 쓰는 서버에 새 버전 알림이 나갑니다.** `v1.1.0-beta`처럼 뒤에 이름을 붙이면(`version`도 `1.1.0-beta`) 시험판으로 올라가고 알리지 않습니다. 태그와 `version`이 다르면 릴리스를 만들지 않습니다. 태그 없이 빌드만 확인하려면 GitHub의 Actions 화면에서 Release를 직접 실행하세요.
3. 개발자용 API를 Maven Central에 올립니다.

```shell
./gradlew :snowlib-api:publishToMavenCentral            # 업로드만. 웹에서 확인 후 게시
./gradlew :snowlib-api:publishAndReleaseToMavenCentral  # 업로드 후 바로 게시
```

**Maven Central에 게시한 버전은 지우거나 바꿀 수 없습니다.** 처음 한 번은 다음 준비가 필요합니다.

1. [Central Portal](https://central.sonatype.com)에 가입하고 namespace `io.github.snow1026`을 인증합니다. GitHub 계정 `snow1026`으로 로그인하면 됩니다.
2. Portal의 계정 메뉴에서 user token을 만듭니다.
3. GPG 키를 만들고 공개 키를 `keyserver.ubuntu.com`에 올립니다.
4. 저장소가 아닌 `~/.gradle/gradle.properties`에 적습니다. **이 값들은 절대 커밋하지 마세요.**

```properties
mavenCentralUsername=<token 이름>
mavenCentralPassword=<token 비밀번호>
signingInMemoryKey=<ASCII 형식 비밀 키에서 머리글과 줄바꿈을 뺀 내용>
signingInMemoryKeyPassword=<키 비밀번호>
```

게시한 뒤에는 다른 개발자가 `mavenCentral()`만으로 `compileOnly("io.github.snow1026:snowlib-api:<버전>")`을 사용할 수 있습니다.

### 새 Minecraft 버전 추가

`newVersion` 작업은 기존 버전 모듈을 복사해 새 모듈을 만듭니다. `mappings/version` 아래에서 `build.gradle.kts`가 있는 폴더는 자동으로 프로젝트에 포함됩니다.

```shell
./gradlew newVersion -Pid=<새 모듈> -Pfrom=<복사할 모듈> -Psince=<시작 버전> -Pbundle=<Paper 개발 번들 버전> -Pjava=<Java 버전>
```

`-Pjava`를 생략하면 원본 모듈의 값을 사용합니다. 모듈 정보는 `src/main/resources/META-INF/snowlib/nms-versions`에 `<Provider 클래스> <시작 버전> <Java 버전>` 한 줄로 기록됩니다. 생성 후 빌드하고 달라진 API만 수정하세요. Java 버전은 이 파일의 값이 컴파일에도 사용됩니다.

### 검증 범위

단위 테스트는 리소스팩 엔진(`snowlib-pack`)과 수식 계산(`snowlib-core`)에만 있으므로, 빌드 성공만으로 서버 런타임 동작까지 보장하지는 않습니다. 최종 검증은 해당 Paper·Spigot·Folia 버전의 테스트 서버에서 플러그인 로딩, 명령어 등록, GUI 이벤트, 재시작 후 영속 데이터 복구를 확인하세요.