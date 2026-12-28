package io.github.lumpq.snowlib.kotlin

import org.bukkit.plugin.Plugin
import io.github.lumpq.snowlib.system.Ability
import io.github.lumpq.snowlib.system.Currency
import io.github.lumpq.snowlib.system.CustomEnchant
import io.github.lumpq.snowlib.system.DamageType
import io.github.lumpq.snowlib.system.EquipSlot
import io.github.lumpq.snowlib.system.Gauge
import io.github.lumpq.snowlib.system.GroupType
import io.github.lumpq.snowlib.system.InstanceType
import io.github.lumpq.snowlib.system.ItemSet
import io.github.lumpq.snowlib.system.Leaderboard
import io.github.lumpq.snowlib.system.Objective
import io.github.lumpq.snowlib.system.Pet
import io.github.lumpq.snowlib.system.Profile
import io.github.lumpq.snowlib.system.Stat
import io.github.lumpq.snowlib.system.Status
import io.github.lumpq.snowlib.system.Track
import io.github.lumpq.snowlib.system.UnlockTree

/** 능력치를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.stat(name: String, block: Stat.Builder.() -> Unit): Stat = Stat.builder(this, name).apply(block).register()

/** 게이지를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.gauge(name: String, block: Gauge.Builder.() -> Unit): Gauge = Gauge.builder(this, name).apply(block).register()

/** 피해 종류를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.damageType(name: String, block: DamageType.Builder.() -> Unit): DamageType = DamageType.builder(this, name).apply(block).register()

/** 상태를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.status(name: String, block: Status.Builder.() -> Unit): Status = Status.builder(this, name).apply(block).register()

/** 기술을 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.ability(name: String, block: Ability.Builder.() -> Unit): Ability = Ability.builder(this, name).apply(block).register()

/** 경험치 트랙을 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.track(name: String, block: Track.Builder.() -> Unit): Track = Track.builder(this, name).apply(block).register()

/** 재화를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.currency(name: String, block: Currency.Builder.() -> Unit): Currency = Currency.builder(this, name).apply(block).register()

/** 목표를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.objective(name: String, block: Objective.Builder.() -> Unit): Objective = Objective.builder(this, name).apply(block).register()

/** 프로필을 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.profile(name: String, block: Profile.Builder.() -> Unit): Profile = Profile.builder(this, name).apply(block).register()

/** 장비 칸을 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.equipSlot(name: String, block: EquipSlot.Builder.() -> Unit): EquipSlot = EquipSlot.builder(this, name).apply(block).register()

/** 장비 세트를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.itemSet(name: String, block: ItemSet.Builder.() -> Unit): ItemSet = ItemSet.builder(this, name).apply(block).register()

/** 그룹의 종류를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.groupType(name: String, block: GroupType.Builder.() -> Unit): GroupType = GroupType.builder(this, name).apply(block).register()

/** 인스턴스의 종류를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.instanceType(name: String, block: InstanceType.Builder.() -> Unit): InstanceType = InstanceType.builder(this, name).apply(block).register()

/** 순위표를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.leaderboard(name: String, block: Leaderboard.Builder.() -> Unit): Leaderboard = Leaderboard.builder(this, name).apply(block).register()

/** 해금 묶음을 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.unlockTree(name: String, block: UnlockTree.Builder.() -> Unit): UnlockTree = UnlockTree.builder(this, name).apply(block).register()

/** 인챈트를 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.enchant(name: String, block: CustomEnchant.Builder.() -> Unit): CustomEnchant = CustomEnchant.builder(this, name).apply(block).register()

/** 펫을 정의하고 등록합니다. ID는 `플러그인이름:[name]`이 됩니다. */
fun Plugin.pet(name: String, block: Pet.Builder.() -> Unit): Pet = Pet.builder(this, name).apply(block).register()
