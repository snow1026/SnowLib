package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.ai.Behavior
import io.github.lumpq.snowlib.ai.Mind
import io.github.lumpq.snowlib.ai.MobBrain
import io.github.lumpq.snowlib.ai.Mount
import io.github.lumpq.snowlib.combat.BossFight
import io.github.lumpq.snowlib.combat.KeyCombo
import io.github.lumpq.snowlib.combat.Telegraph
import io.github.lumpq.snowlib.combat.Threat
import io.github.lumpq.snowlib.combat.Combat
import io.github.lumpq.snowlib.combat.Waves
import io.github.lumpq.snowlib.combat.Zone
import io.github.lumpq.snowlib.scheduler.SnowTask
import io.github.lumpq.snowlib.system.Effect
import io.github.lumpq.snowlib.system.EffectContext
import org.bukkit.Location
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/** 람다로 직접 만드는 효과입니다. `onHit(Effects.damage(8.0), effect { ... })`처럼 다른 효과와 섞을 수 있습니다. */
fun effect(block: EffectContext.() -> Unit): Effect = Effect { it.block() }

/** 이 자리에 생기는 범위를 설정하고 바로 시작합니다. */
fun LivingEntity.zone(plugin: Plugin, at: Location, block: Zone.() -> Unit): Zone = Zone.at(this, at).apply(block).start(plugin)

/** 예고 공격을 설정하고 바로 시작합니다. */
fun Telegraph.launch(plugin: Plugin, block: Telegraph.() -> Unit): SnowTask = apply(block).start(plugin)

/** 이 엔티티의 보스전을 설정하고 바로 시작합니다. */
fun Plugin.bossFight(boss: LivingEntity, block: BossFight.() -> Unit): BossFight = BossFight.of(this, boss).apply(block).start()

/** 웨이브를 설정하고 바로 시작합니다. */
fun Plugin.waves(count: Int, block: Waves.() -> Unit): Waves = Waves.of(this, count).apply(block).start()

/** 클릭 조합을 설정하고 바로 켭니다. */
fun Plugin.keyCombo(block: KeyCombo.() -> Unit): KeyCombo = KeyCombo.of(this).apply(block).enable()

/** 몹의 적대감 표입니다. */
val Mob.threat: Threat get() = Combat.threat(this)

/**
 * 몹에 행동 규칙을 넣습니다.
 *
 * ```kotlin
 * zombie.brain(plugin) {
 *     patrol(8.0).detect(16.0).chase(1.2)
 *     attack(5.0, 1.seconds)
 *     on("chase") { mob().world.playSound(mob().location, Sound.ENTITY_PILLAGER_AMBIENT, 1f, 1f) }
 * }
 * ```
 */
fun Mob.brain(plugin: Plugin, block: MobBrain.Builder.() -> Unit): Mind = MobBrain.builder().apply(block).apply(plugin, this)

/** 지금 들어 있는 생각; [brain]을 넣지 않았으면 `null` */
val Mob.mind: Mind? get() = Mind.of(this)

/** 상태가 시작될 때 할 일을 더합니다. */
fun MobBrain.Builder.on(state: String, block: Mind.() -> Unit): MobBrain.Builder = onEnter(state) { it.block() }

/** 직접 만든 행동을 더합니다. */
fun MobBrain.Builder.behavior(name: String, priority: Int, wants: Mind.() -> Boolean, tick: Mind.() -> Unit): MobBrain.Builder =
    behavior(Behavior.of(name, priority, { it.wants() }, { it.tick() }))

/** 탈것으로 만들어 [rider]를 태웁니다. 태우지 못하면 `false`를 반환합니다. */
fun LivingEntity.mount(plugin: Plugin, rider: Player, block: Mount.() -> Unit = {}): Boolean = Mount.of(plugin, this).apply(block).ride(rider)
