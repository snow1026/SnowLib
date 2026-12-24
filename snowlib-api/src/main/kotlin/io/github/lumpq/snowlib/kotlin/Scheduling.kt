package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.scheduler.SnowExecutor
import io.github.lumpq.snowlib.scheduler.SnowScheduler
import io.github.lumpq.snowlib.scheduler.SnowTask
import org.bukkit.Location
import org.bukkit.entity.Entity
import org.bukkit.plugin.Plugin
import kotlin.time.Duration

private val Duration.ticks: Long get() = inWholeMilliseconds / 50

/** 플러그인 소유의 전역 tick executor입니다. */
@Suppress("unused")
val Plugin.global: SnowExecutor get() = SnowScheduler.of(this).global()
/** 플러그인 소유의 비동기 executor입니다. Bukkit API thread-safety 규칙을 지켜야 합니다. */
val Plugin.async: SnowExecutor get() = SnowScheduler.of(this).async()

/** 지정 플러그인 scheduler에서 이 엔티티의 executor를 반환합니다. */
@Suppress("unused")
fun Entity.executor(plugin: Plugin): SnowExecutor = SnowScheduler.of(plugin).entity(this)
/** 지정 플러그인 scheduler에서 이 위치가 속한 region executor를 반환합니다. */
@Suppress("unused")
fun Location.executor(plugin: Plugin): SnowExecutor = SnowScheduler.of(plugin).region(this)

/**
 * [delay] 뒤에 [block]을 한 번 실행합니다. 기간은 50ms 단위의 tick으로 버림 변환됩니다.
 *
 * ```kotlin
 * player.executor(plugin).later(3.seconds) { player.sendMessage("3초 지났습니다") }
 * ```
 */
@Suppress("unused")
fun SnowExecutor.later(delay: Duration, block: () -> Unit): SnowTask =
    runLater(delay.ticks) { block() }

/**
 * [delay] 뒤 첫 실행을 시작하고 [period] 간격으로 [block]을 반복합니다.
 *
 * 반복을 멈추려면 [block] 내부에서 receiver task를 취소하세요. 기간은 정수 tick으로 버림 변환됩니다.
 */
@Suppress("unused")
fun SnowExecutor.every(
    period: Duration,
    delay: Duration = period,
    block: SnowTask.() -> Unit,
): SnowTask = runTimer(delay.ticks, period.ticks) { it.block() }
