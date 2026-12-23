package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.registry.SnowRegistry
import io.github.lumpq.snowlib.text.SnowText
import org.bukkit.command.CommandSender
import org.bukkit.plugin.Plugin

/** 현재 MiniMessage 문자열을 [SnowText] 템플릿으로 만듭니다. */
fun String.mini(): SnowText = SnowText.of(this)

/** 불변 텍스트 builder에 escape된 변수를 여러 개 추가합니다. */
fun SnowText.vars(vararg pairs: Pair<String, Any?>): SnowText =
    pairs.fold(this) { text, (key, value) -> text.with(key, value) }

/** command sender를 placeholder context로 사용해 이 텍스트를 전송합니다. */
@Suppress("unused")
fun CommandSender.send(text: SnowText) = text.send(this)

/** 텍스트를 만들고 key/value 변수를 escape해 적용한 뒤 sender에게 전송합니다. */
@Suppress("unused")
fun CommandSender.sendMini(text: String, vararg pairs: Pair<String, Any?>) =
    text.mini().vars(*pairs).send(this)

/** 이 플러그인 소유의 일반 텍스트 placeholder를 등록합니다. */
@Suppress("unused")
fun Plugin.placeholder(key: String, block: (CommandSender?, List<String>) -> String?) {
    SnowRegistry.registerPlaceholder(this, key) { sender, args -> block(sender, args) }
}
