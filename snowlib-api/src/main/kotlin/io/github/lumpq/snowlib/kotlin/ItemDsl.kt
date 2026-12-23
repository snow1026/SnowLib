package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.gui.SnowGui
import io.github.lumpq.snowlib.item.SnowItem
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

/** 재료 기반 builder에 [block]을 적용해 아이템 스택을 생성합니다. */
fun item(material: Material, block: SnowItem.() -> Unit = {}): ItemStack = SnowItem.of(material).also(block).build()

/** 아이템 스택을 만들지 않고 구성된 item builder를 반환합니다. */
@Suppress("unused")
fun snowItem(material: Material, block: SnowItem.() -> Unit = {}): SnowItem = SnowItem.of(material).also(block)

/** 원본을 변경하지 않고 이 스택의 복사본을 편집해 반환합니다. */
@Suppress("unused")
fun ItemStack.edit(block: SnowItem.() -> Unit): ItemStack = SnowItem.of(this).also(block).build()

/** 플러그인 소유 GUI를 생성·구성합니다. registry에는 등록하지 않습니다. */
fun Plugin.gui(title: String, block: SnowGui.() -> Unit): SnowGui = SnowGui.of(this, title).also(block)
