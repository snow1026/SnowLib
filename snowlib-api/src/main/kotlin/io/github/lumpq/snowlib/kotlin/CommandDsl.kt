package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.command.*
import io.github.lumpq.snowlib.registry.SnowRegistry
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.permissions.PermissionDefault
import org.bukkit.plugin.Plugin
import kotlin.time.Duration
import kotlin.time.toJavaDuration
import kotlin.time.toKotlinDuration

/** SnowLibrary DSL 블록의 수신자 혼용을 방지하는 Kotlin DSL marker입니다. */
@DslMarker
annotation class SnowDsl

/**
 * 이 플러그인 소유의 명령어를 정의하고 즉시 등록합니다.
 *
 * ```kotlin
 * command("heal") {
 *     permission("example.heal")
 *     val target = player("target")
 *     runs {
 *         target().health = 20.0
 *         reply("&a회복했습니다.")
 *     }
 * }
 * ```
 *
 * @receiver 명령어를 소유할 플러그인
 * @param name 최상위 명령어 이름
 * @param block 명령어 설정 DSL
 */
fun Plugin.command(name: String, block: CommandDsl.() -> Unit) {
    val commands = Commands.of(name)
    CommandDsl(commands).block()
    SnowRegistry.registerCommand(this, commands)
}

/** 최상위 또는 하위 명령어를 설정하는 fluent DSL scope입니다. */
@SnowDsl
@Suppress("unused")
class CommandDsl(
    /** 이 DSL이 설정하는 Java 명령어 builder입니다. */
    val builder: Commands,
) {
    /** 도움말에 표시할 설명을 설정합니다. */
    fun description(text: String) { builder.description(text) }
    /** 사용법 문자열을 설정합니다. */
    fun usage(text: String) { builder.usage(text) }
    /** 명령어 별칭을 설정합니다. */
    fun aliases(vararg names: String) { builder.aliases(*names) }
    /** 권한 노드와 Bukkit 기본 권한 수준을 설정합니다. */
    fun permission(node: String, default: PermissionDefault = PermissionDefault.OP) {
        builder.permission(node, default)
    }
    /** 권한 검사를 통과하지 못했을 때 보낼 메시지를 설정합니다. */
    fun permissionMessage(text: String) { builder.permissionMessage(text) }
    /** 추가 sender 조건과 조건 실패 시 메시지를 설정합니다. */
    fun requires(message: String, test: (CommandSender) -> Boolean) {
        builder.requires({ test(it) }, message)
    }
    /** 지정한 sender 유형 중 하나만 명령을 실행할 수 있도록 제한합니다. */
    fun senders(vararg types: SenderType) { builder.senders(*types) }
    /** 플레이어만 실행하도록 제한합니다. */
    fun playerOnly() { builder.playerOnly() }
    /** 콘솔만 실행하도록 제한합니다. */
    fun consoleOnly() { builder.consoleOnly() }
    /** 실행자별 쿨다운과 선택적 우회 권한을 설정합니다. */
    fun cooldown(time: Duration, bypass: String? = null) {
        builder.cooldown(time.toJavaDuration(), bypass)
    }
    /** 제한 시간 안에 같은 명령어를 한 번 더 입력하도록 확인 절차를 설정합니다. */
    fun confirm(time: Duration) { builder.confirm(time.toJavaDuration()) }
    /** Bukkit 명령 방송 동작을 활성화합니다. */
    fun broadcastToOps() { builder.broadcastToOps() }
    /** 자동 도움말 출력을 비활성화합니다. */
    fun noHelp() { builder.noHelp() }
    /** [RunScope.flag]로 확인할 수 있는 flag를 추가합니다. */
    fun flag(name: String) { builder.flag(name) }

    /** 이름이 지정된 하위 명령어를 추가하고 설정합니다. */
    fun sub(name: String, block: CommandDsl.() -> Unit) {
        builder.sub(name) { CommandDsl(it).block() }
    }

    // ---- 인자 ----
    /** 기존 인자를 추가하고 [runs]에서 사용할 수 있도록 반환합니다. */
    fun <T> arg(argument: Argument<T>): Argument<T> {
        builder.argument(argument)
        return argument
    }

    /** 생략 시 값이 nullable인 선택 인자를 추가합니다. */
    @Suppress("UNCHECKED_CAST")
    fun <T> optional(argument: Argument<T>): Argument<T?> = arg(argument.optional() as Argument<T?>)

    /** 생략된 경우 sender별 기본값을 사용하는 선택 인자를 추가합니다. */
    fun <T> optional(argument: Argument<T>, default: (CommandSender) -> T): Argument<T> = arg(argument.optional { default(it) })

    /** 한 토큰 문자열 인자를 추가합니다. */
    fun string(name: String) = arg(Arguments.string(name))
    /** 남은 입력 전체를 소비하는 문자열 인자를 추가합니다. */
    fun text(name: String) = arg(Arguments.greedy(name))
    /** [range] 범위의 정수 인자를 추가합니다. */
    fun int(name: String, range: IntRange = Int.MIN_VALUE..Int.MAX_VALUE) = arg(Arguments.integer(name, range.first, range.last))
    /** 지정한 양 끝 범위 안의 실수 인자를 추가합니다. */
    fun double(name: String, min: Double = -Double.MAX_VALUE, max: Double = Double.MAX_VALUE) = arg(Arguments.decimal(name, min, max))
    /** boolean 인자를 추가합니다. */
    fun bool(name: String) = arg(Arguments.bool(name))
    /** 대소문자를 구분하지 않는 선택지 인자를 추가합니다. */
    fun choice(name: String, vararg values: String) = arg(Arguments.choice(name, *values))
    /** 온라인 플레이어 인자를 추가합니다. */
    fun player(name: String): Argument<Player> = arg(Arguments.player(name))
    /** 바닐라 엔티티 선택자 인자를 추가합니다. */
    fun entities(name: String): Argument<List<Entity>> = arg(Arguments.entities(name))
    /** 로드된 월드 인자를 추가합니다. */
    fun world(name: String): Argument<World> = arg(Arguments.world(name))
    /** Bukkit material 인자를 추가합니다. */
    fun material(name: String): Argument<Material> = arg(Arguments.material(name))
    /** 세 토큰 좌표 인자를 추가합니다. */
    fun location(name: String): Argument<Location> = arg(Arguments.location(name))
    /** 기간 인자를 추가하고 파싱한 Java Duration을 Kotlin Duration으로 변환합니다. */
    fun time(name: String): Argument<Duration> = arg(
        Arguments.custom(name) { sender, input ->
            Arguments.duration(name).parser().apply(sender, input).toKotlinDuration()
        }
    )
    /** enum 상수 이름을 대소문자 구분 없이 파싱하는 인자를 추가합니다. */
    inline fun <reified E : Enum<E>> enum(name: String) = arg(Arguments.enumOf(name, E::class.java))

    // ---- 실행 ----
    /** 명령어 자동완성 후보를 반환하는 함수를 설정합니다. */
    fun suggests(block: (CommandContext) -> List<String>) {
        builder.suggests { block(it) }
    }

    /** 이 명령 노드의 실행 중 발생한 예외를 처리합니다. */
    fun onError(block: RunScope.(Throwable) -> Unit) {
        builder.onError { context, error -> RunScope(context).block(error) }
    }

    /** 동기 실행 callback을 설정합니다. */
    fun runs(block: RunScope.() -> Unit) {
        builder.executes { RunScope(it).block() }
    }

    /** 비동기 실행 callback을 설정합니다. Bukkit API 접근은 소유 context scheduler로 전환해야 합니다. */
    fun runsAsync(block: RunScope.() -> Unit) {
        builder.async()
        runs(block)
    }
}

/** 파싱된 sender·인자·flag와 응답 기능을 제공하는 명령 실행 scope입니다. */
@SnowDsl
@Suppress("unused")
class RunScope(
    /** 원본 명령 실행 context입니다. */
    val context: CommandContext,
) {
    /** Bukkit 명령 sender입니다. */
    val sender: CommandSender get() = context.sender
    /** 플레이어 sender입니다. 플레이어 명령이 아니면 [CommandException]을 던집니다. */
    val player: Player get() = context.player() ?: fail("플레이어만 사용할 수 있습니다.")

    /** 해당 인자 정의에 연결된 파싱 값을 조회합니다. */
    operator fun <T> Argument<T>.invoke(): T = context.get(this)

    /** 지정한 flag가 입력되었는지 확인합니다. */
    fun flag(name: String) = context.has(name)
    /** 명령 sender에게 메시지를 보냅니다. */
    fun reply(message: String) = context.reply(message)
    /** stack trace 없이 사용자에게 전달되는 명령 오류를 던집니다. */
    fun fail(message: String): Nothing = throw CommandException(message)
}
