package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.command.GameArguments

/** 아이템으로 사용할 수 있는 재료 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.item(name: String) = arg(GameArguments.item(name))
/** 블록 재료 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.blockType(name: String) = arg(GameArguments.blockType(name))
/** Bukkit registry 기반 인챈트 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.enchantment(name: String) = arg(GameArguments.enchantment(name))
/** Bukkit registry 기반 포션 효과 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.effect(name: String) = arg(GameArguments.effect(name))
/** Bukkit registry 기반 엔티티 타입 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.entityType(name: String) = arg(GameArguments.entityType(name))
/** Bukkit registry 기반 소리 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.sound(name: String) = arg(GameArguments.sound(name))
/** Bukkit registry 기반 바이옴 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.biome(name: String) = arg(GameArguments.biome(name))
/** Bukkit registry 기반 attribute 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.attribute(name: String) = arg(GameArguments.attribute(name))
/** 게임 모드 enum 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.gameMode(name: String) = arg(GameArguments.gameMode(name))
/** Bukkit item parser 형식의 아이템 스택 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.itemStack(name: String) = arg(GameArguments.itemStack(name))
/** Bukkit block data 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.blockData(name: String) = arg(GameArguments.blockData(name))
/** 오프라인 플레이어 인자를 추가합니다. */
@Suppress("unused")
fun CommandDsl.offlinePlayer(name: String) = arg(GameArguments.offlinePlayer(name))
