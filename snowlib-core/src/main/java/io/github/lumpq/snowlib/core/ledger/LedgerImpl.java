package io.github.lumpq.snowlib.core.ledger;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.data.SnowDatabase;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.ledger.LedgerEntry;
import io.github.lumpq.snowlib.ledger.LedgerQuery;
import io.github.lumpq.snowlib.ledger.LedgerTotal;
import io.github.lumpq.snowlib.ledger.LedgerUndo;
import io.github.lumpq.snowlib.ledger.SnowLedger;
import io.github.lumpq.snowlib.network.NetChannel;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.Currency;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.logging.Level;

/** 기록을 메모리에 모았다가 한 번에 저장함 */
public final class LedgerImpl implements SnowLedger, Listener {
    private static final int MOST = 100_000; // 저장소가 멈췄을 때 메모리가 가득 차지 않게 함
    private static final String COLUMNS = "id, time, server, uuid, name, kind, thing, amount, balance, reason, other, batch, item, undone";

    private record Scope(String reason, String id, UUID first, UUID second) {}

    private final Plugin plugin;
    private final ThreadLocal<Scope> scope = new ThreadLocal<>();
    private final List<LedgerEntry> queue = new ArrayList<>(); // 자신으로 잠금
    private SnowDatabase database;
    private NetChannel<String> arrivals; // 다른 서버에 있는 플레이어의 되돌리기를 지금 하라고 알림
    private CompletableFuture<?> last = CompletableFuture.completedFuture(null);
    private boolean dropping;

    public LedgerImpl(Plugin plugin) {
        this.plugin = plugin;
    }

    public static void defaults(SnowConfig config) {
        config.defaults("ledger.enabled", true, "재화, 상점, 거래, 우편으로 오간 것을 storage에 기록함. /snowlib ledger로 보고 되돌림")
                .defaults("ledger.keep-days", 30, "이보다 오래된 기록은 지움. 0이면 지우지 않음");
    }

    public void start(SnowConfig config) {
        if (!config.getBoolean("ledger.enabled", true)) return;
        SnowDatabase target = SnowDatabase.of(config, "storage");
        String id = target.isMysql() ? "BIGINT AUTO_INCREMENT PRIMARY KEY" : "INTEGER PRIMARY KEY AUTOINCREMENT";
        String text = target.isMysql() ? "MEDIUMTEXT" : "TEXT";
        last = target.migrate("ledger",
                "CREATE TABLE ledger (id " + id + ", time BIGINT NOT NULL, server VARCHAR(64) NOT NULL, uuid VARCHAR(36) NOT NULL, name VARCHAR(40) NOT NULL, kind VARCHAR(40) NOT NULL, "
                        + "thing VARCHAR(190) NOT NULL, amount DOUBLE NOT NULL, balance DOUBLE, reason VARCHAR(200) NOT NULL, other VARCHAR(36), batch VARCHAR(36), item " + text + ", undone BIGINT NOT NULL DEFAULT 0)",
                "CREATE INDEX ledger_player ON ledger (uuid, time)",
                "CREATE INDEX ledger_time ON ledger (time)",
                "CREATE INDEX ledger_batch ON ledger (batch)",
                "CREATE TABLE ledger_waiting (id BIGINT PRIMARY KEY, uuid VARCHAR(36) NOT NULL, amount DOUBLE NOT NULL, item " + text + " NOT NULL)",
                "CREATE INDEX ledger_waiting_player ON ledger_waiting (uuid)");
        database = target;
        arrivals = NetChannel.of(plugin, "ledger", String.class).listen((player, server) -> {
            Player online = Bukkit.getPlayer(UUID.fromString(player));
            if (online != null) settle(online);
        });
        Bukkit.getPluginManager().registerEvents(this, plugin);
        SnowScheduler.of(plugin).async().runTimer(20, 20, task -> flush());
        int days = config.getInt("ledger.keep-days", 30);
        if (days > 0) SnowScheduler.of(plugin).async().runTimer(200, 20 * 3600, task -> database.update("DELETE FROM ledger WHERE time < ?", System.currentTimeMillis() - days * 86_400_000L));
    }

    /** 저장소를 닫기 전에 남은 기록을 저장함 */
    public void stop() {
        if (!enabled()) return;
        try {
            flush().get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            plugin.getLogger().log(Level.SEVERE, "거래 기록을 모두 저장하지 못했습니다.", e);
        }
    }

    @Override
    public boolean enabled() { return database != null; }

    // ---- 남기기 ----
    @Override
    public void write(OfflinePlayer player, String kind, String key, double amount, double balance, String reason, ItemStack item) {
        if (player != null) write(player.getUniqueId(), player.getName(), kind, key, amount, balance, reason, item == null ? null : SnowItem.save(one(item)));
    }

    private static ItemStack one(ItemStack item) {
        ItemStack copy = item.clone();
        copy.setAmount(1);
        return copy;
    }

    /** @param name 모르면 null */
    public void write(UUID player, String name, String kind, String key, double amount, double balance, String reason, String item) {
        if (!enabled() || amount == 0 || Double.isNaN(amount)) return;
        Scope now = scope.get();
        UUID other = now == null ? null : player.equals(now.first()) ? now.second() : now.first();
        String why = now != null ? now.reason() : reason == null ? "" : reason;
        LedgerEntry entry = new LedgerEntry(0, System.currentTimeMillis(), SnowImpl.get().network().self().name(), player, name == null ? "" : name, kind, key, amount, balance,
                why.substring(0, Math.min(200, why.length())), player.equals(other) ? null : other, now == null ? null : now.id(), item, false);
        synchronized (queue) {
            // 몹을 잡을 때마다 얻는 돈처럼 이어진 같은 기록은 하나로 합침
            LedgerEntry before = queue.isEmpty() ? null : queue.getLast();
            if (before != null && entry.group() == null && before.group() == null && before.player().equals(player) && before.kind().equals(kind) && before.key().equals(key)
                    && before.reason().equals(entry.reason()) && Objects.equals(before.item(), item) && Math.signum(before.amount()) == Math.signum(amount)) {
                queue.removeLast();
                entry = new LedgerEntry(0, before.time(), before.server(), player, entry.name(), kind, key, before.amount() + amount, balance, entry.reason(), null, null, item, false);
            }
            if (queue.size() < MOST) queue.add(entry);
            else if (!dropping) {
                dropping = true;
                plugin.getLogger().severe("저장소가 느려 거래 기록이 " + MOST + "개 넘게 밀렸습니다. 새 기록을 버립니다.");
            }
        }
    }

    @Override
    public <T> T group(String reason, UUID first, UUID second, Supplier<T> action) {
        Scope before = scope.get();
        if (!enabled() || before != null) return action.get(); // 안쪽의 묶음은 바깥 묶음에 들어감
        scope.set(new Scope(reason == null ? "" : reason, UUID.randomUUID().toString(), first, second));
        try {
            return action.get();
        } finally {
            scope.remove();
        }
    }

    /** 모아 둔 기록을 저장함. 순서를 지키고, 실패하면 다시 모아 둠 */
    private CompletableFuture<?> flush() {
        synchronized (queue) {
            if (queue.isEmpty()) return last;
            List<LedgerEntry> part = List.copyOf(queue);
            queue.clear();
            return last = last.handle((value, error) -> null).thenCompose(ignored -> database.batch("INSERT INTO ledger (time, server, uuid, name, kind, thing, amount, balance, reason, other, batch, item) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    part.stream().map(entry -> new Object[] {entry.time(), entry.server(), entry.player(), entry.name(), entry.kind(), entry.key(), entry.amount(),
                            Double.isNaN(entry.balance()) ? null : entry.balance(), entry.reason(), entry.other(), entry.group(), entry.item()}).toList())).whenComplete((count, error) -> {
                synchronized (queue) {
                    if (error == null) dropping = false;
                    else if (queue.size() + part.size() <= MOST) queue.addAll(0, part);
                }
            });
        }
    }

    // ---- 찾기 ----
    private record Where(String sql, List<Object> args) {
        Object[] with(Object... more) {
            List<Object> all = new ArrayList<>(args);
            all.addAll(List.of(more));
            return all.toArray();
        }
    }

    private static Where where(LedgerQuery.Values query) {
        StringBuilder sql = new StringBuilder(" WHERE time >= ? AND time <= ?");
        List<Object> args = new ArrayList<>(List.of(query.from(), query.to()));
        add(sql, args, "id = ?", query.id());
        add(sql, args, "uuid = ?", query.player());
        add(sql, args, "other = ?", query.other());
        add(sql, args, "kind = ?", query.kind());
        add(sql, args, "batch = ?", query.group());
        add(sql, args, "server = ?", query.server());
        if (query.key() != null) {
            String key = query.key().toLowerCase(java.util.Locale.ROOT);
            sql.append(" AND (thing = ? OR thing LIKE ? ESCAPE '!')");
            args.add(key);
            args.add(key.contains(":") ? key : "%:" + escape(key));
        }
        if (query.reason() != null) add(sql, args, "reason LIKE ? ESCAPE '!'", "%" + escape(query.reason()) + "%");
        if (query.about() != null) {
            String part = "%" + escape(query.about()) + "%";
            sql.append(" AND (thing LIKE ? ESCAPE '!' OR reason LIKE ? ESCAPE '!')");
            args.add(part);
            args.add(part);
        }
        if (query.sign() != 0) sql.append(query.sign() > 0 ? " AND amount > 0" : " AND amount < 0");
        if (query.least() > 0) add(sql, args, "ABS(amount) >= ?", query.least());
        if (!query.undone()) sql.append(" AND undone = 0");
        return new Where(sql.toString(), args);
    }

    private static String escape(String text) { return text.replace("!", "!!").replace("%", "!%").replace("_", "!_"); }

    private static void add(StringBuilder sql, List<Object> args, String condition, Object value) {
        if (value == null) return;
        sql.append(" AND ").append(condition);
        args.add(value);
    }

    private static LedgerEntry read(ResultSet row) throws SQLException {
        double balance = row.getDouble(9);
        if (row.wasNull()) balance = Double.NaN;
        return new LedgerEntry(row.getLong(1), row.getLong(2), row.getString(3), UUID.fromString(row.getString(4)), row.getString(5), row.getString(6), row.getString(7), row.getDouble(8), balance,
                row.getString(10), row.getString(11) == null ? null : UUID.fromString(row.getString(11)), row.getString(12), row.getString(13), row.getLong(14) != 0);
    }

    private static LedgerTotal total(ResultSet row) throws SQLException {
        String id = row.getString(1);
        return new LedgerTotal(id == null ? null : UUID.fromString(id), Objects.requireNonNullElse(row.getString(2), ""), row.getDouble(3), row.getLong(4));
    }

    private <T> CompletableFuture<T> ready(Supplier<CompletableFuture<T>> work) {
        if (!enabled()) return CompletableFuture.failedFuture(new IllegalStateException("config.yml에서 ledger.enabled가 꺼져 있습니다."));
        return flush().handle((value, error) -> null).thenCompose(ignored -> work.get()); // 방금 한 일도 보이게 함
    }

    @Override
    public CompletableFuture<List<LedgerEntry>> list(LedgerQuery query) {
        LedgerQuery.Values values = query.values();
        Where where = where(values);
        return ready(() -> database.query("SELECT " + COLUMNS + " FROM ledger" + where.sql() + " ORDER BY id DESC LIMIT ? OFFSET ?", LedgerImpl::read, where.with(values.limit(), values.skip())));
    }

    @Override
    public CompletableFuture<LedgerTotal> total(LedgerQuery query) {
        LedgerQuery.Values values = query.values();
        Where where = where(values);
        return ready(() -> database.query("SELECT NULL, NULL, COALESCE(SUM(amount), 0), COUNT(*) FROM ledger" + where.sql(), LedgerImpl::total, where.with())).thenApply(rows ->
                new LedgerTotal(values.player(), "", rows.getFirst().amount(), rows.getFirst().count()));
    }

    @Override
    public CompletableFuture<List<LedgerTotal>> top(LedgerQuery query, int count) {
        Where where = where(query.values());
        return ready(() -> database.query("SELECT uuid, MAX(name), SUM(amount), COUNT(*) FROM ledger" + where.sql() + " GROUP BY uuid ORDER BY SUM(amount) DESC LIMIT ?", LedgerImpl::total, where.with(count)));
    }

    /** 기록에 남은 이름으로 플레이어를 찾음. 없으면 null */
    public CompletableFuture<UUID> find(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return CompletableFuture.completedFuture(online.getUniqueId());
        return ready(() -> database.first("SELECT uuid FROM ledger WHERE LOWER(name) = ? ORDER BY id DESC LIMIT 1", row -> UUID.fromString(row.getString(1)), name.toLowerCase(java.util.Locale.ROOT)))
                .thenApply(found -> found.orElse(null));
    }

    // ---- 되돌리기 ----
    /** @return 되돌렸으면 true, 다음에 접속할 때 하면 false. 할 수 없으면 실패 */
    private CompletableFuture<Boolean> reverse(LedgerEntry entry) {
        if (entry.kind().equals("currency")) {
            Currency currency = Currency.fromId(entry.key());
            if (!currency.exists()) return CompletableFuture.failedFuture(new IllegalStateException("없어진 재화"));
            return currency.add(entry.player(), -entry.amount(), "undo #" + entry.id()).thenApply(done -> {
                if (!done) throw new IllegalStateException(entry.amount() > 0 ? "잔액이 부족함" : "최대 금액을 넘음");
                return true;
            });
        }
        if (!entry.kind().equals("item") || entry.item() == null) return CompletableFuture.failedFuture(new IllegalStateException("되돌릴 수 없는 종류: " + entry.kind()));
        Player online = Bukkit.getPlayer(entry.player());
        if (online == null) return database.update("INSERT INTO ledger_waiting (id, uuid, amount, item) VALUES (?, ?, ?, ?)", entry.id(), entry.player(), -entry.amount(), entry.item()).thenApply(count -> {
            arrivals.send(entry.player().toString());
            return false;
        });
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        SnowScheduler.of(plugin).entity(online, () -> result.completeExceptionally(new IllegalStateException("그 사이 나감"))).run(() -> {
            try {
                ItemStack item = SnowItem.load(entry.item());
                int amount = (int) Math.round(entry.amount());
                if (amount > 0 && !Items.take(online.getInventory(), Items.like(item), amount)) throw new IllegalStateException("아이템이 인벤토리에 없음");
                if (amount < 0) give(online, item, -amount);
                trace(online, entry, -amount);
                result.complete(true);
            } catch (RuntimeException e) {
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    private void trace(Player player, LedgerEntry entry, int amount) { write(player.getUniqueId(), player.getName(), "item", entry.key(), amount, Double.NaN, "undo #" + entry.id(), entry.item()); }

    private static void give(Player player, ItemStack item, int amount) {
        for (int left = amount; left > 0; left -= item.getMaxStackSize()) {
            ItemStack part = item.clone();
            part.setAmount(Math.min(left, item.getMaxStackSize()));
            Items.give(player, part);
        }
    }

    @Override
    public CompletableFuture<LedgerUndo> undo(LedgerQuery query) {
        LedgerQuery.Values values = query.values();
        return total(query).thenCompose(total -> {
            if (total.count() > values.limit()) return CompletableFuture.failedFuture(new IllegalStateException("되돌릴 기록이 " + total.count() + "개로 정한 " + values.limit() + "개보다 많습니다. limit을 늘리거나 조건을 좁히세요."));
            return list(query);
        }).thenCompose(entries -> {
            LedgerUndo result = new LedgerUndo(new ArrayList<>(), new ArrayList<>(), new LinkedHashMap<>());
            CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
            // 되돌리면서 남은 기록까지 다시 되돌리지 않게 함
            for (LedgerEntry entry : entries) if (!entry.undone() && !entry.reason().startsWith("undo #")) chain = chain.thenCompose(ignored -> undo(entry, result));
            return chain.thenApply(ignored -> new LedgerUndo(List.copyOf(result.done()), List.copyOf(result.waiting()), java.util.Collections.unmodifiableMap(result.failed())));
        });
    }

    /** 먼저 되돌렸다고 적어, 두 관리자가 함께 눌러도 한 번만 되돌림 */
    private CompletableFuture<Void> undo(LedgerEntry entry, LedgerUndo result) {
        return database.update("UPDATE ledger SET undone = ? WHERE id = ? AND undone = 0", System.currentTimeMillis(), entry.id()).thenCompose(count -> {
            if (count == 0) {
                result.failed().put(entry, "이미 되돌림");
                return CompletableFuture.completedFuture(null);
            }
            CompletableFuture<Boolean> work;
            try {
                work = reverse(entry);
            } catch (RuntimeException e) {
                work = CompletableFuture.failedFuture(e);
            }
            return work.handle((now, error) -> {
                if (error == null) {
                    (now ? result.done() : result.waiting()).add(entry);
                    return CompletableFuture.<Integer>completedFuture(0);
                }
                Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                result.failed().put(entry, String.valueOf(cause.getMessage()));
                return database.update("UPDATE ledger SET undone = 0 WHERE id = ?", entry.id());
            }).thenCompose(back -> back).thenApply(ignored -> null);
        });
    }

    /** 접속하지 않은 동안 되돌린 아이템 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) { settle(event.getPlayer()); }

    private record Waiting(long id, double amount, String item) {}

    private void settle(Player player) {
        database.query("SELECT id, amount, item FROM ledger_waiting WHERE uuid = ? ORDER BY id DESC", row -> new Waiting(row.getLong(1), row.getDouble(2), row.getString(3)), player.getUniqueId()).thenAccept(all -> {
            for (Waiting waiting : all) {
                // 지운 서버만 처리하므로 두 번 받지 않음
                database.update("DELETE FROM ledger_waiting WHERE id = ?", waiting.id()).thenAccept(count -> {
                    if (count == 0) return;
                    Runnable back = () -> database.update("INSERT INTO ledger_waiting (id, uuid, amount, item) VALUES (?, ?, ?, ?)", waiting.id(), player.getUniqueId(), waiting.amount(), waiting.item());
                    SnowScheduler.of(plugin).entity(player, back).run(() -> {
                        if (player.isOnline()) settle(player, waiting);
                        else back.run();
                    });
                });
            }
        });
    }

    private void settle(Player player, Waiting waiting) {
        try {
            ItemStack item = SnowItem.load(waiting.item());
            int amount = (int) Math.round(waiting.amount());
            if (amount < 0) { // 있는 만큼 거둠
                int have = Math.min(-amount, Items.count(player.getInventory(), Items.like(item)));
                if (have > 0) Items.take(player.getInventory(), Items.like(item), have);
                if (have < -amount) plugin.getLogger().warning(player.getName() + "에게서 #" + waiting.id() + "의 아이템을 " + -amount + "개 중 " + have + "개만 거두었습니다.");
                amount = -have;
            } else {
                give(player, item, amount);
            }
            String id = SnowItem.idOf(item);
            write(player.getUniqueId(), player.getName(), "item", id != null ? id : item.getType().getKey().getKey(), amount, Double.NaN, "undo #" + waiting.id(), waiting.item());
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, player.getName() + "의 되돌리기 #" + waiting.id() + "를 처리하지 못했습니다.", e);
        }
    }

    /** 점검용 */
    public CompletableFuture<Long> count() { return ready(() -> database.query("SELECT COUNT(*) FROM ledger", row -> row.getLong(1))).thenApply(List::getFirst); }

    /** 방금 되돌린 결과를 한 줄로 */
    public static String describe(LedgerUndo result) {
        Map<String, Integer> why = new LinkedHashMap<>();
        result.failed().values().forEach(reason -> why.merge(reason, 1, Integer::sum));
        StringBuilder text = new StringBuilder("되돌림 " + result.done().size());
        if (!result.waiting().isEmpty()) text.append(", 다음 접속 때 ").append(result.waiting().size());
        if (!why.isEmpty()) {
            text.append(", 실패 ").append(result.failed().size()).append(" (");
            text.append(String.join(", ", why.entrySet().stream().map(entry -> entry.getKey() + " " + entry.getValue()).toList())).append(")");
        }
        return text.toString();
    }
}
