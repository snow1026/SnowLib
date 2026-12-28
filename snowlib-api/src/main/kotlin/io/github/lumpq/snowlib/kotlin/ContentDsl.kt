package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.content.CustomItem
import io.github.lumpq.snowlib.content.CustomItemUseEvent
import io.github.lumpq.snowlib.content.CustomMob
import io.github.lumpq.snowlib.content.CustomRecipe
import io.github.lumpq.snowlib.content.Dialogue
import io.github.lumpq.snowlib.content.Furniture
import io.github.lumpq.snowlib.content.ItemTrigger
import io.github.lumpq.snowlib.content.LootTable
import io.github.lumpq.snowlib.content.Npc
import io.github.lumpq.snowlib.content.Region
import io.github.lumpq.snowlib.cutscene.Cutscene
import io.github.lumpq.snowlib.display.Hologram
import io.github.lumpq.snowlib.display.Hud
import io.github.lumpq.snowlib.item.SnowItem
import io.github.lumpq.snowlib.system.CustomEnchant
import io.github.lumpq.snowlib.system.ItemData
import io.github.lumpq.snowlib.world.Box
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.entity.Entity
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

/** 커스텀 아이템을 정의하고 등록합니다. */
fun Plugin.customItem(name: String, block: CustomItem.Builder.() -> Unit): CustomItem = CustomItem.builder(this, name).apply(block).build()

/** 아이템의 겉모습을 정합니다. */
fun CustomItem.Builder.item(material: Material, block: SnowItem.() -> Unit = {}): CustomItem.Builder = item(SnowItem.of(material).also(block))

/** 우클릭했을 때 할 일을 정합니다. */
fun CustomItem.Builder.onRightClick(block: (CustomItemUseEvent) -> Unit): CustomItem.Builder = on(ItemTrigger.RIGHT_CLICK) { block(it) }

/** 때렸을 때 할 일을 정합니다. */
fun CustomItem.Builder.onHit(block: (CustomItemUseEvent) -> Unit): CustomItem.Builder = on(ItemTrigger.HIT) { block(it) }

/** 제작법을 정의하고 등록합니다. */
fun Plugin.recipe(name: String, type: CustomRecipe.Type = CustomRecipe.Type.SHAPED, block: CustomRecipe.Builder.() -> Unit): CustomRecipe =
    CustomRecipe.of(this, name, type).apply(block).register()

/** 커스텀 몹을 정의하고 등록합니다. [type]은 바탕이 되는 바닐라 몹입니다. */
fun Plugin.customMob(name: String, type: String, block: CustomMob.Builder.() -> Unit): CustomMob = CustomMob.builder(this, name, type).apply(block).register()

/** 드롭 테이블을 정의하고 등록합니다. */
fun Plugin.lootTable(name: String, block: LootTable.Builder.() -> Unit): LootTable = LootTable.builder(this, name).apply(block).register()

/** 구역을 정의하고 등록합니다. */
fun Plugin.region(name: String, box: Box, block: Region.Builder.() -> Unit = {}): Region = Region.builder(this, name, box).apply(block).register()

/** NPC를 정의하고 세웁니다. */
fun Plugin.npc(name: String, at: Location, block: Npc.Builder.() -> Unit): Npc = Npc.builder(this, name, at).apply(block).register()

/**
 * 대화를 정의하고 등록합니다.
 *
 * ```kotlin
 * dialogue("smith") {
 *     speaker("<gold>대장장이")
 *     page("hello") { it.text("무엇을 만들까?").choice("검", "sword").choice("다음에", null) }
 *     page("sword") { it.text("여기 있네").run("give iron_sword") }
 * }
 * ```
 */
fun Plugin.dialogue(name: String, block: Dialogue.Builder.() -> Unit): Dialogue = Dialogue.builder(this, name).apply(block).register()

/** 가구를 정의하고 등록합니다. */
fun Plugin.furniture(name: String, block: Furniture.Builder.() -> Unit): Furniture = Furniture.builder(this, name).apply(block).build()

/** 홀로그램을 만듭니다. */
fun Plugin.hologram(name: String, at: Location, block: Hologram.Builder.() -> Unit): Hologram = Hologram.builder(this, name, at).apply(block).build()

/** HUD를 정의하고 등록합니다. */
fun Plugin.hud(name: String, type: Hud.Type, block: Hud.Builder.() -> Unit): Hud = Hud.builder(this, name, type).apply(block).build()

/** 컷신을 정의하고 등록합니다. */
fun Plugin.cutscene(name: String, block: Cutscene.Builder.() -> Unit): Cutscene = Cutscene.builder(this, name).apply(block).build()

/** 어떤 커스텀 아이템인지; 아니면 `null` */
val ItemStack.customItem: CustomItem? get() = CustomItem.of(this)

/** 강화 단계, 옵션, 보석처럼 이 아이템만의 값; 커스텀 아이템이 아니면 `null` */
val ItemStack.data: ItemData? get() = ItemData.of(this)

/** 붙어 있는 커스텀 인챈트와 레벨 */
val ItemStack.customEnchants: Map<CustomEnchant, Int> get() = CustomEnchant.of(this)

/** 어떤 커스텀 몹인지; 아니면 `null` */
val Entity.customMob: CustomMob? get() = CustomMob.of(this)

/** 이 위치에 겹쳐 있는 구역 */
val Location.regions: List<Region> get() = Region.at(this)
