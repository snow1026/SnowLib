package io.github.lumpq.snowlib.platform.paper;

import io.github.lumpq.snowlib.core.platform.TextAdapter;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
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

import java.time.Duration;
import java.util.List;

@SuppressWarnings("UnstableApiUsage")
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
    public void addLore(ItemMeta meta, List<String> mini) {
        List<Component> next = new java.util.ArrayList<>(meta.hasLore() ? java.util.Objects.requireNonNull(meta.lore()) : List.of());
        mini.forEach(line -> next.add(noItalic(parse(line))));
        meta.lore(next);
    }

    @Override
    public void replaceLore(ItemMeta meta, int count, List<String> mini) {
        List<Component> old = meta.hasLore() ? java.util.Objects.requireNonNull(meta.lore()) : List.of();
        List<Component> next = new java.util.ArrayList<>(mini.stream().map(line -> noItalic(parse(line))).toList());
        next.addAll(old.subList(Math.min(count, old.size()), old.size()));
        meta.lore(next.isEmpty() ? null : next);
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

    @Override
    public void customName(Entity entity, String mini) { entity.customName(parse(mini)); }

    @Override
    public void display(TextDisplay display, String mini) { display.text(parse(mini)); }

    @Override
    public Bar bossBar(Player player) {
        BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
        return new Bar() {
            private boolean shown;

            @Override
            public void update(String mini, float progress, BarColor color, BarStyle style) {
                bar.name(parse(mini)).progress(progress).color(BossBar.Color.valueOf(color.name()))
                        .overlay(style == BarStyle.SOLID ? BossBar.Overlay.PROGRESS : BossBar.Overlay.valueOf(style.name().replace("SEGMENTED", "NOTCHED")));
                if (!shown) player.showBossBar(bar);
                shown = true;
            }

            @Override
            public void remove() { player.hideBossBar(bar); }
        };
    }

    @Override
    public Objective sidebar(String mini) {
        try {
            Objective objective = Bukkit.getScoreboardManager().getNewScoreboard().registerNewObjective("snowlib_hud", Criteria.DUMMY, parse(mini));
            objective.numberFormat(NumberFormat.blank());
            return objective;
        } catch (UnsupportedOperationException e) {
            return null; // Folia
        }
    }

    @Override
    public void sidebarTitle(Objective objective, String mini) { objective.displayName(parse(mini)); }

    @Override
    public void prefix(Team team, String mini) { team.prefix(parse(mini)); }

    @Override
    public InventoryView anvil(Player player, String mini) { return MenuType.ANVIL.create(player, parse(mini)); }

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
