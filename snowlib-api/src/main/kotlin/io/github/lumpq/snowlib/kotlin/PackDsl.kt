package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.display.Hud
import io.github.lumpq.snowlib.pack.ArmorTexture
import io.github.lumpq.snowlib.pack.BlockTexture
import io.github.lumpq.snowlib.pack.CustomBlock
import io.github.lumpq.snowlib.pack.GuiTexture
import io.github.lumpq.snowlib.pack.HudLayout
import io.github.lumpq.snowlib.pack.ItemTexture
import io.github.lumpq.snowlib.pack.MobTexture
import io.github.lumpq.snowlib.pack.PackSound
import io.github.lumpq.snowlib.pack.ShaderPack
import io.github.lumpq.snowlib.pack.TextureSource
import org.bukkit.entity.Entity
import org.bukkit.plugin.Plugin

/** JAR 안의 텍스처를 가리킵니다. */
fun Plugin.texture(path: String): TextureSource = TextureSource.resource(this, path)

/** 아이템 텍스처를 등록합니다. */
fun Plugin.itemTexture(name: String, block: ItemTexture.Builder.() -> Unit): ItemTexture = ItemTexture.builder(this, name).apply(block).build()

/** 바닐라 블록의 텍스처를 바꿉니다. */
fun Plugin.blockTexture(name: String, block: BlockTexture.Builder.() -> Unit): BlockTexture = BlockTexture.builder(this, name).apply(block).register()

/** 새 블록을 등록합니다. */
fun Plugin.customBlock(name: String, block: CustomBlock.Builder.() -> Unit): CustomBlock = CustomBlock.builder(this, name).apply(block).build()

/** 갑옷의 모습을 등록합니다. */
fun Plugin.armorTexture(name: String, block: ArmorTexture.Builder.() -> Unit): ArmorTexture = ArmorTexture.builder(this, name).apply(block).build()

/** GUI 배경 이미지를 등록합니다. */
fun Plugin.guiTexture(name: String, block: GuiTexture.Builder.() -> Unit): GuiTexture = GuiTexture.builder(this, name).apply(block).build()

/** 몹 모델을 등록합니다. */
fun Plugin.mobTexture(name: String, source: TextureSource): MobTexture = MobTexture.from(this, name, source)

/** 소리를 등록합니다. */
fun Plugin.packSound(name: String, block: PackSound.Builder.() -> Unit): PackSound = PackSound.builder(this, name).apply(block).build()

/** 이미지로 그리는 HUD를 등록합니다. */
fun Plugin.imageHud(name: String, block: HudLayout.Builder.() -> Unit): Hud = HudLayout.builder(this, name).apply(block).register()

/** 셰이더를 등록합니다. */
fun Plugin.shader(name: String, block: ShaderPack.Builder.() -> Unit): ShaderPack = ShaderPack.builder(this, name).apply(block).register()

/** 모델의 움직임을 재생합니다. */
fun Entity.play(animation: String): Boolean = MobTexture.play(this, animation)
