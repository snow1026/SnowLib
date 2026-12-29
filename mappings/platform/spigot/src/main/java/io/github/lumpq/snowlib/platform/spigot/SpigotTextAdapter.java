package io.github.lumpq.snowlib.platform.spigot;

import io.github.lumpq.snowlib.core.platform.TextAdapter;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.chat.ComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Team;

import java.util.List;
import java.util.Objects;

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
    public void addLore(ItemMeta meta, List<String> mini) {
        List<String> next = new java.util.ArrayList<>(meta.hasLore() ? java.util.Objects.requireNonNull(meta.getLore()) : List.of());
        mini.forEach(line -> next.add("§r" + legacy(line)));
        meta.setLore(next);
    }

    @Override
    public void replaceLore(ItemMeta meta, int count, List<String> mini) {
        List<String> old = meta.hasLore() ? java.util.Objects.requireNonNull(meta.getLore()) : List.of();
        List<String> next = new java.util.ArrayList<>(mini.stream().map(line -> "§r" + legacy(line)).toList());
        next.addAll(old.subList(Math.min(count, old.size()), old.size()));
        meta.setLore(next.isEmpty() ? null : next);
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

    @Override
    public void customName(Entity entity, String mini) { entity.setCustomName(legacy(mini)); }

    @Override
    public void display(TextDisplay display, String mini) { display.setText(legacy(mini)); }

    @Override
    public Bar bossBar(Player player) {
        BossBar bar = Bukkit.createBossBar("", BarColor.WHITE, BarStyle.SOLID);
        return new Bar() {
            @Override
            public void update(String mini, float progress, BarColor color, BarStyle style) {
                bar.setTitle(legacy(mini));
                bar.setProgress(progress);
                bar.setColor(color);
                bar.setStyle(style);
                bar.addPlayer(player); // 이미 보이면 아무 일도 하지 않음
            }

            @Override
            public void remove() { bar.removeAll(); }
        };
    }

    @Override
    public Objective sidebar(String mini) {
        return Objects.requireNonNull(Bukkit.getScoreboardManager()).getNewScoreboard().registerNewObjective("snowlib_hud", Criteria.DUMMY, legacy(mini));
    }

    @Override
    public void sidebarTitle(Objective objective, String mini) { objective.setDisplayName(legacy(mini)); }

    @Override
    public void prefix(Team team, String mini) { team.setPrefix(legacy(mini)); }

    @Override
    @SuppressWarnings("UnstableApiUsage")
    public InventoryView anvil(Player player, String mini) { return MenuType.ANVIL.create(player, legacy(mini)); }
}
