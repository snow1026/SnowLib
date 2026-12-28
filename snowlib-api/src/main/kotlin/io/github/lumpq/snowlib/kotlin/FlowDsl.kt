package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.flow.Channel
import io.github.lumpq.snowlib.flow.Countdown
import io.github.lumpq.snowlib.flow.MatchQueue
import io.github.lumpq.snowlib.flow.StateMachine
import io.github.lumpq.snowlib.scheduler.SnowSequence
import io.github.lumpq.snowlib.scheduler.SnowTask
import org.bukkit.entity.LivingEntity
import org.bukkit.plugin.Plugin
import kotlin.time.Duration
import kotlin.time.toJavaDuration

/** 카운트다운을 설정하고 바로 시작합니다. */
fun Plugin.countdown(seconds: Int, block: Countdown.() -> Unit): Countdown = Countdown.of(this, seconds).apply(block).start()

/**
 * 상태 머신을 설정하고 [first]에서 시작합니다.
 *
 * ```kotlin
 * val game = stateMachine(Phase.WAITING) {
 *     state(Phase.WAITING) { it.`when`({ players.size >= 4 }, Phase.PLAYING) }
 *     state(Phase.PLAYING) { it.enter(::spawnAll).after(5.minutes, Phase.ENDING) }
 * }
 * ```
 */
fun <S : Any> Plugin.stateMachine(first: S, block: StateMachine<S>.() -> Unit): StateMachine<S> = StateMachine.of<S>(this).apply(block).start(first)

/** 차례로 할 일을 정하고 바로 시작합니다. */
fun Plugin.sequence(block: SnowSequence.() -> Unit): SnowTask = SnowSequence.of(this).apply(block).start()

/** 시전 막대를 설정하고 바로 시작합니다. */
fun LivingEntity.channel(plugin: Plugin, time: Duration, block: Channel.() -> Unit): Channel = Channel.of(plugin, this, time.toJavaDuration()).apply(block).start()

/** 매칭 대기열을 만듭니다. */
fun Plugin.matchQueue(teams: Int, size: Int, block: MatchQueue.() -> Unit): MatchQueue = MatchQueue.of(this, teams, size).apply(block)
