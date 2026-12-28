package io.github.lumpq.snowlib.core.data;

import com.google.gson.Gson;
import io.github.lumpq.snowlib.core.network.Sessions;
import io.github.lumpq.snowlib.data.PlayerData;
import io.github.lumpq.snowlib.data.SnowDatabase;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

final class PlayerDataImpl<T> implements PlayerData<T>, Listener {
    private static final long LOGIN_LIMIT = 60_000; // 불러온 뒤 접속하지 않은 값을 버리는 시간

    /** 불러온 값 하나 */
    private static final class Entry<T> {
        volatile T value;
        volatile String saved; // 마지막으로 저장한 글; 저장된 적이 없으면 null
        volatile boolean online;
        final long loaded = SnowTime.now();

        Entry(T value, String saved) {
            this.value = value;
            this.saved = saved;
        }
    }

    private final Plugin plugin;
    private final SnowDatabase database;
    private final Supplier<T> defaults;
    private final Function<T, String> writer;
    private final Function<String, T> reader;
    private final String table;
    private final String upsert;
    private final Map<UUID, Entry<T>> entries = new ConcurrentHashMap<>();
    /** 플레이어별로 저장과 불러오기의 순서를 지킴. MySQL은 여러 연결을 써서 순서가 바뀔 수 있음 */
    private final Map<UUID, CompletableFuture<?>> order = new ConcurrentHashMap<>();
    private final CompletableFuture<Integer> ready;
    private final Sessions sessions;
    private final Function<UUID, CompletableFuture<?>> saver = id -> {
        Entry<T> entry = entries().get(id);
        return entry == null ? CompletableFuture.completedFuture(null) : save(id, entry);
    };

    PlayerDataImpl(Sessions sessions, Plugin plugin, String name, Class<T> type, Supplier<T> defaults, SnowDatabase database, Duration autoSave,
                   Function<T, String> writer, Function<String, T> reader) {
        if (!name.matches("[A-Za-z0-9_]{1,32}")) throw new IllegalArgumentException("데이터 이름에는 영문, 숫자, _만 32자까지 쓸 수 있습니다: " + name);
        this.sessions = sessions;
        this.plugin = plugin;
        this.database = database;
        this.defaults = defaults;
        Gson gson = new Gson();
        this.writer = writer != null ? writer : value -> gson.toJson(value, type);
        this.reader = reader != null ? reader : text -> gson.fromJson(text, type);
        this.table = "player_" + name.toLowerCase(Locale.ROOT);
        this.upsert = "INSERT INTO " + table + " (uuid, data, updated) VALUES (?, ?, ?) " + (database.isMysql()
                ? "ON DUPLICATE KEY UPDATE data = VALUES(data), updated = VALUES(updated)"
                : "ON CONFLICT(uuid) DO UPDATE SET data = excluded.data, updated = excluded.updated");
        this.ready = database.update("CREATE TABLE IF NOT EXISTS " + table + " (uuid VARCHAR(36) PRIMARY KEY, data "
                + (database.isMysql() ? "MEDIUMTEXT" : "TEXT") + " NOT NULL, updated BIGINT NOT NULL)");
        sessions.saver(saver);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // 서버가 켜진 채 플러그인을 다시 켠 경우
        for (Player player : Bukkit.getOnlinePlayers()) {
            fetch(player.getUniqueId()).thenAccept(entry -> {
                entry.online = true;
                entries.putIfAbsent(player.getUniqueId(), entry);
            });
        }
        long period = Math.max(20, autoSave.toMillis() / 50);
        SnowScheduler.of(plugin).async().runTimer(period, period, task -> {
            long now = SnowTime.now();
            entries.values().removeIf(entry -> !entry.online && now - entry.loaded > LOGIN_LIMIT);
            saveAll();
        });
    }

    private Map<UUID, Entry<T>> entries() { return entries; }

    // ---- 읽기 ----
    private <R> CompletableFuture<R> ordered(UUID id, Supplier<CompletableFuture<R>> work) {
        CompletableFuture<R> result = new CompletableFuture<>();
        order.compute(id, (key, before) -> {
            CompletableFuture<?> first = before == null ? ready : before;
            first.handle((value, error) -> null).thenCompose(ignored -> work.get()).whenComplete((value, error) -> {
                if (error == null) result.complete(value);
                else result.completeExceptionally(error);
            });
            return result;
        });
        result.whenComplete((value, error) -> order.remove(id, result));
        return result;
    }

    private CompletableFuture<Entry<T>> fetch(UUID id) {
        return ordered(id, () -> database.first("SELECT data FROM " + table + " WHERE uuid = ?", row -> row.getString(1), id).thenApply(found -> {
            if (found.isEmpty()) return new Entry<>(defaults.get(), null);
            T value = reader.apply(found.get());
            if (value == null) throw new IllegalStateException("저장된 데이터가 비어 있습니다: " + id);
            return new Entry<>(value, found.get());
        }));
    }

    private CompletableFuture<Integer> write(UUID id, String text) {
        return ordered(id, () -> database.update(upsert, id, text, SnowTime.now()));
    }

    // ---- API ----
    @Override
    public T get(Player player) { return entry(player).value; }

    private Entry<T> entry(Player player) {
        Entry<T> entry = entries.get(player.getUniqueId());
        if (entry == null) throw new IllegalStateException(player.getName() + "의 데이터를 아직 불러오지 못했습니다.");
        return entry;
    }

    @Override
    public Optional<T> get(UUID player) {
        Entry<T> entry = entries.get(player);
        return entry == null ? Optional.empty() : Optional.of(entry.value);
    }

    @Override
    public T update(Player player, UnaryOperator<T> change) { return change(entry(player), change); }

    private T change(Entry<T> entry, UnaryOperator<T> change) {
        synchronized (entry) {
            T next = change.apply(entry.value);
            if (next == null) throw new IllegalArgumentException("새 값이 null입니다.");
            return entry.value = next;
        }
    }

    @Override
    public CompletableFuture<T> load(UUID player) {
        Entry<T> entry = entries.get(player);
        if (entry != null && sessions.writable(player)) return CompletableFuture.completedFuture(entry.value);
        return sessions.fresh(player).thenCompose(ignored -> fetch(player)).thenApply(found -> found.value);
    }

    @Override
    public CompletableFuture<T> edit(UUID player, UnaryOperator<T> change) {
        Entry<T> entry = entries.get(player);
        if (entry != null && sessions.writable(player)) {
            T value = change(entry, change);
            return save(player, entry).thenApply(ignored -> value);
        }
        return sessions.borrow(player, () -> ordered(player, () -> database.first("SELECT data FROM " + table + " WHERE uuid = ?", row -> row.getString(1), player).thenCompose(found -> {
            T value = change(new Entry<>(found.isEmpty() ? defaults.get() : reader.apply(found.get()), null), change);
            Entry<T> joined = entries.get(player);
            if (joined != null && !sessions.guarded()) return CompletableFuture.failedFuture(new IllegalStateException("그 사이 플레이어가 접속했습니다. 다시 시도하세요: " + player));
            return database.update(upsert, player, writer.apply(value), SnowTime.now()).thenApply(ignored -> value);
        })));
    }

    /** 바뀌지 않았으면 저장하지 않음 */
    private CompletableFuture<?> save(UUID id, Entry<T> entry) {
        if (!sessions.writable(id)) return CompletableFuture.completedFuture(null); // 다른 서버로 넘긴 값
        String text;
        synchronized (entry) {
            text = writer.apply(entry.value);
            if (text.equals(entry.saved)) return CompletableFuture.completedFuture(null);
        }
        return write(id, text).thenAccept(ignored -> entry.saved = text);
    }

    @Override
    public CompletableFuture<Void> saveAll() {
        List<CompletableFuture<?>> all = new ArrayList<>();
        entries.forEach((id, entry) -> {
            if (!entry.online) return;
            try {
                all.add(save(id, entry));
            } catch (RuntimeException e) { // 저장하는 동안 다른 스레드가 목록을 바꾼 경우 등. 다음에 다시 저장함
                plugin.getLogger().log(Level.WARNING, "플레이어 데이터를 저장하지 못했습니다: " + id, e);
            }
        });
        return CompletableFuture.allOf(all.toArray(CompletableFuture[]::new));
    }

    // ---- 접속 ----
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        try {
            sessions.enter(event.getUniqueId()); // 이전 서버가 저장을 마칠 때까지 기다림
            Entry<T> loaded = fetch(event.getUniqueId()).get(15, TimeUnit.SECONDS);
            entries.compute(event.getUniqueId(), (id, old) -> old != null && old.online ? old : loaded); // 같은 계정이 이미 접속 중이면 그 값이 최신임
        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            // 기본값으로 접속시키면 나갈 때 원래 데이터를 덮어쓰게 됨
            plugin.getLogger().log(Level.SEVERE, event.getName() + "의 데이터를 불러오지 못해 접속을 막았습니다.", e);
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, "데이터를 불러오지 못했습니다. 잠시 뒤 다시 접속해 주세요.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Entry<T> entry = entries.get(id);
        if (entry != null) entry.online = true;
        else plugin.getLogger().severe(event.getPlayer().getName() + "의 데이터가 준비되지 않은 채 접속했습니다.");
    }

    /** 같은 계정으로 다시 접속해 이전 접속이 끊기는 중이면 값을 버리지 않고 이어서 씀 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Entry<T> entry = entries.get(id);
        if (entry == null) return;
        save(id, entry).whenComplete((ignored, error) -> {
            if (error != null) plugin.getLogger().log(Level.SEVERE, event.getPlayer().getName() + "의 데이터를 저장하지 못했습니다.", error);
        });
        Entry<T> waiting = new Entry<>(entry.value, entry.saved);
        entries.replace(id, entry, waiting);
        // 로그인 절차가 끝나지 않은 새 접속이 이 값을 쓸 수 있게 잠깐 남겨 둠
        SnowScheduler.of(plugin).async().runLater(100, () -> {
            if (!waiting.online) entries.remove(id, waiting);
        });
    }

    /** 서버 종료나 플러그인 비활성화. 저장소를 닫기 전에 남은 값을 모두 저장함 */
    void close() {
        try {
            saveAll().get(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            plugin.getLogger().log(Level.SEVERE, "플레이어 데이터를 모두 저장하지 못했습니다.", e);
        }
        sessions.removeSaver(saver);
    }
}
