package io.github.lumpq.snowlib.kotlin

import io.github.lumpq.snowlib.world.BlockEdit
import io.github.lumpq.snowlib.world.Blueprint
import io.github.lumpq.snowlib.world.Box
import io.github.lumpq.snowlib.world.PathFinder
import io.github.lumpq.snowlib.world.RoomLayout
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.plugin.Plugin
import org.bukkit.util.Vector
import java.util.concurrent.CompletableFuture

/** 두 위치를 모서리로 하는 범위입니다: `first..second` */
operator fun Location.rangeTo(other: Location): Box = Box.of(this, other)

/** 옮긴 새 위치입니다. 원래 위치는 바뀌지 않습니다. */
operator fun Location.plus(offset: Vector): Location = clone().add(offset)

/** 옮긴 새 위치입니다. 원래 위치는 바뀌지 않습니다. */
operator fun Location.minus(offset: Vector): Location = clone().subtract(offset)

/** 이만큼 옮긴 새 위치입니다. 원래 위치는 바뀌지 않습니다. */
fun Location.moved(x: Double = 0.0, y: Double = 0.0, z: Double = 0.0): Location = clone().add(x, y, z)

operator fun Location.component1(): Double = x
operator fun Location.component2(): Double = y
operator fun Location.component3(): Double = z

/** 범위 안의 모든 블록입니다. 필요할 때 하나씩 읽습니다. */
val Box.blocks: Sequence<Block> get() = sequence {
    for (y in minY..maxY) for (z in minZ..maxZ) for (x in minX..maxX) yield(world.getBlockAt(x, y, z))
}

/** 많은 블록을 나누어 바꿉니다. 결과를 `run()`하면 되돌릴 수 있습니다. */
fun Plugin.editBlocks(block: BlockEdit.() -> Unit): CompletableFuture<BlockEdit> = BlockEdit.of(this).apply(block).run()

/** 가장 작은 모서리가 [corner]에 오게 구조물을 붙입니다. */
fun Blueprint.pasteAt(plugin: Plugin, corner: Location, block: Blueprint.Paste.() -> Unit = {}): CompletableFuture<Blueprint.Placed> = paste(plugin).apply(block).at(corner)

/** 방을 이어 공간을 만듭니다. */
fun Plugin.buildRooms(corner: Location, block: RoomLayout.() -> Unit): CompletableFuture<RoomLayout.Layout> = RoomLayout.of(this).apply(block).build(corner)

/** 걸어서 가는 길을 찾습니다. 없으면 빈 목록입니다. */
fun Location.pathTo(other: Location, block: PathFinder.() -> Unit = {}): List<Location> = PathFinder.create().apply(block).search(this, other)
