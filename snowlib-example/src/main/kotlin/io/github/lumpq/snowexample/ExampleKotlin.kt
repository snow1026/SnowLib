package io.github.lumpq.snowexample

import io.github.lumpq.snowlib.content.Dialogue
import io.github.lumpq.snowlib.kotlin.*
import io.github.lumpq.snowlib.system.Effects
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Zombie
import org.bukkit.plugin.java.JavaPlugin
import kotlin.time.Duration.Companion.seconds

// 능력치와 재화를 플레이어의 프로퍼티처럼 씀
val LivingEntity.power by statOf("snowexample:power")
var Player.gold by balanceOf("snowexample:gold", "kotlin 예시")

/** Kotlin으로 만드는 예. 메뉴의 'Kotlin 예시'에서 눌러 볼 수 있음 */
class ExampleKotlin(private val plugin: JavaPlugin) {
    data class Visit(var count: Int = 0)

    private val visits = plugin.playerData("kotlin_visits") { Visit() }

    init {
        plugin.enchant("thunder") {
            name("<yellow>천둥").maxLevel(3).items("trident", "sword").chance("level * 15").cooldown(3.seconds)
            onHit(Effects.damage("lightning", "2 + level * 2"), effect { location().world!!.strikeLightningEffect(location()) })
        }
        plugin.customMob("kotlin_guard", "zombie") {
            name("<aqua>Kotlin 경비병").attribute("max_health", 30).noBurn()
            drops("gold_ingot 2")
        }
        plugin.dialogue("kotlin_guide") {
            speaker("<aqua>안내원")
            page("hello") { it.text("Kotlin으로 만든 대화입니다.").choice("골드 받기", "gold").choice("닫기", null) }
            page("gold") { it.text("여기 있습니다.").run("currency snowexample:gold +50").next("hello") }
        }
        plugin.command("kotlin") {
            description("Kotlin 예시")
            playerOnly()
            runs { open(player) }
        }
    }

    fun open(player: Player) {
        visits.update(player) { it.apply { count++ } }
        plugin.gui("<dark_aqua>Kotlin 예시 <gray>(${visits.get(player).count}번째)") {
            rows(3)
            button(10, Material.CLOCK, "<yellow>기다리는 코드", "<gray>묻고, 세고, 다른 스레드에서 계산하기") { close(); player().countdownStory() }
            button(12, Material.EMERALD, "<yellow>골드 100으로 회복", "<gray>프로퍼티로 재화 쓰기") { player().buyHeal(); refresh() }
            button(14, Material.WRITABLE_BOOK, "<yellow>대화") { close(); val who = player(); plugin.global.later(0.1.seconds) { Dialogue.fromId("snowexample:kotlin_guide").start(who) } }
            button(16, Material.ZOMBIE_HEAD, "<yellow>경비병 소환", "<gray>brain { } 으로 행동 정하기") { close(); player().summonGuard() }
        }.open(player)
    }

    private fun Player.buyHeal() {
        if (gold < 100) return sendMini("<red>골드가 부족합니다: <gold>", "gold" to gold)
        gold -= 100.0
        snow.heal()
        sendMini("<green>회복했습니다. 남은 골드 <gold>", "gold" to gold)
    }

    /** 콜백 없이 위에서 아래로 적은 코드 */
    fun Player.countdownStory() = launch(plugin) {
        val name = ask("이름을 입력하세요") ?: return@launch sendMini("<gray>그만두었습니다")
        repeat(3) {
            sendMini("<yellow>${3 - it}")
            delay(1.seconds)
        }
        val sum = async { (1L..5_000_000L).sum() } // 다른 스레드에서 계산하는 동안 서버는 멈추지 않음
        sendMini("<green><name>님, 1부터 500만까지 더하면 <sum>입니다", "name" to name, "sum" to sum)
        location.moved(y = 1.0).draw(io.github.lumpq.snowlib.fx.Shape.star(5, 2.0, 0.8, 10), Particle.END_ROD.brush())
    }

    private fun Player.summonGuard() {
        val guard = io.github.lumpq.snowlib.content.CustomMob.fromId("snowexample:kotlin_guard").spawn(location.moved(z = 6.0)) as Zombie
        guard.brain(plugin) {
            patrol(6.0).detect(12.0).chase(1.1).leash(24.0)
            attack(3.0, 1.seconds)
            on("chase") { (target() as? Player)?.sendMini("<red>경비병이 당신을 봤습니다") }
        }
    }
}
