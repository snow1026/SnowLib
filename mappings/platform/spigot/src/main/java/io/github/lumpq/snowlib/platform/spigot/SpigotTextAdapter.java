package io.github.lumpq.snowlib.platform.spigot;

import io.github.lumpq.snowlib.core.platform.TextAdapter;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.chat.ComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

final class SpigotTextAdapter implements TextAdapter {
    @Override
    public void send(CommandSender sender, String mini) {
        sender.sendMessage(legacy(mini));
    }

    @Override
    public void actionBar(Player player, String mini) {
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacy(legacy(mini)));
    }

    @Override
    public void title(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        player.sendTitle(legacy(title), legacy(subtitle), fadeIn, stay, fadeOut);
    }

    @Override
    public String legacy(String mini) {
        return MiniMessageLegacy.convert(mini);
    }

    @Override
    public String plain(String mini) {
        return ChatColor.stripColor(legacy(mini));
    }

    // §r로 시작해 기울임을 끔
    @Override
    public void displayName(ItemMeta meta, String mini) {
        meta.setDisplayName("§r" + legacy(mini));
    }

    @Override
    public void lore(ItemMeta meta, List<String> mini) {
        meta.setLore(mini.stream().map(line -> "§r" + legacy(line)).toList());
    }

    @Override
    public void itemName(ItemMeta meta, String mini) {
        meta.setItemName(legacy(mini));
    }

    @Override
    public Inventory inventory(InventoryHolder holder, int size, String mini) {
        return Bukkit.createInventory(holder, size, legacy(mini));
    }

    @Override
    public Inventory inventory(InventoryHolder holder, InventoryType type, String mini) {
        return Bukkit.createInventory(holder, type, legacy(mini));
    }

    @Override
    public String json(String mini) {
        return ComponentSerializer.toString(TextComponent.fromLegacy(legacy(mini)));
    }
}
