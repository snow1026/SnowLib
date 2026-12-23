package io.github.lumpq.snowlib.core.gui;

import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jspecify.annotations.NonNull;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("unused")
public final class GuiSessionImpl implements GuiSession, InventoryHolder {
    private final SnowGuiImpl gui;
    private final Player viewer;
    private final Map<String, Object> data = new ConcurrentHashMap<>();
    private SnowTask refreshTask;
    Inventory inventory;
    int page;
    long lastClick;
    Map<Integer, SnowGuiImpl.Cell> cells = new HashMap<>();

    GuiSessionImpl(SnowGuiImpl gui, Player viewer) {
        this.gui = gui;
        this.viewer = viewer;
    }

    @Override public Player viewer() { return viewer; }

    @Override public SnowGuiImpl gui() { return gui; }

    @Override public Inventory inventory() { return inventory; }

    @Override public @NonNull Inventory getInventory() { return inventory; }

    @Override public int page() { return page; }

    @Override
    public void page(int value) {
        page = Math.clamp(value, 0, pageCount() - 1);
        refresh();
    }

    @Override public int pageCount() { return gui.pageCount(); }

    @Override
    public void refresh() {
        if (viewer == null) gui.render(this);
        else SnowScheduler.of(gui.plugin()).runOwned(viewer, () -> gui.render(this));
    }

    @Override
    public void close() {
        if (viewer != null) SnowScheduler.of(gui.plugin()).runOwned(viewer, viewer::closeInventory);
    }

    @Override public Map<String, Object> data() { return data; }

    void opened() {
        gui.sessions.add(this);
        gui.fireOpen(this);
        int ticks = gui.refreshTicks();
        if (ticks > 0 && viewer != null) {
            refreshTask = SnowScheduler.of(gui.plugin()).entity(viewer).runTimer(ticks, ticks, task -> refresh());
        }
    }

    void closed() {
        gui.sessions.remove(this);
        if (refreshTask != null) refreshTask.cancel();
        gui.fireClose(this);
    }
}
