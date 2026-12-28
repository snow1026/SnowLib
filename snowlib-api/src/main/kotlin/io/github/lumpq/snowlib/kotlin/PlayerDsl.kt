package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.gui.GuiClick
import io.github.lumpq.snowlib.gui.SnowGui
import io.github.lumpq.snowlib.input.FormResult
import io.github.lumpq.snowlib.input.SnowForm
import io.github.lumpq.snowlib.input.SnowInput
import io.github.lumpq.snowlib.item.SnowItem
import io.github.lumpq.snowlib.player.Items
import io.github.lumpq.snowlib.system.Pet
import io.github.lumpq.snowlib.text.SnowLang
import io.github.lumpq.snowlib.trade.Mailbox
import io.github.lumpq.snowlib.trade.Price
import io.github.lumpq.snowlib.trade.Shop
import org.bukkit.Material
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

/** 한 줄을 입력받습니다. 취소하면 [block]에 `null`을 전달합니다. 기다리는 코드로 적으려면 [launch]를 쓰세요. */
fun Player.ask(plugin: Plugin, prompt: String, setup: SnowInput.() -> Unit = {}, block: (String?) -> Unit) {
    SnowInput.of(plugin, prompt).apply(setup).ask(this).thenAccept { block(it.orElse(null)) }
}

/** 여러 값을 한 화면에서 입력받습니다. 취소하면 부르지 않습니다. */
fun Player.form(plugin: Plugin, title: String, setup: SnowForm.() -> Unit, block: (FormResult) -> Unit) {
    SnowForm.of(plugin, title).apply(setup).open(this).thenAccept { it.ifPresent(block) }
}

/** 버튼을 놓습니다. */
fun SnowGui.button(slot: Int, material: Material, name: String, vararg lore: String, click: GuiClick.() -> Unit): SnowGui =
    set(slot, SnowItem.of(material).name(name).lore(*lore).hideAll()) { it.click() }

/** 볼 때마다 새로 만드는 버튼을 놓습니다. */
fun SnowGui.button(slot: Int, item: (Player) -> SnowItem?, click: GuiClick.() -> Unit): SnowGui = dynamic(slot, item) { it.click() }

/** 상점을 만듭니다. */
fun Plugin.shop(title: String, block: Shop.() -> Unit): Shop = Shop.of(this, title).apply(block)

/** 우편함을 만듭니다. */
fun Plugin.mailbox(name: String): Mailbox = Mailbox.of(this, database(), name)

/** 두 값을 모두 치르게 합니다: `Price.currency("gold", 100.0) + Price.item("diamond", 1)` */
operator fun Price.plus(other: Price): Price = Price.all(this, other)

/** 번역 파일을 읽습니다. */
fun Plugin.language(standard: String, vararg more: String): SnowLang = SnowLang.load(this, standard, *more)

/** 받는 사람의 언어로 보냅니다: `player.tell(lang, "shop.bought", "count" to 3)` */
fun CommandSender.tell(lang: SnowLang, key: String, vararg values: Pair<String, Any>) = lang.send(this, key, *values.flatMap { listOf(it.first, it.second) }.toTypedArray())

/** 이 플레이어가 보는 언어입니다. `null`을 넣으면 클라이언트 설정을 따릅니다. */
var Player.language: String?
    get() = SnowLang.localeOf(this)
    set(value) = SnowLang.locale(this, value)

/** 가진 펫 */
val Player.pets: List<Pet> get() = Pet.owned(this)

/** 이 ID의 아이템을 가진 수입니다. */
fun Inventory.count(id: String): Int = Items.count(this, Items.`is`(id))

/** 이 ID의 아이템을 뺍니다. 모자라면 아무것도 빼지 않고 `false`를 반환합니다. */
fun Inventory.take(id: String, amount: Int = 1): Boolean = Items.take(this, Items.`is`(id), amount)

/** 아이템을 줍니다. 자리가 없으면 발밑에 떨어집니다. */
fun Player.give(vararg items: ItemStack) = Items.give(this, *items)
