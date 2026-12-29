[← README](../README.md)

# Kotlin

`snowlib-api`에 확장이 들어 있어 따로 추가할 것이 없습니다. Kotlin 표준 라이브러리도 SnowLibrary에 들어 있으므로 플러그인에는 `compileOnly`로 충분합니다.

```kotlin
import io.github.lumpq.snowlib.kotlin.*
import kotlin.time.Duration.Companion.seconds
```

- [기다리는 코드](#기다리는-코드)
- [값을 프로퍼티처럼](#값을-프로퍼티처럼)
- [정의하기](#정의하기)
- [전투와 몹](#전투와-몹)
- [월드와 연출](#월드와-연출)
- [명령어, 설정, GUI](#명령어-설정-gui)
- [전체 목록](#전체-목록)

## 기다리는 코드

`launch` 안에서는 콜백 없이 위에서 아래로 적습니다. `kotlinx-coroutines`가 필요 없고, 기다린 뒤에는 언제나 서버 스레드로 돌아옵니다.

```kotlin
player.launch(plugin) {
    val name = ask("길드 이름을 입력하세요") ?: return@launch
    val free = async { database.isFree(name) }               // 다른 스레드에서
    if (!free) return@launch player.sendMini("<red>이미 있는 이름입니다")
    repeat(3) { player.sendMini("<yellow>${3 - it}"); delay(1.seconds) }
    val moved = scheduler.teleport(player, arena).await()    // CompletableFuture 기다리기
    val hit = event<EntityDamageByEntityEvent>(10.seconds) { it.damager == player }
    player.sendMini(if (hit == null) "<gray>시간 초과" else "<green>명중!")
}
```

플레이어나 엔티티로 시작하면 그 엔티티가 사라질 때 멈추고, `plugin.launch { }`는 플러그인이 꺼질 때 멈춥니다. 돌려받은 `SnowScope`의 `cancel()`로 직접 멈출 수 있고 `finally`는 실행됩니다. Folia에서도 그 엔티티의 스레드로 돌아옵니다.

## 값을 프로퍼티처럼

```kotlin
val LivingEntity.power by statOf("power")
var Player.mana by gaugeOf("mana")
var Player.gold by balanceOf("gold")
var Player.combatLevel by levelOf("combat")

if (player.gold >= 100) { player.gold -= 100; player.mana += 20 }
```

## 정의하기

```kotlin
enchant("thunder") {
    name("<yellow>천둥").maxLevel(3).items("trident").cooldown(3.seconds)
    onHit(Effects.damage("lightning", "level * 3"), effect { location().world!!.strikeLightningEffect(location()) })
}
pet("fox") { name("<gold>여우").type("fox").stat("crit_chance", "5 + level").levels(10, "20 * level") }
customMob("guard", "zombie") { name("<aqua>경비병").attribute("max_health", 40).brain(MobBrain.guard(8.0).build()) }
region("town", first..second) { flag("pvp", false).onEnter("title <green>마을") }
dialogue("smith") {
    speaker("<gold>대장장이")
    page("hello") { it.text("무엇을 만들까?").choice("검", "sword").choice("다음에", null) }
    page("sword") { it.text("여기 있네").run("give iron_sword") }
}
```

## 전투와 몹

```kotlin
player.find { cone(5.0, 90.0).enemies().visible() }.forEach { player.hit(it, 8.0) { critical(25.0, 1.5) } }
enemy.control(Control.STUN, 2.seconds, player)
player.shield(10.0, 5.seconds)

zombie.brain(plugin) {
    patrol(8.0).detect(16.0).chase(1.2)
    attack(5.0, 1.seconds)
    on("chase") { (target() as? Player)?.sendMini("<red>들켰습니다!") }
}
phantom.mount(plugin, player) { speed(0.7).fly() }
```

## 월드와 연출

```kotlin
if (player.location in (first..second)) { ... }
val (x, y, z) = player.location
location.moved(y = 1.0).draw(Shape.star(5, 2.0, 0.8, 10), Particle.END_ROD.brush { count(2) })
editBlocks { fill(box, Material.STONE).perTick(500) }.thenAccept { undo -> global.later(1.minutes) { undo.run() } }
Blueprint.named("tower").pasteAt(plugin, corner) { rotate(90) }
```

## 명령어, 설정, GUI

```kotlin
command("hello") {
    description("인사합니다")
    val target = player("target")
    runs { reply("안녕하세요, ${target().name}님!") }
}

data class Home(var x: Double = 0.0)
val homes = playerData("homes") { Home() }
val limits = dataMap<Int>("limits")
limits["daily"] = 3

gui("<gold>메뉴") {
    rows(3)
    button(13, Material.EMERALD, "<green>상점", "<gray>클릭해서 열기") { close(); shop.open(player()) }
}.open(player)

player.tell(lang, "shop.bought", "count" to 3)
```

## 전체 목록

| 분야 | 확장 |
| --- | --- |
| 기다리기 | `launch` `delay` `async` `await` `until` `event` `ask` `form` |
| 구성 요소 | `stat` `gauge` `damageType` `status` `ability` `track` `currency` `objective` `profile` `equipSlot` `itemSet` `groupType` `instanceType` `leaderboard` `unlockTree` `enchant` `pet`, `statOf` `gaugeOf` `balanceOf` `levelOf` |
| 콘텐츠 | `customItem` `recipe` `customMob` `lootTable` `region` `npc` `dialogue` `furniture` `hologram` `hud` `cutscene`, `ItemStack.data` `ItemStack.customEnchants` `Entity.customMob` `Location.regions` |
| 전투 | `find` `hit` `shoot` `aura` `zone` `control` `shield` `modify` `protect` `bossFight` `waves` `keyCombo` `effect` `Mob.brain` `Mob.mind` `mount` |
| 흐름 | `countdown` `stateMachine` `sequence` `channel` `matchQueue` `limiter` `waitFor`, `global` `async` `later` `every` |
| 월드 | `first..second` `in` `blocks` `moved` `editBlocks` `pasteAt` `buildRooms` `pathTo` |
| 연출 | `brush` `draw` `animate` `shake` `vignette` `leap` `push` `follow` `prop` |
| 여러 서버 | `netChannel` `ask` `sharedMap` `sendTo` `sendToGroup` `teleport` `onNetwork` `networkLock` `networkOnce` `UUID.sendMini` |
| 기록과 성능 | `ledger` `recordItem` `last` `timed` |
| 연동 | `canBuild` `canAttack` `isBedrock` |
| 데이터 | `snowConfig` `value` `section` `playerData` `dataMap` `database` `registry` |
| 화면 | `gui` `button` `item` `shop` `mailbox` `ask` `form` `language` `tell` `sendMini` |
| 리소스팩 | `itemTexture` `blockTexture` `customBlock` `armorTexture` `guiTexture` `mobTexture` `packSound` `imageHud` `shader` |

시간은 `5.seconds`처럼 적습니다. 여기에 없는 Java 메서드에는 `.toJavaDuration()`으로 넘기세요. 예시는 [ExampleKotlin.kt](../snowlib-example/src/main/kotlin/io/github/lumpq/snowexample/ExampleKotlin.kt)에 있습니다.
