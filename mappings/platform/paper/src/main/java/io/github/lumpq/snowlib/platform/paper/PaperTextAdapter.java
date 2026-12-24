package io.github.lumpq.snowlib.platform.paper;

import io.github.lumpq.snowlib.core.platform.TextAdapter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.Duration;
import java.util.List;

final class PaperTextAdapter implements TextAdapter {
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    @Override
    public void send(CommandSender sender, String mini) {
        sender.sendMessage(parse(mini));
    }

    @Override
    public void actionBar(Player player, String mini) {
        player.sendActionBar(parse(mini));
    }

    @Override
    public void title(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        player.showTitle(Title.title(parse(title), parse(subtitle), Title.Times.times(ticks(fadeIn), ticks(stay), ticks(fadeOut))));
    }

    @Override
    public String legacy(String mini) {
        return LegacyComponentSerializer.legacySection().serialize(parse(mini));
    }

    @Override
    public String plain(String mini) {
        return PlainTextComponentSerializer.plainText().serialize(parse(mini));
    }

    @Override
    public void displayName(ItemMeta meta, String mini) {
        meta.displayName(noItalic(parse(mini)));
    }

    @Override
    public void lore(ItemMeta meta, List<String> mini) {
        meta.lore(mini.stream().map(line -> noItalic(parse(line))).toList());
    }

    @Override
    public void itemName(ItemMeta meta, String mini) {
        meta.itemName(parse(mini));
    }

    @Override
    public Inventory inventory(InventoryHolder holder, int size, String mini) {
        return Bukkit.createInventory(holder, size, parse(mini));
    }

    @Override
    public Inventory inventory(InventoryHolder holder, InventoryType type, String mini) {
        return Bukkit.createInventory(holder, type, parse(mini));
    }

    @Override
    public String json(String mini) {
        return GsonComponentSerializer.gson().serialize(parse(mini));
    }

    private static Component parse(String mini) {
        return MINI.deserialize(mini);
    }

    private static Component noItalic(Component component) {
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static Duration ticks(int ticks) {
        return Duration.ofMillis(ticks * 50L);
    }
}
