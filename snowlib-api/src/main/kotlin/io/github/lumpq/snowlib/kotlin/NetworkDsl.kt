@file:JvmName("NetworkDsl")

package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.hook.Bedrock
import io.github.lumpq.snowlib.hook.Protection
import io.github.lumpq.snowlib.ledger.Ledger
import io.github.lumpq.snowlib.ledger.LedgerEntry
import io.github.lumpq.snowlib.ledger.LedgerQuery
import io.github.lumpq.snowlib.network.NetChannel
import io.github.lumpq.snowlib.network.Network
import io.github.lumpq.snowlib.network.NetworkLocation
import io.github.lumpq.snowlib.network.NetworkLock
import io.github.lumpq.snowlib.network.SharedMap
import io.github.lumpq.snowlib.perf.Perf
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.time.Duration
import kotlin.time.toJavaDuration

// ---- 여러 서버 ----
/** 다른 서버의 같은 플러그인과 주고받는 통로를 엽니다. */
inline fun <reified T : Any> Plugin.netChannel(name: String): NetChannel<T> = NetChannel.of(this, name, T::class.javaObjectType)

/** 모든 서버가 함께 보는 값을 엽니다. */
inline fun <reified T : Any> Plugin.sharedMap(name: String): SharedMap<T> = SharedMap.of(this, name, T::class.javaObjectType)

/** 서버 하나에 물어봅니다. [SnowScope] 안에서는 `await()`로 답을 기다립니다. */
inline fun <reified R : Any> NetChannel<*>.ask(server: String, value: Any): CompletableFuture<R> {
    @Suppress("UNCHECKED_CAST")
    return (this as NetChannel<Any>).ask(server, value, R::class.javaObjectType)
}

/** `votes["desert"] = 3`처럼 넣습니다. */
operator fun <T> SharedMap<T>.set(key: String, value: T) {
    put(key, value)
}

/** 시간이 지나면 사라지는 값을 넣습니다. */
fun <T> SharedMap<T>.put(key: String, value: T, life: Duration): CompletableFuture<Void> = put(key, value, life.toJavaDuration())

/** 다른 서버로 보냅니다. 옮겨 가면 `true`입니다. */
fun Player.sendTo(server: String): CompletableFuture<Boolean> = Network.send(this, server)

/** 같은 역할의 서버 중 한가한 곳으로 보냅니다. */
fun Player.sendToGroup(group: String): CompletableFuture<Boolean> = Network.sendToGroup(this, group)

/** 어느 서버의 위치로든 옮깁니다. */
fun Player.teleport(to: NetworkLocation): CompletableFuture<Boolean> = Network.teleport(this, to)

/** 서버 이름까지 담은 위치입니다. */
val Location.onNetwork: NetworkLocation get() = NetworkLocation.of(this)

/** 어느 서버에 있든 글을 보냅니다. */
fun UUID.sendMini(mini: String): CompletableFuture<Boolean> = Network.message(this, mini)

/** 잠금을 얻으면 작업을 하고 풉니다. 얻지 못했으면 `false`입니다. */
fun networkLock(name: String, hold: Duration, action: (NetworkLock) -> Unit): CompletableFuture<Boolean> =
    Network.lock(name, hold.toJavaDuration()).thenApply { found ->
        found.ifPresent { lock -> lock.use(action) }
        found.isPresent
    }

/** 모든 서버가 같은 때 불러도 한 서버에서만 실행합니다. */
fun networkOnce(name: String, window: Duration, action: () -> Unit) = Network.once(name, window.toJavaDuration(), action)

// ---- 거래 기록 ----
/** 함께 일어난 일을 한 묶음으로 기록합니다. */
fun <T> ledger(reason: String, first: Player? = null, second: Player? = null, action: () -> T): T = Ledger.group(reason, first, second, action)

/** 얻거나 잃은 아이템을 기록합니다. */
fun Player.recordItem(item: ItemStack, amount: Int = item.amount, reason: String) = Ledger.item(this, item, amount, reason)

/** 거래 기록을 찾습니다. 예: `player.ledger { key("gold").last(1.hours) }` */
fun Player.ledger(filter: LedgerQuery.() -> Unit = {}): CompletableFuture<List<LedgerEntry>> = Ledger.find().player(uniqueId).apply(filter).list()

/** 최근의 기록만 찾습니다. */
fun LedgerQuery.last(time: Duration): LedgerQuery = last(time.toJavaDuration())

// ---- 성능 ----
/** 걸린 시간을 재고 결과를 돌려줍니다. `/snowlib perf`에서 보입니다. */
inline fun <T> Plugin.timed(name: String, action: () -> T): T = Perf.span(this, name).use { action() }

// ---- 연동 ----
/** 이 자리의 블록을 바꿀 수 있는지 확인합니다. WorldGuard와 등록한 땅 플러그인을 모두 봅니다. */
fun Player.canBuild(at: Location): Boolean = Protection.canBuild(this, at)

/** 이 플레이어를 때릴 수 있는 자리인지 확인합니다. */
fun Player.canAttack(other: Player): Boolean = Protection.canAttack(this, other)

/** Bedrock Edition으로 접속했는지 확인합니다. */
val Player.isBedrock: Boolean get() = Bedrock.`is`(this)
