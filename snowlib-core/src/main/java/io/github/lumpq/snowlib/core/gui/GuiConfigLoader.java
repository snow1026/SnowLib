package io.github.lumpq.snowlib.core.gui;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.command.GameArguments;
import io.github.lumpq.snowlib.core.item.SnowItemImpl;
import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.GuiSource;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.GuiTexture;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 적용 순서: fill → border → pattern → items → pagination → 버튼들 → fill-empty
 * (뒤에 적용된 것이 앞의 것을 덮음)
 */
@SuppressWarnings("unused")
public final class GuiConfigLoader {
    private GuiConfigLoader() {}

    public static SnowGui load(Plugin plugin, String id, ConfigurationSection s) {
        int rows = Math.clamp(s.getInt("rows", 3), 1, 6);
        SnowGui gui = SnowGui.of(plugin, s.getString("title", "")).id(id);
        InventoryType type = parseType(s.getString("type"));
        if (type != null) gui.type(type);
        else gui.rows(rows);
        if (s.contains("texture")) gui.texture(GuiTexture.fromId(s.getString("texture", "")));

        ConfigurationSection fill = s.getConfigurationSection("fill");
        if (fill != null) gui.fill(item(fill));
        ConfigurationSection border = s.getConfigurationSection("border");
        if (border != null) gui.border(item(border));

        ConfigurationSection ingredients = s.getConfigurationSection("ingredients");
        if (ingredients != null) {
            for (String key : ingredients.getKeys(false)) {
                ConfigurationSection entry = ingredients.getConfigurationSection(key);
                if (entry != null && key.length() == 1) {
                    gui.ingredient(key.charAt(0), item(entry), handler(plugin, entry));
                }
            }
        }
        List<String> pattern = s.getStringList("pattern");
        if (!pattern.isEmpty()) gui.pattern(pattern.toArray(String[]::new));

        ConfigurationSection items = s.getConfigurationSection("items");
        if (items != null) {
            for (String key : items.getKeys(false)) {
                ConfigurationSection entry = items.getConfigurationSection(key);
                if (entry == null) continue;
                List<Integer> slots = slots(entry, rows);
                if (slots.isEmpty()) {
                    plugin.getLogger().warning("GUI '" + id + "'의 '" + key + "' 항목에 위치(slot, slots, area, position, row, column)가 없습니다.");
                    continue;
                }
                gui.set(slots, item(entry), handler(plugin, entry));
            }
        }

        ConfigurationSection pagination = s.getConfigurationSection("pagination");
        if (pagination != null) paginate(plugin, gui, pagination, rows);

        button(s, "prev-page", gui::prevPage);
        button(s, "next-page", gui::nextPage);
        button(s, "back-button", gui::backButton);
        button(s, "close-button", gui::closeButton);

        ConfigurationSection fillEmpty = s.getConfigurationSection("fill-empty");
        if (fillEmpty != null) gui.fillEmpty(item(fillEmpty));

        behavior(plugin, gui, s);
        return gui;
    }

    private static void paginate(Plugin plugin, SnowGui gui, ConfigurationSection p, int rows) {
        int[] slots = slots(p, rows).stream().mapToInt(Integer::intValue).toArray();
        if (slots.length == 0) {
            plugin.getLogger().warning("pagination에 slots 또는 area가 없습니다.");
            return;
        }
        List<GuiSource.Entry> staticEntries = new ArrayList<>();
        ConfigurationSection list = p.getConfigurationSection("items");
        if (list != null) {
            for (String key : list.getKeys(false)) {
                ConfigurationSection entry = list.getConfigurationSection(key);
                if (entry != null) staticEntries.add(new GuiSource.Entry(item(entry), handler(plugin, entry)));
            }
        }
        String source = p.getString("source");
        Supplier<List<GuiSource.Entry>> entries = source == null
                ? () -> staticEntries
                : () -> SnowRegistry.guis().source(plugin, source).map(GuiSource::entries).orElse(List.of());
        gui.paginate(entries, slots, (player, entry) -> entry.item(), (click, entry) -> {
            if (entry.onClick() != null) entry.onClick().accept(click);
        });
    }

    private static void button(ConfigurationSection s, String key, BiConsumer<Integer, SnowItem> apply) {
        ConfigurationSection button = s.getConfigurationSection(key);
        if (button != null) apply.accept(button.getInt("slot"), item(button));
    }

    private static void behavior(Plugin plugin, SnowGui gui, ConfigurationSection s) {
        if (s.contains("click-cooldown")) gui.clickCooldown(s.getInt("click-cooldown"));
        if (s.contains("refresh")) gui.refreshEvery(s.getInt("refresh"));
        if (s.getBoolean("lock-player-inventory")) gui.lockPlayerInventory();
        gui.editable(s.getIntegerList("editable").stream().mapToInt(Integer::intValue).toArray());
        if (s.contains("parent")) gui.parent(s.getString("parent"));

        String soundName = null;
        float volume = 1f;
        float pitch = 1f;
        ConfigurationSection soundSection = s.getConfigurationSection("click-sound");
        if (soundSection != null) {
            soundName = soundSection.getString("sound");
            volume = (float) soundSection.getDouble("volume", 1.0);
            pitch = (float) soundSection.getDouble("pitch", 1.0);
        } else if (s.contains("click-sound")) {
            soundName = s.getString("click-sound");
        }
        if (soundName != null) {
            Sound sound = GameArguments.findSound(soundName);
            if (sound != null) gui.clickSound(sound, volume, pitch);
            else plugin.getLogger().warning("알 수 없는 소리: " + soundName);
        }

        List<String> onOpen = s.getStringList("on-open");
        List<String> onClose = s.getStringList("on-close");
        if (!onOpen.isEmpty()) gui.onOpen(session -> run(plugin, onOpen, session.viewer()));
        if (!onClose.isEmpty()) gui.onClose(session -> run(plugin, onClose, session.viewer()));
    }

    private static void run(Plugin plugin, List<String> lines, Player viewer) {
        if (viewer != null) SnowRegistry.actions().run(lines, new ActionContext(viewer, plugin, null));
    }

    private static Consumer<GuiClick> handler(Plugin plugin, ConfigurationSection e) {
        List<String> any = e.getStringList("actions");
        List<String> left = e.getStringList("left-actions");
        List<String> right = e.getStringList("right-actions");
        List<String> shiftLeft = e.getStringList("shift-left-actions");
        List<String> shiftRight = e.getStringList("shift-right-actions");
        List<String> middle = e.getStringList("middle-actions");
        if (any.isEmpty() && left.isEmpty() && right.isEmpty()
                && shiftLeft.isEmpty() && shiftRight.isEmpty() && middle.isEmpty()) {
            return null;
        }
        return click -> {
            var actions = SnowRegistry.actions();
            var context = new ActionContext(click.player(), plugin, click);
            actions.run(any, context);
            switch (click.type()) {
                case LEFT -> actions.run(left, context);
                case RIGHT -> actions.run(right, context);
                case SHIFT_LEFT -> actions.run(shiftLeft, context);
                case SHIFT_RIGHT -> actions.run(shiftRight, context);
                case MIDDLE -> actions.run(middle, context);
                default -> { }
            }
        };
    }

    private static SnowItem item(ConfigurationSection section) {
        return SnowItemImpl.fromConfig(section);
    }

    private static InventoryType parseType(String name) {
        if (name == null) return null;
        try {
            return InventoryType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static List<Integer> slots(ConfigurationSection s, int rows) {
        List<Integer> result = new ArrayList<>();
        if (s.contains("slot")) result.add(s.getInt("slot"));
        Object raw = s.get("slots");
        if (raw instanceof List<?> list) list.forEach(o -> addToken(result, String.valueOf(o)));
        else if (raw != null) addToken(result, String.valueOf(raw));
        String area = s.getString("area");
        if (area != null && area.contains("-")) {
            String[] part = area.split("-");
            try {
                for (int slot : SnowGui.area(Integer.parseInt(part[0].trim()), Integer.parseInt(part[1].trim()))) {
                    result.add(slot);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        List<Integer> position = s.getIntegerList("position");
        if (position.size() == 2) result.add(SnowGui.slot(position.get(0), position.get(1)));
        if (s.contains("row")) {
            for (int column = 0; column < 9; column++) result.add((s.getInt("row") - 1) * 9 + column);
        }
        if (s.contains("column")) {
            for (int row = 0; row < rows; row++) result.add(row * 9 + s.getInt("column") - 1);
        }
        return result;
    }

    private static void addToken(List<Integer> out, String token) {
        String text = token.trim();
        try {
            if (text.contains("-")) {
                String[] part = text.split("-");
                for (int i = Integer.parseInt(part[0].trim()); i <= Integer.parseInt(part[1].trim()); i++) out.add(i);
            } else {
                out.add(Integer.parseInt(text));
            }
        } catch (NumberFormatException ignored) {
        }
    }
}
