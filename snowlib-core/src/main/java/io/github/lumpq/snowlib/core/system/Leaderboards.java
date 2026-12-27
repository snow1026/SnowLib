package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.system.Leaderboard;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** 접속하지 않은 플레이어까지 줄 세우는 순위표. 값은 저장소에, 상위 목록은 메모리에 둠 */
final class Leaderboards implements Listener {
    private static final long PERIOD = 1200;

    record Definition(String name, Formula value, int decimals, int size, boolean lowest, String condition) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));
    private final Map<String, List<Leaderboard.Entry>> tops = new ConcurrentHashMap<>();

    Leaderboards(Systems systems) {
        this.systems = systems;
        systems.bind(Leaderboard.class, "leaderboards", store, Handle::new);
    }

    private Definition parse(ConfigurationSection s) {
        int size = s.getInt("size", 10);
        if (size < 1 || size > 1000) throw new IllegalArgumentException("size는 1부터 1000까지입니다: " + size);
        return new Definition(s.getString("name"), new SettingsImpl(systems, s).number("value", "0"), s.getInt("decimals"), size, s.getBoolean("lowest-first"), s.getString("if"));
    }

    void start() {
        systems.database().update("CREATE TABLE IF NOT EXISTS scores (board VARCHAR(100) NOT NULL, uuid VARCHAR(36) NOT NULL, name VARCHAR(16) NOT NULL, value DOUBLE NOT NULL, PRIMARY KEY (board, uuid))");
        SnowScheduler.of(systems.plugin()).global().runTimer(100, PERIOD, task -> store.ids().forEach(this::refresh));
    }

    private CompletableFuture<?> submit(String id, Player player) {
        Definition board = store.get(id);
        if (board == null || board.condition() != null && !Conditions.test(board.condition(), new ActionContext(player, store.owner(id), null))) return CompletableFuture.completedFuture(null);
        return systems.database().update("REPLACE INTO scores (board, uuid, name, value) VALUES (?, ?, ?, ?)", id, player.getUniqueId().toString(), player.getName(), board.value().eval(player));
    }

    /** 접속자의 값을 적은 뒤 상위 목록을 다시 읽음 */
    private void refresh(String id) {
        List<CompletableFuture<?>> all = new ArrayList<>();
        SnowScheduler scheduler = SnowScheduler.of(systems.plugin());
        for (Player player : Bukkit.getOnlinePlayers()) {
            CompletableFuture<Object> done = new CompletableFuture<>();
            all.add(done.completeOnTimeout(null, 5, java.util.concurrent.TimeUnit.SECONDS));
            scheduler.runOwned(player, () -> submit(id, player).whenComplete((value, error) -> done.complete(null)));
        }
        CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).thenRun(() -> {
            Definition board = store.get(id);
            if (board == null) return;
            systems.database().query("SELECT uuid, name, value FROM scores WHERE board = ? ORDER BY value " + (board.lowest() ? "ASC" : "DESC") + " LIMIT " + board.size(),
                    row -> new Leaderboard.Entry(0, UUID.fromString(row.getString(1)), row.getString(2), row.getDouble(3)), id).thenAccept(rows -> {
                List<Leaderboard.Entry> ranked = new ArrayList<>();
                for (Leaderboard.Entry row : rows) ranked.add(new Leaderboard.Entry(ranked.size() + 1, row.player(), row.name(), row.value()));
                tops.put(id, List.copyOf(ranked));
            });
        });
    }

    /** 저장된 값이 정리되기 전에 마지막 값을 적음 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) { store.ids().forEach(id -> submit(id, event.getPlayer())); }

    List<Leaderboard.Entry> top(String id) { return tops.getOrDefault(id, List.of()); }

    String format(String id, double value) {
        Definition board = store.get(id);
        return Stats.number(value, board == null ? 0 : board.decimals());
    }

    private final class Handle extends BaseEntry implements Leaderboard {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public List<Entry> top() { return Leaderboards.this.top(id()); }

        @Override
        public void refresh() { Leaderboards.this.refresh(id()); }
    }
}
