package io.github.lumpq.snowlib.trade;

import io.github.lumpq.snowlib.event.EventSubscription;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.ledger.Ledger;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 두 플레이어가 아이템을 확인하고 맞바꾸는 창입니다.
 *
 * <pre>{@code
 * Trade.open(plugin, first, second).thenAccept(done -> log(done ? "거래함" : "취소함"));
 * }</pre>
 *
 * <p>왼쪽에 올린 아이템이 상대의 오른쪽에 보입니다. 둘 다 준비를 누르면 3초 뒤에 바꾸고, 그 사이에 아이템을 바꾸면 준비가 풀립니다.
 * 창을 닫거나 나가면 올린 아이템을 돌려줍니다. Folia에서는 두 플레이어가 같은 지역에 있어야 하며, 멀어지면 취소됩니다.
 */
public final class Trade {
    private static final int[] MINE = slots(0);
    private static final int[] THEIRS = slots(5);
    private static final int READY = SnowGui.slot(6, 2);
    private static final int OTHER = SnowGui.slot(6, 8);
    private static final Set<UUID> BUSY = ConcurrentHashMap.newKeySet();

    private static int[] slots(int from) {
        int[] result = new int[20];
        for (int i = 0; i < 20; i++) result[i] = i / 4 * 9 + from + i % 4;
        return result;
    }

    private final class Side {
        final Player player;
        Side other;
        GuiSession session;
        boolean ready;
        List<ItemStack> agreed = List.of(); // 준비를 눌렀을 때 상대에게 보이던 내 아이템

        Side(Player player) {
            this.player = player;
        }

        List<ItemStack> items() {
            List<ItemStack> result = new ArrayList<>();
            if (session != null) for (int slot : MINE) {
                ItemStack item = session.inventory().getItem(slot);
                result.add(Items.isEmpty(item) ? null : item.clone());
            }
            return result;
        }

        void clear() { if (session != null) for (int slot : MINE) session.inventory().setItem(slot, null); }
    }

    private final Plugin plugin;
    private final Side first;
    private final Side second;
    private final CompletableFuture<Boolean> result = new CompletableFuture<>();
    private final EventSubscription quit;
    private SnowTask task;
    private int countdown = -1;
    private boolean over;

    private Trade(Plugin plugin, Player one, Player two) {
        this.plugin = plugin;
        first = new Side(one);
        second = new Side(two);
        first.other = second;
        second.other = first;
        quit = SnowEvents.on(plugin, PlayerQuitEvent.class).filter(event -> event.getPlayer().equals(one) || event.getPlayer().equals(two)).handle(event -> cancel());
    }

    /**
     * 두 사람에게 거래 창을 엽니다. 요청과 수락은 플러그인이 먼저 처리하세요.
     *
     * @param plugin 소유 플러그인
     * @param first 한 사람
     * @param second 다른 사람
     * @return 바꿨으면 {@code true}, 취소되면 {@code false}
     * @throws IllegalStateException 둘 중 한 명이 이미 거래 중인 경우
     */
    public static CompletableFuture<Boolean> open(Plugin plugin, Player first, Player second) {
        if (first.equals(second)) throw new IllegalArgumentException("자기 자신과 거래할 수 없습니다.");
        if (trading(first) || trading(second)) throw new IllegalStateException("이미 거래하고 있습니다.");
        BUSY.addAll(new HashSet<>(List.of(first.getUniqueId(), second.getUniqueId())));
        Trade trade = new Trade(plugin, first, second);
        trade.show(trade.first);
        trade.show(trade.second);
        trade.task = SnowScheduler.of(plugin).entity(first).runTimer(4, 4, timer -> trade.tick());
        return trade.result;
    }

    /**
     * 거래 중인지 확인합니다.
     *
     * @param player 플레이어
     * @return 거래 창이 열려 있으면 {@code true}
     */
    public static boolean trading(Player player) { return BUSY.contains(player.getUniqueId()); }

    private void show(Side side) {
        SnowGui gui = SnowGui.of(plugin, "<dark_gray>거래: " + SnowText.escape(side.other.player.getName())).rows(6)
                .fillColumn(5, SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" "))
                .fillRow(6, SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" "))
                .editable(MINE)
                .dynamic(READY, viewer -> SnowItem.of(side.ready ? Material.LIME_CONCRETE : Material.RED_CONCRETE)
                        .name(side.ready ? countdown > 0 ? "<green>" + (countdown + 4) / 5 + "초 뒤에 바꿉니다" : "<green>준비함" : "<yellow>클릭해서 준비"), click -> {
                    check(); // 상대가 방금 바꾼 것을 모르고 준비하는 일이 없게
                    side.ready = !side.ready;
                    side.agreed = side.items();
                    side.other.agreed = side.other.items();
                    countdown = -1;
                    click.refresh();
                })
                .dynamic(OTHER, viewer -> SnowItem.of(side.other.ready ? Material.LIME_CONCRETE : Material.RED_CONCRETE).name(side.other.ready ? "<green>상대가 준비함" : "<gray>상대를 기다리는 중"), null)
                .onOpen(session -> side.session = session)
                .onClose(session -> cancel());
        for (int i = 0; i < THEIRS.length; i++) {
            int index = i;
            gui.dynamic(THEIRS[i], viewer -> {
                List<ItemStack> items = side.other.items();
                ItemStack item = index < items.size() ? items.get(index) : null;
                return item == null ? null : SnowItem.of(item);
            }, null);
        }
        gui.open(side.player);
    }

    private void tick() {
        if (over) return;
        if (first.session == null || second.session == null) return; // 다음 틱에 열리는 중
        if (!near()) {
            cancel();
            return;
        }
        check();
        if (first.ready && second.ready) {
            if (countdown < 0) countdown = 15; // 4틱마다 세므로 3초
            else if (--countdown == 0) {
                finish();
                return;
            }
        }
        first.session.refresh();
        second.session.refresh();
    }

    /** 준비한 뒤에 올린 것이 바뀌면 둘 다 다시 확인하게 함 */
    private void check() {
        if (!first.ready && !second.ready || first.items().equals(first.agreed) && second.items().equals(second.agreed)) return;
        first.ready = false;
        second.ready = false;
        countdown = -1;
    }

    private boolean near() {
        Location a = first.player.getLocation();
        Location b = second.player.getLocation();
        return first.player.isOnline() && second.player.isOnline() && a.getWorld() == b.getWorld() && (!io.github.lumpq.snowlib.Snow.get().platform().isFolia() || a.distanceSquared(b) < 32 * 32);
    }

    private void finish() {
        List<ItemStack> one = first.items();
        List<ItemStack> two = second.items();
        TradeEvent event = new TradeEvent(first.player, second.player, one.stream().filter(item -> !Items.isEmpty(item)).toList(), two.stream().filter(item -> !Items.isEmpty(item)).toList());
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        if (over) return; // 이벤트에서 창을 닫음
        if (event.isCancelled()) {
            cancel();
            return;
        }
        first.clear();
        second.clear();
        end(true);
        give(first.player, two);
        give(second.player, one);
        Ledger.group("trade", first.player, second.player, () -> {
            log(first.player, one, -1);
            log(second.player, one, 1);
            log(second.player, two, -1);
            log(first.player, two, 1);
        });
    }

    private static void log(Player player, List<ItemStack> items, int sign) {
        for (ItemStack item : items) if (!Items.isEmpty(item)) Ledger.item(player, item, sign * item.getAmount(), "trade");
    }

    private void cancel() {
        if (over) return;
        List<ItemStack> one = first.items();
        List<ItemStack> two = second.items();
        first.clear();
        second.clear();
        end(false);
        give(first.player, one);
        give(second.player, two);
    }

    private static void give(Player player, List<ItemStack> items) { Items.give(player, items.stream().filter(item -> !Items.isEmpty(item)).toArray(ItemStack[]::new)); }

    private void end(boolean done) {
        over = true;
        if (task != null) task.cancel();
        quit.unsubscribe();
        BUSY.removeAll(Arrays.asList(first.player.getUniqueId(), second.player.getUniqueId()));
        for (Side side : List.of(first, second)) if (side.session != null) side.session.close();
        result.complete(done);
    }
}
