package io.github.lumpq.snowlib.core.gui;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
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
    SnowText title; // title(...)로 바꾼 제목. null이면 GUI의 제목
    int shownPage;
    int shownPages;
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
        else SnowScheduler.of(gui.plugin()).runOwned(viewer, () -> {
            gui.render(this);
            gui.refreshTitle(this);
        });
    }

    @Override
    public void close() {
        if (viewer != null) SnowScheduler.of(gui.plugin()).runOwned(viewer, viewer::closeInventory);
    }

    @Override public Map<String, Object> data() { return data; }

    @Override
    public void title(String mini) {
        if (viewer == null) return;
        title = SnowText.of(mini);
        SnowScheduler scheduler = SnowScheduler.of(gui.plugin());
        scheduler.runOwned(viewer, () -> {
            if (isOpen()) sendTitle();
            else scheduler.entity(viewer).run(this::sendTitle); // onOpen 안에서는 아직 창이 열리기 전
        });
    }

    /** 다른 창의 제목을 바꾸지 않도록 이 창이 열려 있을 때만 보냄 */
    void sendTitle() {
        if (!isOpen()) return;
        var core = SnowImpl.get();
        int pages = pageCount();
        String json = core.textAdapter().json(gui.titleMini(this));
        if (core.bridge().inventory().updateTitle(viewer, json)) {
            shownPage = page;
            shownPages = pages;
        }
    }

    private boolean isOpen() {
        return viewer.getOpenInventory().getTopInventory().getHolder() == this;
    }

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
