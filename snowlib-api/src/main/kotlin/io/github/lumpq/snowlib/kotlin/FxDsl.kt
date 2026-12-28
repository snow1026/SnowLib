package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.fx.Brush
import io.github.lumpq.snowlib.fx.Easing
import io.github.lumpq.snowlib.fx.Curve
import io.github.lumpq.snowlib.fx.Motion
import io.github.lumpq.snowlib.fx.Prop
import io.github.lumpq.snowlib.fx.Screen
import io.github.lumpq.snowlib.fx.Shape
import io.github.lumpq.snowlib.scheduler.SnowTask
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import kotlin.time.Duration
import kotlin.time.toJavaDuration

/** 파티클로 그리는 붓을 만듭니다. */
fun Particle.brush(block: Brush.() -> Unit = {}): Brush = Brush.of(this).apply(block)

/** 이 자리에 모양을 그립니다: `location.draw(Shape.circle(3.0, 40), Particle.FLAME.brush())` */
fun Location.draw(shape: Shape, brush: Brush) = brush.draw(shape, this)

/** 모양의 크기를 바꿉니다. */
operator fun Shape.times(size: Double): Shape = scale(size)

/** 시간에 걸쳐 차례로 그립니다. */
fun Brush.animate(plugin: Plugin, shape: Shape, at: Location, time: Duration): SnowTask = animate(plugin, shape, at, time.toJavaDuration())

/** 화면을 흔듭니다. */
fun Player.shake(plugin: Plugin, time: Duration): SnowTask = Screen.shake(plugin, this, time.toJavaDuration())

/** 화면 가장자리를 붉게 합니다. */
fun Player.vignette(plugin: Plugin, strength: Double, time: Duration) = Screen.vignette(plugin, this, strength, time.toJavaDuration())

/** 포물선을 그리며 정확한 자리로 뜁니다. */
fun Entity.leap(to: Location, height: Double) = Motion.leap(this, to, height)

/** [from]에서 멀어지게 밀어냅니다. */
fun Entity.push(from: Location, strength: Double, up: Double = 0.35) = Motion.push(this, from, strength, up)

/** 곡선을 따라 움직입니다. */
fun Entity.follow(plugin: Plugin, curve: Curve, time: Duration, easing: Easing = Easing.LINEAR): SnowTask = Motion.along(plugin, this, curve, time.toJavaDuration(), easing)

/** 떠 있는 아이템 소품을 만듭니다. */
fun Plugin.prop(at: Location, item: ItemStack, block: Prop.() -> Unit = {}): Prop = Prop.item(this, at, item).apply(block)
