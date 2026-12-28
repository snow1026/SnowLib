[← README](../README.md)

# 인챈트와 강화

- [커스텀 인챈트](#커스텀-인챈트)
- [얻고 붙이는 방법](#얻고-붙이는-방법)
- [강화](#강화)
- [보석](#보석)
- [이벤트](#이벤트)

## 커스텀 인챈트

바닐라 아이템과 커스텀 아이템에 모두 붙습니다. 설명 맨 위에 바닐라 인챈트처럼 표시됩니다.

```yaml
# content/enchants/weapon.yml
vampire:
  name: "<red>흡혈"
  max: 5
  items: [sword, axe]                # 생략하면 무엇에나
  conflicts: [holy, fire_aspect]     # 커스텀과 바닐라 인챈트
  lore: ["<chance>% 확률로 피해의 일부를 회복"]   # 책에 표시
  chance: 20 + level * 10
  cooldown: 1
  weight: 10                         # 인챈트 테이블에서 나올 비중. 없으면 나오지 않음
  hit: [{type: heal, amount: damage * 0.1 * level, target: self}]
guardian:
  name: "<gold>수호"
  max: 3
  items: [armor, shield]
  stats: {defense: level * 5}        # 입고 있는 동안. abilities도 가능
```

| 설정 | 내용 |
| --- | --- |
| `items` | `weapon` `sword` `axe` `mace` `trident` `spear` `bow` `crossbow` `tool` `pickaxe` `shovel` `hoe` `armor` `helmet` `chestplate` `leggings` `boots` `shield` `elytra` `fishing_rod`, 재료 이름, 커스텀 아이템의 ID나 태그 |
| `hit` `break` `kill` | 손에 든 아이템의 인챈트가 때리거나, 캐거나, 처치했을 때 |
| `hurt` | 입은 갑옷과 방패의 인챈트가 맞았을 때. 대상은 때린 쪽 |
| `curse: true` | 숫돌로 지워지지 않음 |

효과는 [게임 구성 요소](systems.md#효과와-대상)와 같습니다. 수식에서 `level`은 인챈트의 레벨, `damage`는 피해입니다. 같은 인챈트가 여러 장비에 있으면 레벨을 더합니다.

```java
CustomEnchant.builder(plugin, "thunder").name("<yellow>천둥").maxLevel(3).items("trident")
        .chance("level * 15").cooldown(Duration.ofSeconds(3))
        .onHit(Effects.damage("lightning", "2 + level * 2"))
        .register();

ItemStack sword = CustomEnchant.fromId("vampire").apply(item, 3);   // 0이면 지움
Map<CustomEnchant, Integer> all = CustomEnchant.of(sword);
SnowItem.of(Material.DIAMOND_SWORD).enchant("sharpness", 5).enchant("myplugin:vampire", 3);
```

아이템 yml의 `enchantments`에도 `"myplugin:vampire": 3`처럼 함께 적습니다. 수식의 `enchant.vampire`는 착용한 레벨의 합이고, `if: enchanted vampire 2`로 손에 든 아이템을 확인합니다.

## 얻고 붙이는 방법

- **인챈트 테이블:** 쓸 때마다 `systems.enchants.table-chance`(기본 25%)의 확률로 `weight`를 정한 인챈트가 함께 붙습니다.
- **모루:** 책이나 같은 종류의 아이템을 합칩니다. 같은 레벨끼리는 한 단계 오릅니다.
- **책을 들고 클릭:** 인벤토리의 아이템을 책으로 클릭하면 바로 붙습니다. `systems.enchants.drag-book: false`로 끕니다.
- **숫돌:** 저주가 아닌 것을 지웁니다.
- **명령어와 액션:** `/snowlib enchant item|book <인챈트> [레벨]`, `item-enchant vampire 3`, `enchant-book vampire 3`

## 강화

커스텀 아이템의 `upgrade`에 규칙을 적습니다.

```yaml
rune_sword:
  material: diamond_sword
  upgrade:
    max: 15
    cost: {gold: 20 * level}            # level은 도전하는 단계
    items: {amethyst_shard: level}      # 재료. 커스텀 아이템도 가능
    chance: 100 - level * 8
    bonus: 5                            # 이어서 실패할 때마다 5%씩 오름
    guaranteed: 10                      # 열 번째 도전은 반드시 성공
    fail: {6: down, 11: destroy}        # 6강 도전부터 내려가고, 11강 도전부터 부서짐. 하나로 적으려면 fail: down
    safe: 5                             # 5강 밑으로는 내려가지 않음
    protect: "myplugin:protect_scroll"  # 쓰면 실패해도 내려가거나 부서지지 않음
    stats: {power: level * 3}
```

실패한 횟수는 아이템에 저장되고, 단계가 바뀌면 처음부터 셉니다.

```java
ItemData.openUpgrade(player);                          // 확률, 비용, 다음 모습이 보이는 창
ItemData.UpgradeInfo info = ItemData.upgradeInfo(player, item);
ItemData.UpgradeResult result = ItemData.upgrade(player, true);   // 손에 든 것을, 보호 아이템을 써서
```

yml에서는 `item-upgrade menu`, `item-upgrade`, `item-upgrade protect` 액션을 씁니다.

## 보석

`sockets: [red, "*"]`인 아이템에 `gem: {fits: [red], stats: {power: 5}}`인 아이템을 끼웁니다. `item-socket` 액션은 왼손의 보석을 오른손 아이템에 끼우고, `item-unsocket 1`과 `ItemData.unsocket(player, 0)`은 빼서 돌려줍니다.

## 이벤트

- `EnchantProcEvent`: 효과가 발동하기 직전. 취소 가능
- `ItemUpgradeEvent`: 강화 직전(`getResult()`가 `null`)과 결과가 나온 뒤. 직전에는 `setChance`로 확률을 바꾸거나 취소
