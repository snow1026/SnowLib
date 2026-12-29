[← README](../README.md)

# 리소스팩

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

## 예시 팩으로 시작하기

모든 기능을 담은 예시 팩이 플러그인에 들어 있습니다. 파일 구조와 설정을 참고하거나 서버에서 기능을 시험할 때 사용하세요.

| 명령 | 설명 |
| --- | --- |
| `/snowlib pack example` | 예시 파일을 `pack`과 `content` 폴더에 복사하고 빌드 |
| `/snowlib pack demo` | 아이템, 제작법, 가구, 갑옷, 새 블록, 몹, 소리, 홀로그램, HUD, 입력 창, 컷신 등을 하나씩 눌러 보는 메뉴 |
| `/snowlib pack example remove` | 예시 파일을 지우고 다시 빌드. 직접 고친 파일은 남김 |

예시 팩은 스펀지, 젖은 스펀지, 죽은 관 산호 블록, 베틀, 슬라임, 해, 케밥 그림, 하트·음표 파티클, 슬라임이 뛰는 소리의 바닐라 모습도 바꿉니다. 운영 중인 서버보다는 테스트 서버에 설치하세요. 원본은 [`snowlib-plugin/src/main/resources/example-pack`](../snowlib-plugin/src/main/resources/example-pack)에 있습니다.

## 파일 이름과 설정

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
| `items` | `swap-animation: false` | 손에 든 아이템이 이 모양으로 바뀔 때 손을 내렸다 올리지 않음 (1.21.4 이상). 활을 당기는 것처럼 모양을 이어서 바꿀 때 사용 |
| `gui` | `x: 0`, `y: 0` | 창 왼쪽 위 모서리 기준 이미지 위치(픽셀) |
| `hud` | [이미지로 만드는 HUD](display.md#이미지로-만드는-hud) 참고 | yml 하나가 HUD 하나가 됨 |
| `blocks` | `blocks: [dirt, sand]` | 모양을 바꿀 블록 (기본값 파일 이름) |
| `blocks` | `alternatives: [ruby_2]` | 위치마다 무작위로 섞을 다른 블록 파일 |
| `blocks` | `random-rotation: true` | 위치마다 가로 방향을 무작위로 회전 |
| `blocks` | `states: {"facing=east": 90}` | 블록 상태별 회전. `[위아래, 가로]`로도 적을 수 있음 |

`cache/ids.lock.yml`은 파일이 늘어나도 이미 지급한 아이템이나 설치한 블록의 모양이 바뀌지 않도록 번호를 고정합니다. 서버를 옮길 때 함께 옮기세요.

## 아이템과 GUI에 적용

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

## 블록

`blocks`에 PNG만 넣으면 같은 이름의 바닐라 텍스처(`textures/block/stone.png` 등)를 교체합니다. 모델이나 같은 이름의 `.yml`이 있으면 그 블록의 모델을 바꿉니다. **서버에 있는 그 블록 전체의 모양이 바뀝니다.** 기존 블록을 그대로 두고 추가하려면 [새 블록](#새-블록)을 사용하세요.

방향이 있는 블록은 `states`에 가능한 모든 상태를 적어야 합니다. 빠진 상태는 깨진 모델로 보입니다.

```java
BlockTexture.builder(this, "ruby_block")
        .source(TextureSource.file(this, "blocks/ruby_block.bbmodel"))
        .replaces(Material.REDSTONE_BLOCK)
        .register();
```

## 새 블록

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

## 갑옷

`armor`에 `ruby_layer_1.png`(투구·흉갑·신발)와 `ruby_layer_2.png`(레깅스)를 넣습니다. 겉날개는 `ruby_wings.png`이며 재료가 겉날개(`ELYTRA`)인 아이템에만 적용됩니다. 없는 부분은 생략할 수 있습니다.

```java
SnowItem.of(Material.DIAMOND_CHESTPLATE).armor(ArmorTexture.fromId("ruby"));
```

YAML 아이템에는 `armor: ruby`로 적습니다. 1.21.3 이상에서만 동작하고 인벤토리 아이콘은 바뀌지 않으므로 필요하면 `texture`를 함께 지정하세요.

## 몹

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

## 글리프와 글꼴

`font`에 PNG를 넣으면 채팅, 아이템 이름, 제목 등 모든 텍스트에 글자처럼 넣을 수 있습니다. `font/coin.png`는 `<glyph:coin>`입니다. 크기는 같은 이름의 yml에 `height`(기본값 9)와 `ascent`(기준선 위 높이, 기본값 8)로 정합니다.

```java
SnowText.of("<glyph:coin> <gold>100원").send(player);
```

TTF는 글꼴이 됩니다(Minecraft는 OTF를 읽지 못합니다). `font/title.ttf`는 `<font:snowlib:title>제목</font>`으로 사용하며, yml에 `size`, `oversample`, `shift: [x, y]`를 적을 수 있습니다.

## 소리

`sounds/boss/roar.ogg`의 ID는 `snowlib:boss.roar`입니다. OGG Vorbis만 사용할 수 있고, 거리와 방향이 적용되려면 모노여야 합니다.

```java
PackSound.fromId("boss.roar").play(boss.getLocation(), 1f, 1f);
```

YAML action에서는 `sound snowlib:boss.roar`처럼 namespace까지 적습니다. 같은 이름의 yml에 쓸 수 있는 설정은 `subtitle`, `volume`, `pitch`, `stream`(긴 음악), `alternatives`(무작위로 섞을 소리), `replaces`(바꿀 바닐라 소리)입니다.

## 언어

`lang/ko_kr.yml`에 문장을 적으면 클라이언트 언어에 맞는 문장이 보입니다. 단계로 나눠 적은 key는 `.`으로 이어집니다.

```yaml
menu:
  title: 메뉴    # <lang:menu.title>
```

## 파티클과 바닐라 텍스처

- `particles/lava.png`처럼 PNG를 바로 넣으면 같은 이름의 파티클 텍스처를 교체합니다.
- `particles/flame/0.png`, `1.png`처럼 폴더에 번호로 넣으면 `flame` 파티클이 그 이미지들을 사용합니다. 새 파티클 종류는 추가할 수 없습니다.
- 하늘, 날씨, 화면 요소처럼 전용 폴더가 없는 것은 `vanilla`에 바닐라 `textures` 폴더와 같은 경로로 넣습니다(예: `vanilla/environment/clouds.png`). 바닐라 경로는 버전마다 다를 수 있습니다. 예를 들어 해는 26.3에서 `environment/celestial/sun.png`입니다.

## 셰이더

셰이더는 버전마다 형식이 달라 자동으로 변환하지 않습니다. 버전 이름의 폴더에 넣으면 대상 버전에 맞는 것만 포함합니다.

```text
shaders/
├─ constants.yml                      BLUE: 0.8 → 파일의 ${BLUE}에 들어감
├─ 1.21.6-1.21.8/core/rendertype_text.fsh
└─ 26.1+/post_effect/creeper.json
```

폴더 이름은 `1.21.6`, `1.21.6-1.21.8`, `1.21.6+` 형식입니다. **맞지 않는 셰이더를 넣으면 클라이언트가 팩 전체의 적용에 실패할 수 있으니** 직접 시험한 버전만 적으세요. 서버가 새 후처리 효과를 켜는 공식 방법은 없으므로 바닐라 효과를 교체하는 방식만 가능합니다.

## 코드로 등록하기

위 기능은 모두 API로도 등록할 수 있습니다. `FontTexture`, `PackFont`, `PackSound`, `PackLanguage`, `ParticleTexture`, `VanillaTexture`, `ShaderPack`을 사용하세요.

```java
VanillaTexture.replace(this, "environment/clouds", TextureSource.resource(this, "clouds.png"));
ParticleTexture.replace(this, Particle.FLAME, TextureSource.resource(this, "f0.png"), TextureSource.resource(this, "f1.png"));
PackLanguage.register(this, "ko_kr", Map.of("menu.title", "메뉴"));
```

## GUI 이미지

GUI 이미지는 최대 256×256이며 6줄 상자 창은 176×222입니다. 이미지는 제목의 특수 문자로 그리므로 팩을 적용하지 않은 플레이어에게는 제목 앞에 깨진 문자가 보입니다.

## 다른 팩과 합치기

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

## 플레이어에게 적용

기본적으로 플러그인이 HTTP 서버를 열어, 접속한 플레이어와 팩이 바뀔 때 접속 중인 플레이어에게 자동으로 보냅니다. 팩에 넣을 파일이 없으면 포트를 열지 않습니다.

| `pack.delivery` 설정 | 기본값 | 의미 |
| --- | --- | --- |
| `enabled` | `true` | 자동 배포와 HTTP 서버 사용 여부 |
| `mode` | `http` | `game`이면 게임 포트로 팩도 함께 보내 **다른 포트를 열지 않아도 됩니다**(Paper, Folia). `external`이면 HTTP 서버 대신 `url`의 파일을 사용 |
| `bind`, `port` | `0.0.0.0`, `8163` | HTTP 서버 주소. **방화벽과 공유기에서 이 포트를 열어야 합니다** |
| `public-url` | 비어 있음 | 플레이어가 접속할 주소(예: `http://pack.example.com:8163`) |
| `url` | 비어 있음 | `external` 방식에서 zip을 올려 둔 주소 |
| `required` | `false` | `true`면 팩을 거절한 플레이어의 접속을 끊음 |
| `prompt` | 안내 문구 | 적용 여부를 묻는 화면의 문구 |
| `resend-on-build` | `true` | 내용이 바뀌면 접속 중인 플레이어에게도 다시 보냄 |

`public-url`을 비우면 플레이어가 서버에 접속할 때 쓴 주소를 사용합니다. Spigot이거나 Velocity·BungeeCord 같은 프록시를 쓰면 직접 적으세요. 프록시는 게임 접속만 넘겨주므로 `game` 방식 대신 `http`를 쓰세요. HTTP 서버는 완성된 팩 파일만 제공합니다.

`external` 방식에서는 `output`의 zip을 직접 올려야 합니다. 다시 빌드해 내용이 바뀌면 zip도 다시 올려야 하며, 다르면 클라이언트가 적용을 거부합니다.

`pack.build.target`에 `["1.21.4", "26.4"]`처럼 버전을 적으면 버전별 zip을 만듭니다. `send`는 서버와 같은 버전의 파일을 기준으로 보냅니다.

아이템과 블록의 모델 애니메이션은 지원하지 않습니다.
