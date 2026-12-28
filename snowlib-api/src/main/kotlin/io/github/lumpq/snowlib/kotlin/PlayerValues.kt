package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.system.Currency
import io.github.lumpq.snowlib.system.Gauge
import io.github.lumpq.snowlib.system.Stat
import io.github.lumpq.snowlib.system.Track
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import kotlin.properties.ReadOnlyProperty
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * 능력치를 엔티티의 프로퍼티처럼 읽습니다.
 *
 * ```kotlin
 * val LivingEntity.power by statOf("power")
 * var Player.mana by gaugeOf("mana")
 * var Player.gold by balanceOf("gold")
 *
 * if (player.gold >= 100) { player.gold -= 100; player.mana += 20 }
 * ```
 */
fun statOf(id: String): ReadOnlyProperty<LivingEntity, Double> = ReadOnlyProperty { entity, _ -> Stat.fromId(id).value(entity) }

/** 게이지를 엔티티의 프로퍼티처럼 읽고 바꿉니다. */
fun gaugeOf(id: String): ReadWriteProperty<LivingEntity, Double> = property({ Gauge.fromId(id).value(it) }, { entity, value -> Gauge.fromId(id).set(entity, value) })

/** 재화의 잔액을 플레이어의 프로퍼티처럼 읽고 바꿉니다. 기록에는 [reason]이 남습니다. */
fun balanceOf(id: String, reason: String = "kotlin"): ReadWriteProperty<Player, Double> =
    property({ Currency.fromId(id).balance(it) }, { player, value -> Currency.fromId(id).set(player, value, reason) })

/** 트랙의 레벨을 플레이어의 프로퍼티처럼 읽고 바꿉니다. */
fun levelOf(id: String): ReadWriteProperty<Player, Int> = property({ Track.fromId(id).level(it) }, { player, value -> Track.fromId(id).setLevel(player, value) })

private fun <R, T> property(get: (R) -> T, set: (R, T) -> Unit): ReadWriteProperty<R, T> = object : ReadWriteProperty<R, T> {
    override fun getValue(thisRef: R, property: KProperty<*>): T = get(thisRef)
    override fun setValue(thisRef: R, property: KProperty<*>, value: T) = set(thisRef, value)
}
