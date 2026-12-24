package io.github.lumpq.snowlib.nms.v1_21_r7.inventory;

import io.github.lumpq.snowlib.core.version.inventory.InventoryBridge;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.util.CraftChatMessage;
import org.bukkit.entity.Player;

public final class InventoryTitle implements InventoryBridge {
    @Override
    public boolean updateTitle(Player player, String componentJson) {
        ServerPlayer handle = ((CraftPlayer) player).getHandle();
        AbstractContainerMenu menu = handle.containerMenu;
        if (menu == handle.inventoryMenu) return false; // 열린 창이 없음

        Component title = CraftChatMessage.fromJSON(componentJson);
        handle.connection.send(new ClientboundOpenScreenPacket(menu.containerId, menu.getType(), title));
        menu.sendAllDataToRemote(); // 창을 다시 연 것처럼 보이므로 아이템 내용을 다시 보냄
        return true;
    }
}
