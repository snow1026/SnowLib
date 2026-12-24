package io.github.lumpq.snowlib.core.version.inventory;

import org.bukkit.entity.Player;

public final class NoopInventoryBridge implements InventoryBridge {
    @Override
    public boolean updateTitle(Player player, String componentJson) {
        return false;
    }
}
