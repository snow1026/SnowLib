package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.config.SnowConfig
import org.bukkit.plugin.Plugin
import kotlin.properties.ReadOnlyProperty

/**
 * 플러그인 소유 YAML 설정을 생성·구성·load한 뒤 반환합니다.
 *
 * @receiver 설정 파일 소유 플러그인
 * @param name data folder 기준 파일명
 * @param block 기본값 및 reload callback 설정 블록
 */
fun Plugin.snowConfig(name: String = "config.yml", block: ConfigDsl.() -> Unit = {}): SnowConfig {
    val config = SnowConfig.of(this, name)
    ConfigDsl(config).block()
    return config.load()
}

/** [Plugin.snowConfig]에서 사용하는 설정 DSL scope입니다. */
@SnowDsl
@Suppress("unused")
class ConfigDsl(
    /** 이 DSL이 설정하는 설정 객체입니다. */
    val config: SnowConfig,
) {
    /** 기본값과 선택적 YAML 주석을 추가합니다. */
    fun default(path: String, value: Any, vararg comments: String) {
        config.defaults(path, value, *comments)
    }

    /** reload가 성공한 뒤 실행할 callback을 추가합니다. */
    fun onReload(block: () -> Unit) {
        config.onReload(block)
    }
}

/**
 * 접근할 때마다 현재 설정 값을 읽는 읽기 전용 property delegate를 만듭니다.
 * 따라서 delegate를 다시 만들지 않아도 config reload 결과가 반영됩니다.
 *
 * ```kotlin
 * val config = snowConfig { default("shop.enabled", true) }
 * val shopEnabled by config.value("shop.enabled", true)
 * ```
 *
 * @param path YAML 경로
 * @param default 경로가 없거나 타입 변환에 실패할 때 반환할 값
 */
inline fun <reified T : Any> SnowConfig.value(path: String, default: T): ReadOnlyProperty<Any?, T> {
    val type = T::class.javaObjectType
    return ReadOnlyProperty { _, _ -> read(path, type, default) }
}
