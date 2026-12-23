package io.github.lumpq.snowlib.core.gui;

import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

final class GuiClickImpl implements GuiClick {
    private final GuiSessionImpl session;
    private final InventoryClickEvent event;

    GuiClickImpl(GuiSessionImpl session, InventoryClickEvent event) {
        this.session = session;
        this.event = event;
    }

    @Override public Player player() { return (Player) event.getWhoClicked(); }

    @Override public int slot() { return event.getRawSlot(); }

    @Override public ClickType type() { return event.getClick(); }

    @Override public InventoryClickEvent event() { return event; }

    @Override public ItemStack clicked() { return event.getCurrentItem(); }

    @Override public GuiSession session() { return session; }

    @Override public void refresh() { session.refresh(); }

    @Override public void close() { later(() -> player().closeInventory()); }

    @Override
    public void back() {
        SnowGui parent = session.gui().parent();
        if (parent != null) later(() -> parent.open(player()));
    }

    @Override public void open(SnowGui gui) { later(() -> gui.open(player())); }

    @Override public void nextPage() { session.page(session.page() + 1); }

    @Override public void prevPage() { session.page(session.page() - 1); }

    private void later(Runnable task) {
        SnowScheduler.of(session.gui().plugin()).entity(player()).run(task);
    }
}
