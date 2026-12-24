package io.github.lumpq.snowlib.core.platform;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** 모든 입력은 치환이 끝난 MiniMessage 문자열 */
public interface TextAdapter {
    void send(CommandSender sender, String mini);

    void actionBar(Player player, String mini);

    void title(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut);

    String legacy(String mini);

    String plain(String mini);

    void displayName(ItemMeta meta, String mini);

    void itemName(ItemMeta meta, String mini);

    void lore(ItemMeta meta, List<String> mini);

    Inventory inventory(InventoryHolder holder, int size, String mini);

    Inventory inventory(InventoryHolder holder, InventoryType type, String mini);

    String json(String mini);
}
