package io.github.lumpq.snowlib.core.gui;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.plugin.Plugin;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class GuiManager implements Listener {
    private final Set<GuiSessionImpl> sessions = ConcurrentHashMap.newKeySet();

    // 다른 플러그인이 열기를 취소한 창은 session으로 등록하지 않음
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getInventory().getHolder() instanceof GuiSessionImpl session) {
            sessions.add(session);
            session.opened();
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof GuiSessionImpl session) {
            if (sessions.remove(session)) session.closed();
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GuiSessionImpl session)) return;
        if (event.getClickedInventory() == null) return;
        SnowGuiImpl gui = session.gui();
        int top = event.getView().getTopInventory().getSize();
        int raw = event.getRawSlot();

        if (raw >= top) { // 내 인벤토리
            InventoryAction action = event.getAction();
            if (gui.locksPlayerInventory()
                    || action == InventoryAction.MOVE_TO_OTHER_INVENTORY
                    || action == InventoryAction.COLLECT_TO_CURSOR) {
                event.setCancelled(true);
            }
            return;
        }
        // 더블클릭 모으기는 편집 가능한 칸에서 눌러도 잠긴 칸의 아이템까지 가져감
        if (!gui.isEditable(raw) || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) event.setCancelled(true);
        if (!gui.passesCooldown(session)) return;
        gui.handleClick(session.cells.get(raw), new GuiClickImpl(session, event));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GuiSessionImpl session)) return;
        SnowGuiImpl gui = session.gui();
        int top = event.getView().getTopInventory().getSize();
        for (int raw : event.getRawSlots()) {
            if (raw < top ? !gui.isEditable(raw) : gui.locksPlayerInventory()) {
                event.setCancelled(true);
                return;
            }
        }
    }

    public void closeAll(Plugin owner) {
        for (GuiSessionImpl session : Set.copyOf(sessions)) {
            Player viewer = session.viewer();
            if (viewer != null && session.gui().plugin() == owner) {
                try {
                    SnowScheduler.of(owner).runOwned(viewer, viewer::closeInventory);
                } catch (RuntimeException ignored) {
                    // 종료 중에는 예약이 거부될 수 있음
                }
            }
        }
    }
}
