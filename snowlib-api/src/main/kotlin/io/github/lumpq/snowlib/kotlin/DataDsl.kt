package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.data.DataMap
import io.github.lumpq.snowlib.data.PlayerData
import io.github.lumpq.snowlib.data.SnowDatabase
import io.github.lumpq.snowlib.config.SnowConfig
import io.github.lumpq.snowlib.registry.CustomRegistry
import io.github.lumpq.snowlib.registry.SnowRegistry
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import kotlin.properties.ReadOnlyProperty

/**
 * 플레이어마다 저장되는 값을 만듭니다.
 *
 * ```kotlin
 * data class Home(var world: String = "", var x: Double = 0.0)
 * val homes = playerData("homes") { Home() }
 * homes[player].x = 10.0
 * ```
 */
inline fun <reified T : Any> Plugin.playerData(name: String, noinline block: PlayerData.Builder<T>.() -> Unit = {}, noinline default: () -> T): PlayerData<T> =
    PlayerData.builder(this, name, T::class.java, default).apply(block).build()

/** 값을 새 것으로 바꿉니다. */
operator fun <T> PlayerData<T>.set(player: Player, value: T) { update(player) { value } }

/** 이름으로 찾는 저장되는 값의 모음을 만듭니다. */
inline fun <reified T : Any> Plugin.dataMap(name: String): DataMap<T> = DataMap.of(this, name, T::class.javaObjectType)

/** 값을 찾습니다. 없으면 `null`입니다. */
fun <T : Any> DataMap<T>.find(key: String): T? = get(key).orElse(null)

/** 값을 넣고 저장합니다. */
operator fun <T : Any> DataMap<T>.set(key: String, value: T) = put(key, value)

/** 플러그인 폴더의 SQLite 저장소를 엽니다. */
fun Plugin.database(file: String = "data.db"): SnowDatabase = SnowDatabase.sqlite(this, file)

/** 여러 플러그인이 함께 쓰는 등록소를 만들거나 가져옵니다. */
inline fun <reified T : Any> registry(id: String, noinline key: (T) -> String): CustomRegistry<T> = SnowRegistry.custom(id, T::class.java, key)

/**
 * 설정의 한 부분을 record로 읽습니다. 다시 읽으면 새 값이 됩니다.
 *
 * ```kotlin
 * @JvmRecord data class Arena(val maxPlayers: Int, val time: java.time.Duration)
 * val arena by config.section("arena", Arena(8, java.time.Duration.ofMinutes(5)))
 * ```
 */
fun <R : Record> SnowConfig.section(path: String, default: R): ReadOnlyProperty<Any?, R> {
    var value = record(path, default)
    onReload { value = record(path, default) }
    return ReadOnlyProperty { _, _ -> value }
}
