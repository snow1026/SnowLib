package io.github.lumpq.snowlib.core.content;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.function.BooleanSupplier;

/** 가구는 블록이 아니므로, 땅을 보호하는 플러그인에게 그 자리를 바꿔도 되는지 블록 이벤트로 물어봄 */
final class Probe {
    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> false);

    private Probe() {}

    /** 지금 호출 중인 블록 이벤트가 여기서 보낸 것인지. 라이브러리의 다른 기능이 반응하지 않게 함 */
    static boolean active() { return ACTIVE.get(); }

    static boolean canPlace(Player player, Block block, Block against, ItemStack item, EquipmentSlot hand) {
        return ask(() -> {
            BlockPlaceEvent event = new BlockPlaceEvent(block, block.getState(), against, item, player, true, hand);
            Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled() && event.canBuild();
        });
    }

    static boolean canBreak(Player player, Block block) {
        return ask(() -> {
            BlockBreakEvent event = new BlockBreakEvent(block, player);
            event.setDropItems(false);
            Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled();
        });
    }

    private static boolean ask(BooleanSupplier question) {
        ACTIVE.set(true);
        try {
            return question.getAsBoolean();
        } finally {
            ACTIVE.set(false);
        }
    }
}
