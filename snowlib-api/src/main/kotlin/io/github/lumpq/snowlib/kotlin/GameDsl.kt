package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.SnowKit
import io.github.lumpq.snowlib.combat.Combat
import io.github.lumpq.snowlib.combat.Find
import io.github.lumpq.snowlib.combat.Shot
import io.github.lumpq.snowlib.combat.Zone
import io.github.lumpq.snowlib.event.SnowEvents
import io.github.lumpq.snowlib.player.SnowPlayer
import io.github.lumpq.snowlib.system.Damage
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.plugin.Plugin
import kotlin.time.Duration
import kotlin.time.toJavaDuration

/** 이 플러그인에 묶인 도구 모음입니다. */
val Plugin.kit: SnowKit get() = SnowKit.of(this)

/** 자주 하는 일을 이어서 적을 수 있게 감싼 플레이어입니다. */
val Player.snow: SnowPlayer get() = SnowPlayer.of(this)

/** 최대 체력에 대한 현재 체력의 비율(0~1)입니다. */
val LivingEntity.healthRatio: Double get() = Combat.healthRatio(this)

/**
 * 이 엔티티를 기준으로 주변의 생물을 찾습니다.
 *
 * ```kotlin
 * player.find { cone(5.0, 90.0).enemies().visible() }.forEach { player.hit(it, 8.0) }
 * ```
 */
fun LivingEntity.find(block: Find.() -> Unit): List<LivingEntity> = Find.from(this).apply(block).list()

/** 이 엔티티가 [target]에게 피해를 주고, 실제로 준 피해를 반환합니다. */
fun LivingEntity.hit(target: LivingEntity, amount: Double, block: Damage.() -> Unit = {}): Double =
    Damage.of(amount).attacker(this).apply(block).deal(target)

/** 투사체를 설정하고 바로 쏩니다. */
fun LivingEntity.shoot(plugin: Plugin, block: Shot.() -> Unit) = Shot.from(this).apply(block).launch(plugin)

/** 이 엔티티를 따라다니는 범위를 설정하고 바로 시작합니다. */
fun LivingEntity.aura(plugin: Plugin, block: Zone.() -> Unit): Zone = Zone.around(this).apply(block).start(plugin)

/** 조건에 맞는 이벤트를 한 번 기다립니다. 시간이 지나면 [block]에 `null`을 전달합니다. */
inline fun <reified E : Event> Plugin.waitFor(timeout: Duration, noinline filter: (E) -> Boolean, crossinline block: (E?) -> Unit) {
    SnowEvents.waitFor(this, E::class.java, filter, timeout.toJavaDuration()).thenAccept { block(it.orElse(null)) }
}
