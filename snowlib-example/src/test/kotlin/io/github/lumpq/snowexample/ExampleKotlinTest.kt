package io.github.lumpq.snowexample

import io.github.lumpq.snowlib.kotlin.*
import io.github.lumpq.snowlib.test.SnowTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** Kotlin DSL과 launch */
class ExampleKotlinTest {
    private fun run(block: SnowTest.(SnowExample, PlayerMock) -> Unit) = SnowTest.start().use { it.block(it.load(SnowExample::class.java), it.player("Snow")) }

    @Test
    fun properties() = run { plugin, player ->
        player.gold = 150.0
        command(player, "kotlin")
        assertEquals("Kotlin 예시 (1번째)", title(player))
        player.health = 5.0
        click(player, 12)
        assertEquals(50.0, player.gold)
        assertEquals(io.github.lumpq.snowlib.combat.Combat.maxHealth(player), player.health)
        assertTrue(plugin.enchant("tmp") { name("임시") }.exists())
    }

    @Test
    fun launchWaitsOnTheServerThread() = run { plugin, player ->
        val steps = mutableListOf<String>()
        plugin.launch {
            steps += "시작"
            delay(2.seconds)
            steps += "기다림"
            steps += async { "계산" }
            steps += if (until(1.seconds) { false }) "참" else "시간 초과"
        }
        tick(2)
        assertEquals(listOf("시작"), steps)
        pass(Duration.ofSeconds(6))
        assertEquals(listOf("시작", "기다림", "계산", "시간 초과"), steps)
        var cleaned = false
        val scope = player.launch(plugin) { try { delay(100.seconds) } finally { cleaned = true } }
        tick(2)
        scope.cancel()
        tick(2)
        assertTrue(cleaned && !scope.active)
    }

    @Test
    fun data() = run { plugin, player ->
        val map = plugin.dataMap<Int>("numbers")
        map["one"] = 1
        assertEquals(1, map.find("one"))
        assertNull(map.find("two"))
        val box = player.location.moved(-2.0, -2.0, -2.0)..player.location.moved(2.0, 2.0, 2.0)
        assertTrue(player.location in box)
        assertEquals(125, box.blocks.count())
    }

    @Test
    fun network() = run { plugin, player ->
        val votes = plugin.sharedMap<Int>("votes")
        votes["desert"] = 2
        assertEquals(2, votes.get("desert").get())
        val length = plugin.netChannel<String>("length").answer(Int::class.javaObjectType) { java.util.concurrent.CompletableFuture.completedFuture(it.length) }
        var answer = 0
        plugin.launch { answer = length.ask<Int>("local", "눈사람").await() }
        assertTrue(until(Duration.ofSeconds(10)) { answer == 3 })
        player.gold = 100.0
        ledger("시험", player) { player.gold -= 40.0 }
        val found = player.ledger { key("gold").reason("시험").last(1.hours) }
        assertTrue(until(Duration.ofMinutes(2)) { found.isDone })
        assertEquals(listOf(-40.0), found.join().map { it.amount })
        assertEquals(7, plugin.timed("계산") { 3 + 4 })
        assertTrue(player.canBuild(player.location) && !player.isBedrock)
    }
}
