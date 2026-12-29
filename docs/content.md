[← README](../README.md)

# 커스텀 콘텐츠와 월드

- [커스텀 콘텐츠](#커스텀-콘텐츠)
- [액션 조건과 변수](#액션-조건과-변수)
- [드롭 테이블](#드롭-테이블)
- [커스텀 몹](#커스텀-몹)
- [광석 생성](#광석-생성)
- [구역](#구역)
- [NPC와 대화](#npc와-대화)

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

파일을 직접 고치는 대신 [웹 편집기](admin.md#웹-편집기)를 쓸 수도 있습니다.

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

모양과 능력치는 [GUI 아이템 설정](basics.md#yaml-gui)과 같은 이름을 씁니다. 동작은 `right-click`, `shift-right-click`, `left-click`, `shift-left-click`, `hit`, `kill`, `break`, `consume`이고, `shift-` 동작을 적지 않으면 웅크려도 기본 동작이 실행됩니다. 상자나 문처럼 열 수 있는 블록을 클릭하면 블록이 우선합니다.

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
- 블록 재료를 써도 설치되지 않습니다. 설치할 것은 [새 블록](pack.md#새-블록)이나 [가구](#가구)로 만드세요.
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
| `permission 권한`, `op`, `gamemode survival`, `world 이름`, `region 이름` | 플레이어의 상태. `region`은 WorldGuard의 구역 이름도 됨 |
| `bedrock`, `server 이름 [이름...]` | [Bedrock Edition](hooks.md#bedrock)으로 접속함, 이 [서버](network.md)의 이름이 그중 하나임 |
| `sneaking`, `sprinting`, `flying`, `day`, `night` | 플레이어와 시간의 상태 |
| `fighting 10`, `shielded 5`, `controlled stun` | 최근 10초 안에 싸움, 보호막이 5 이상, 행동을 빼앗김. 값은 생략할 수 있음 |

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

`level: 3-7`을 적으면 소환할 때 레벨을 고르고, `attributes`와 `stats`의 수식에서 `level`로, 이름에서 `<mob_level>`로 씁니다. 기술의 `cast: 기술`은 [게임 구성 요소](systems.md#게임-구성-요소)의 기술을 몹이 쓰게 합니다.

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

`brain`을 적으면 순찰, 추격, 도망 같은 행동을 정할 수 있습니다. 자세한 내용은 [몹의 행동](ai.md)을 보세요.

`/snowlib mob spawn <몹> [개수] [레벨]`이나 `CustomMob.fromId("ruby_golem").spawn(location)`으로 소환합니다. `CustomMobSkillEvent`로 기술을 막거나 직접 만든 효과를 더할 수 있습니다. 종류는 엔티티에 저장되어 서버를 다시 켜도 유지되며, 능력치와 장비는 새로 소환한 몹부터, `brain`은 이미 있는 몹에도 바로 바뀝니다.

### 코드로 만들기

몹, 드롭 테이블, 구역, NPC, 대화도 코드로 만들 수 있습니다. 여기에 없는 설정은 yml의 이름으로 `set`에 적습니다.

```java
CustomMob.builder(plugin, "orc", "zombie").name("<green>오크").attribute("max_health", "40 + level * 5")
        .brain(MobBrain.guard(8).build()).drops("loot:orc").register();
LootTable.builder(plugin, "orc").rolls(1, 2).weighted("iron_ingot", 1, 3, 10).weighted("myplugin:orc_axe", 1, 1, 1).register();
Region.builder(plugin, "camp", Box.of(first, second)).flag("pvp", false).onEnter("title <red>오크 야영지").register();
Npc.builder(plugin, "guide", location).skin("Notch").dialogue("guide").register();
Dialogue.builder(plugin, "guide").speaker("<gold>안내원")
        .page("hello", page -> page.text("어서 오세요").choice("고맙습니다", null)).register();
```

`CustomMob.fromId("orc").exists()`처럼 정의되었는지 확인할 수 있습니다. 짧은 이름은 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씁니다. `CustomMobSpawnEvent`, `CustomMobDeathEvent`(드롭을 고칠 수 있음), `DialoguePageEvent`도 있습니다.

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

`flags`에는 `build`, `interact`, `pvp`, `damage`, `mob-damage`, `mob-spawn`, `explode`, `hunger`, `drop-items`, `keep-inventory`, `fly`, `abilities`(기술), `mounts`(펫과 탈것)를 적습니다. 겹치면 `priority`가 높은 구역을 따르고, `snowlib.region.bypass`(또는 `bypass`에 적은 권한)가 있으면 막히지 않습니다. OP는 기본으로 이 권한이 있습니다.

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
