[← README](../README.md)

# 구조물과 방 배치

- [저장하고 붙이기](#저장하고-붙이기)
- [표식](#표식)
- [방을 이어 만들기](#방을-이어-만들기)
- [인스턴스에서 쓰기](#인스턴스에서-쓰기)

## 저장하고 붙이기

게임 안에서는 두 모서리를 정하고 저장합니다. 상자의 내용, 표지판의 글, 액자 같은 엔티티까지 담습니다.

```text
/snowlib region pos1
/snowlib region pos2
/snowlib blueprint save tower
/snowlib blueprint paste tower 90      # 서 있는 칸이 북서쪽 아래 모서리
/snowlib blueprint undo
```

```java
Blueprint tower = Blueprint.named("tower");                 // plugins/SnowLibrary/structures/tower.nbt
Blueprint shipped = Blueprint.resource(plugin, "structures/tower.nbt");   // 플러그인 JAR 안

tower.paste(plugin)
        .rotate(90).mirror()
        .skipAir()                                          // 원래 지형을 남김
        .swap(Material.OAK_PLANKS, Material.SPRUCE_PLANKS)
        .integrity(0.8)                                     // 폐허처럼 군데군데 빠짐
        .perTick(200)                                       // 지어지는 모습이 보임
        .centered(location)
        .thenAccept(placed -> kit.later(Duration.ofMinutes(5), placed::undo));
```

바닐라의 구조물 블록으로 저장한 `.nbt`도 `structures` 폴더에 넣으면 쓸 수 있습니다. 높은 버전에서 저장한 파일은 낮은 버전에서 열리지 않으므로 지원할 가장 낮은 버전에서 저장하세요.

블록만 바꾸고 되돌리는 일은 [`BlockEdit`](toolkit.md#블록과-지형)이 간단합니다.

## 표식

첫 줄에 `@이름`을 적은 표지판은 붙일 때 사라지고 위치와 방향만 남습니다. 둘째 줄에는 덧붙일 글을 적을 수 있습니다.

```java
placed.marker("chest").getBlock().setType(Material.CHEST);
for (Location at : placed.markers("mob")) CustomMob.fromId("guard").spawn(at);
```

## 방을 이어 만들기

문이 있는 방을 여러 개 저장해 두면 문끼리 맞대어 매번 다른 공간을 만듭니다. 방은 겹치지 않고, 필요하면 돌려서 놓습니다.

1. 방마다 문 자리의 바닥 가운데에 `@door` 표지판을 세웁니다. 표지판은 방의 가장자리 칸에 있고, **앞이 방의 바깥을 보아야** 합니다.
2. 둘째 줄에 글을 적으면 글이 같은 문끼리만 이어집니다. 큰 문과 작은 문을 나눌 때 씁니다.
3. 시작 방에는 `@spawn`, 몹이 나올 곳에는 `@mob`처럼 원하는 표식을 더합니다.

```yaml
# content/layouts/crypt.yml
crypt:
  start: crypt/entrance
  end: crypt/boss             # 시작에서 가장 먼 곳에 놓임. 생략 가능
  count: 8-12                 # 처음과 마지막을 뺀 방의 수
  close: stone_bricks         # 이어지지 않은 문을 막음
  door-width: 3
  door-height: 3
  rooms:
    hall: {structure: crypt/hall, weight: 3}
    treasure: {structure: crypt/treasure, weight: 1, max: 1}
```

```java
RoomLayout.fromId("crypt").seed(42).build(corner).thenAccept(layout -> {
    layout.rooms().forEach(room -> plugin.getLogger().info(room.name() + " 깊이 " + room.depth()));
    layout.markers("mob").forEach(at -> CustomMob.fromId("guard").spawn(at));
});
```

`/snowlib blueprint layout crypt`로 서 있는 곳에 시험해 볼 수 있습니다. 방을 이을 수 없으면 이유를 알려 줍니다. 문이 하나뿐인 방만 있으면 이어 갈 수 없습니다.

## 인스턴스에서 쓰기

[인스턴스](systems.md#인스턴스)의 `structure`나 `layout`에 이름을 적습니다. `spawn`을 생략하면 `@spawn` 표식에서 시작하고, 몹의 `at`에 표식 이름을 적으면 표식마다 나옵니다.

```yaml
crypt_run:
  layout: crypt
  stages:
    explore:
      mobs: [{mob: skeleton, at: mob}, {mob: crypt_lord, at: boss}]
      goals: {lord: {type: kill, match: [crypt_lord], text: "군주 처치"}}
```
