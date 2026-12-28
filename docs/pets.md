[← README](../README.md)

# 펫과 탈것

- [펫](#펫)
- [코드로 다루기](#코드로-다루기)
- [탈것](#탈것)
- [주의할 점](#주의할-점)

## 펫

```yaml
# content/pets/bear.yml
bear:
  name: "<white>흰곰"
  type: polar_bear                  # 또는 mob: 커스텀 몹의 ID (모델도 그대로 쓰임)
  icon: snow_block
  lore: ["적과 함께 싸우고 탈 수도 있습니다"]
  attributes: {max_health: 30 + level * 5}
  scale: 0.8                        # 크기
  follow: {near: 3, far: 20, speed: 1.3}
  attack: {damage: 3 + level, every: 1s}   # 주인과 싸우는 상대를 공격. 없으면 따라다니기만 함
  invulnerable: false               # 기본값은 true
  respawn: 30s                      # 쓰러진 뒤 돌아올 때까지
  stats: {defense: 5 + level * 2}   # 데리고 있는 동안 주인에게. abilities도 가능
  max-level: 20
  xp: 50 * level
  sources: [{type: kill, xp: 20}]   # 트랙과 같은 형식
  mount: {speed: 0.35, sprint: 1.5, jump: 1.2}   # fly: true, swim: true
  summon: [{type: sound, sound: entity.polar_bear.ambient}]
  level-up: ["message <green>흰곰이 자랐습니다"]
```

- 가진 펫, 레벨, 이름은 저장됩니다. 다시 접속하거나 월드를 옮기면 데리고 있던 펫이 따라옵니다.
- 펫을 우클릭하면 타고, 웅크리고 우클릭하면 펫 창이 열립니다. 주인과 펫은 서로 다치지 않습니다.
- `systems.pets.max-active`(기본 1)만큼 함께 데리고 다닐 수 있습니다.
- 액션 `pet menu`, `pet give|take|summon|dismiss|ride 이름`, `pet xp 이름 양`, 조건 `pet 이름`(데리고 있음), `owns-pet 이름`, 치환자 `<pet>`, `<pet_level>`, 수식 `pet.bear`(데리고 있을 때의 레벨)
- `/snowlib pet give|take <펫> [대상]`

## 코드로 다루기

```java
Pet bear = Pet.builder(plugin, "bear").name("<white>흰곰").type("polar_bear")
        .stat("defense", "5 + level * 2").attack("3 + level", Duration.ofSeconds(1))
        .levels(20, "50 * level").xp("kill", 20).mortal(Duration.ofSeconds(30)).mount(0.35, 1.2)
        .register();

bear.give(player);
bear.summon(player);          // SUCCESS, NOT_OWNED, RESTING, CANCELLED
bear.addXp(player, 100);
bear.nickname(player, "콩이");
bear.ride(player);
Pet.openMenu(player);
Player owner = Pet.owner(entity);
```

`PetEvent`로 부르기와 타기를 막거나 레벨 업과 죽음을 알 수 있습니다.

## 탈것

펫이 아니어도 어떤 생물이든 이동 키로 몰 수 있습니다.

```java
Mount.of(plugin, phantom).speed(0.7).fly()
        .onJump(rider -> Combat.beam(rider, 20, 1, Brush.of(Particle.FLAME), enemy -> Combat.damage(rider, enemy, 5)))
        .onEnd(rider -> phantom.remove())
        .ride(player);
```

| 메서드 | 내용 |
| --- | --- |
| `speed` `sprint` | 한 틱에 움직이는 블록 수(걷는 플레이어가 0.22쯤)와 달리기 키의 배수 |
| `jump` `step` | 점프의 세기, 뛰지 않고 오르는 높이 |
| `fly` `swim` | 보는 방향으로 날거나 헤엄침. 점프 키로 올라감 |
| `onJump` `onTick` `onEnd` | 점프 키, 매 틱, 내렸을 때 |

타는 동안 몹의 생각은 멈추고 내리면 돌아옵니다. 내리는 키는 웅크리기입니다.

## 주의할 점

- 말, 돼지처럼 바닐라에서 조종하는 몹에 안장이 있으면 클라이언트가 직접 움직여 `Mount`의 빠르기가 적용되지 않을 수 있습니다.
- 1.21.1 이하에서는 달리기 키를 알 수 없습니다. Spigot 1.21.1 이하에서는 이동 키도 알 수 없어 보는 방향으로 가고, 아래를 보면 멈춥니다.
- 펫은 월드에 저장하지 않고 필요할 때 다시 만듭니다. 엔티티에 직접 붙인 값은 다시 부르면 사라집니다.
