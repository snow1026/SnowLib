package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.ai.MobBrain
import io.github.lumpq.snowlib.combat.BossFight
import io.github.lumpq.snowlib.combat.Combat
import io.github.lumpq.snowlib.combat.Control
import io.github.lumpq.snowlib.combat.Modifier
import io.github.lumpq.snowlib.combat.Telegraph
import io.github.lumpq.snowlib.combat.Waves
import io.github.lumpq.snowlib.combat.Zone
import io.github.lumpq.snowlib.flow.Limiter
import io.github.lumpq.snowlib.flow.StateMachine
import io.github.lumpq.snowlib.fx.Prop
import io.github.lumpq.snowlib.scheduler.SnowSequence
import io.github.lumpq.snowlib.system.Ability
import io.github.lumpq.snowlib.system.CustomEnchant
import io.github.lumpq.snowlib.system.Effect
import io.github.lumpq.snowlib.system.Pet
import io.github.lumpq.snowlib.system.Status
import io.github.lumpq.snowlib.trade.Shop
import io.github.lumpq.snowlib.util.Cooldowns
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import kotlin.time.Duration
import kotlin.time.toJavaDuration
import kotlin.time.toKotlinDuration

// Java API가 받는 시간을 5.seconds처럼 적을 수 있게 하는 확장입니다.

/** 대기시간을 정합니다. */
fun Ability.Builder.cooldown(time: Duration): Ability.Builder = cooldown(time.toJavaDuration())

/** 시전 시간을 정합니다. */
fun Ability.Builder.castTime(time: Duration, vararg interrupt: Ability.Interrupt): Ability.Builder = castTime(time.toJavaDuration(), *interrupt)

/** 지속 시간을 정합니다. */
fun Status.Builder.duration(time: Duration): Status.Builder = duration(time.toJavaDuration())

/** 걸려 있는 동안 되풀이할 효과를 정합니다. */
fun Status.Builder.onTick(every: Duration, vararg effects: Effect): Status.Builder = onTick(every.toJavaDuration(), *effects)

/** 다시 발동할 때까지의 시간을 정합니다. */
fun CustomEnchant.Builder.cooldown(time: Duration): CustomEnchant.Builder = cooldown(time.toJavaDuration())

/** 주인이 싸우는 상대를 공격하게 합니다. */
fun Pet.Builder.attack(damage: Any, every: Duration): Pet.Builder = attack(damage, every.toJavaDuration())

/** 행동을 빼앗습니다. */
fun LivingEntity.control(control: Control, time: Duration, source: LivingEntity? = null): Boolean = Combat.control(this, control, time.toJavaDuration(), source)

/** 피해를 대신 받는 보호막을 줍니다. */
fun LivingEntity.shield(amount: Double, time: Duration) = Combat.shield(this, amount, time.toJavaDuration())

/** 주고받는 피해 같은 수치를 잠시 바꿉니다. */
fun LivingEntity.modify(modifier: Modifier, percent: Double, time: Duration) = Combat.modify(this, modifier, percent, time.toJavaDuration())

/** 잠시 무적으로 만듭니다. */
fun LivingEntity.protect(time: Duration) = Combat.protect(this, time.toJavaDuration())

/** 상태를 겁니다. */
fun Status.apply(target: LivingEntity, time: Duration, stacks: Int = 1, source: LivingEntity? = null): Boolean = apply(target, source, time.toJavaDuration(), stacks)

/** 공격이 떨어질 때까지의 시간을 정합니다. */
fun Telegraph.delay(time: Duration): Telegraph = delay(time.toJavaDuration())

/** 지속 시간을 정합니다. */
fun Zone.time(time: Duration): Zone = time(time.toJavaDuration())

/** [Zone.onTick]의 간격을 정합니다. */
fun Zone.every(time: Duration): Zone = every(time.toJavaDuration())

/** 웨이브 사이의 쉬는 시간을 정합니다. */
fun Waves.rest(time: Duration): Waves = rest(time.toJavaDuration())

/** 보스의 패턴을 더합니다. */
fun BossFight.pattern(name: String, weight: Double, cooldown: Duration, action: (BossFight) -> Unit): BossFight = pattern(name, weight, cooldown.toJavaDuration()) { action(it) }

/** 정한 시간이 지나면 한 번 실행합니다. */
fun BossFight.enrage(after: Duration, action: (BossFight) -> Unit): BossFight = enrage(after.toJavaDuration()) { action(it) }

/** 근접 공격의 피해와 간격을 정합니다. */
fun MobBrain.Builder.attack(damage: Double, every: Duration): MobBrain.Builder = attack(damage, every.toJavaDuration())

/** 순찰하는 빠르기와 쉬는 시간을 정합니다. */
fun MobBrain.Builder.walk(speed: Double, rest: Duration): MobBrain.Builder = walk(speed, rest.toJavaDuration())

/** 보이지 않는 대상을 기억하는 시간을 정합니다. */
fun MobBrain.Builder.remember(time: Duration): MobBrain.Builder = remember(time.toJavaDuration())

/** 시간이 지나면 다음 상태로 넘어갑니다. */
fun <S> StateMachine.State<S>.after(time: Duration, next: S): StateMachine.State<S> = after(time.toJavaDuration(), next)

/** 쉬었다가 다음으로 넘어갑니다. */
fun SnowSequence.delay(time: Duration): SnowSequence = delay(time.toJavaDuration())

/** 크기를 천천히 바꿉니다. */
fun Prop.scale(size: Double, time: Duration): Prop = scale(size, time.toJavaDuration())

/** 시간이 지나면 사라지게 합니다. */
fun Prop.expire(time: Duration): Prop = expire(time.toJavaDuration())

/** 한 사람이 살 수 있는 횟수를 정합니다. */
fun Shop.limit(item: String, count: Int, per: Duration?): Shop = limit(item, count, per?.toJavaDuration())

/** 모두가 함께 쓰는 재고를 정합니다. */
fun Shop.stock(item: String, count: Int, refill: Duration?): Shop = stock(item, count, refill?.toJavaDuration())

/** 잦은 호출을 [time]마다 한 번으로 줄이는 도구를 만듭니다. */
fun Plugin.limiter(time: Duration): Limiter = Limiter.of(this, time.toJavaDuration())

/**
 * 쓸 수 있으면 대기시간을 시작합니다. 아니면 남은 시간을 [waiting]에 전달합니다.
 *
 * ```kotlin
 * if (!heal.use(player, 30.seconds) { player.sendMini("<red>$it 남았습니다") }) return
 * ```
 */
fun Cooldowns.use(player: Player, time: Duration, waiting: (Duration) -> Unit = {}): Boolean = use(player, time.toJavaDuration()) { waiting(it.toKotlinDuration()) }
