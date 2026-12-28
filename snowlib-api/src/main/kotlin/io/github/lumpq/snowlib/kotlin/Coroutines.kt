package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.event.SnowEvents
import io.github.lumpq.snowlib.input.FormResult
import io.github.lumpq.snowlib.input.SnowForm
import io.github.lumpq.snowlib.input.SnowInput
import io.github.lumpq.snowlib.scheduler.SnowExecutor
import io.github.lumpq.snowlib.scheduler.SnowScheduler
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.plugin.Plugin
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.logging.Level
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.toJavaDuration

/**
 * 기다리는 코드를 위에서 아래로 적습니다. `kotlinx-coroutines` 없이 동작하고, 기다린 뒤에는 언제나 시작한 서버 스레드로 돌아옵니다.
 *
 * ```kotlin
 * player.launch(plugin) {
 *     val name = ask("길드 이름을 입력하세요") ?: return@launch
 *     val free = async { database.isFree(name) }        // 다른 스레드에서
 *     if (!free) return@launch player.sendMini("<red>이미 있는 이름입니다")
 *     repeat(3) { player.sendMini("<yellow>${3 - it}"); delay(1.seconds) }
 *     createGuild(player, name)
 * }
 * ```
 *
 * 플레이어나 엔티티로 시작하면 그 엔티티가 사라질 때, 플러그인으로 시작하면 플러그인이 꺼질 때 저절로 멈춥니다.
 */
@SnowDsl
class SnowScope internal constructor(
    /** 소유 플러그인입니다. */
    val plugin: Plugin,
    /** 이 작업이 묶인 엔티티; 플러그인으로 시작했으면 `null` */
    val entity: Entity?,
) {
    @Volatile
    private var waiting: Continuation<*>? = null

    /** 이미 끝났거나 [cancel]했으면 `false` */
    @Volatile
    var active: Boolean = true
        internal set

    internal val executor: SnowExecutor get() = SnowScheduler.of(plugin).let { if (entity == null) it.global() else it.entity(entity) }

    /** 다음에 기다리는 곳에서 멈춥니다. `finally`는 실행됩니다. */
    fun cancel() {
        active = false
        val paused = waiting ?: return
        waiting = null
        executor.run { paused.resumeWithException(CancellationException("취소됨")) }
    }

    private suspend fun <T> hold(start: (Continuation<T>) -> Unit): T {
        if (!active) throw CancellationException("취소됨")
        try {
            return suspendCoroutine {
                waiting = it
                start(it)
            }
        } finally {
            waiting = null
        }
    }

    /** 기다리는 동안 취소되었으면 결과를 버립니다. */
    private fun <T> finish(continuation: Continuation<T>, result: Result<T>) {
        if (waiting === continuation) executor.run { if (waiting === continuation) continuation.resumeWith(result) }
    }

    /** 서버 스레드를 막지 않고 기다립니다. */
    suspend fun delay(time: Duration) = hold<Unit> { continuation ->
        executor.runLater((time.inWholeMilliseconds / 50).coerceAtLeast(1)) { if (waiting === continuation) continuation.resume(Unit) }
    }

    /** 결과가 나올 때까지 기다립니다. 실패했으면 그 오류를 던집니다. */
    suspend fun <T> CompletableFuture<T>.await(): T = hold { continuation ->
        whenComplete { value, error ->
            finish(continuation, if (error == null) Result.success(value) else Result.failure((error as? CompletionException)?.cause ?: error))
        }
    }

    /** 다른 스레드에서 실행하고 결과를 기다립니다. 파일이나 네트워크처럼 느린 일에 쓰고, 안에서 월드를 다루지 마세요. */
    suspend fun <T> async(block: () -> T): T = hold { continuation -> SnowScheduler.of(plugin).async().run { finish(continuation, runCatching(block)) } }

    /** 조건이 맞을 때까지 [every]마다 확인합니다. [timeout]이 지나면 `false`를 반환합니다. */
    suspend fun until(timeout: Duration = Duration.INFINITE, every: Duration = 100.milliseconds, condition: () -> Boolean): Boolean {
        var spent = Duration.ZERO
        while (!condition()) {
            if (spent >= timeout) return false
            delay(every)
            spent += every
        }
        return true
    }

    /** 조건에 맞는 이벤트를 한 번 기다립니다. 시간이 지나면 `null`을 반환합니다. */
    suspend inline fun <reified E : Event> event(timeout: Duration, noinline filter: (E) -> Boolean = { true }): E? =
        SnowEvents.waitFor(plugin, E::class.java, filter, timeout.toJavaDuration()).await().orElse(null)

    /** 플레이어에게 묻고 답을 기다립니다. 취소하거나 나갔으면 `null`을 반환합니다. */
    suspend fun Player.ask(prompt: String, block: SnowInput.() -> Unit = {}): String? = SnowInput.of(plugin, prompt).apply(block).ask(this).await().orElse(null)

    /** 이 작업을 시작한 플레이어에게 묻습니다. */
    suspend fun ask(prompt: String, block: SnowInput.() -> Unit = {}): String? = (entity as? Player ?: error("플레이어로 시작한 작업에서만 쓸 수 있습니다.")).ask(prompt, block)

    /** 여러 값을 한 화면에서 입력받고 기다립니다. 취소했으면 `null`을 반환합니다. */
    suspend fun Player.form(title: String, block: SnowForm.() -> Unit): FormResult? = SnowForm.of(plugin, title).apply(block).open(this).await().orElse(null)
}

/** 서버 스레드에서 기다릴 수 있는 작업을 시작합니다. */
fun Plugin.launch(block: suspend SnowScope.() -> Unit): SnowScope = begin(SnowScope(this, null), block)

/** 이 엔티티의 스레드에서 기다릴 수 있는 작업을 시작합니다. 엔티티가 사라지면 멈춥니다. */
fun Entity.launch(plugin: Plugin, block: suspend SnowScope.() -> Unit): SnowScope = begin(SnowScope(plugin, this), block)

private fun begin(scope: SnowScope, block: suspend SnowScope.() -> Unit): SnowScope {
    scope.executor.run {
        block.startCoroutine(scope, object : Continuation<Unit> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(result: Result<Unit>) {
                scope.active = false
                val error = result.exceptionOrNull() ?: return
                if (error !is CancellationException) scope.plugin.logger.log(Level.SEVERE, "launch 작업에서 오류가 났습니다.", error)
            }
        })
    }
    return scope
}
