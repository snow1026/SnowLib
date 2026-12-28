package io.github.lumpq.snowlib.data;

import com.google.gson.Gson;
import org.bukkit.plugin.Plugin;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

/**
 * 이름마다 값 하나를 저장하는 맵입니다. 워프, 땅, 상점처럼 플레이어에 속하지 않는 데이터에 씁니다. 전체를 메모리에 두고, 바꿀 때마다 비동기로 저장합니다.
 *
 * <pre>{@code
 * record Warp(String world, double x, double y, double z) {}
 *
 * DataMap<Warp> warps = DataMap.of(plugin, "warps", Warp.class);
 * warps.put("spawn", new Warp("world", 0, 64, 0));
 * }</pre>
 *
 * <p>여러 서버가 같은 MySQL을 쓰는 경우 다른 서버가 바꾼 값은 다시 켤 때 반영됩니다.
 *
 * @param <T> 값의 타입; JSON으로 저장할 수 있어야 함
 */
public final class DataMap<T> {
    private final Plugin plugin;
    private final SnowDatabase database;
    private final Class<T> type;
    private final String table;
    private final Gson gson = new Gson();
    private final Map<String, T> values = new ConcurrentHashMap<>();
    private final java.util.Set<String> removed = ConcurrentHashMap.newKeySet();
    private final CompletableFuture<Void> ready;
    private CompletableFuture<?> last;

    private DataMap(Plugin plugin, SnowDatabase database, String name, Class<T> type) {
        if (!name.matches("[A-Za-z0-9_]{1,32}")) throw new IllegalArgumentException("데이터 이름에는 영문, 숫자, _만 32자까지 쓸 수 있습니다: " + name);
        this.plugin = plugin;
        this.database = database;
        this.type = type;
        this.table = "map_" + name.toLowerCase(Locale.ROOT);
        this.ready = database.update("CREATE TABLE IF NOT EXISTS " + table + " (name VARCHAR(190) PRIMARY KEY, data " + (database.isMysql() ? "MEDIUMTEXT" : "TEXT") + " NOT NULL)")
                .thenCompose(ignored -> database.query("SELECT name, data FROM " + table, row -> Map.entry(row.getString(1), row.getString(2))))
                .thenAccept(rows -> rows.forEach(row -> {
                    if (!removed.contains(row.getKey())) values.putIfAbsent(row.getKey(), gson.fromJson(row.getValue(), type));
                }));
        this.last = ready;
        ready.exceptionally(error -> {
            plugin.getLogger().log(Level.SEVERE, table + "을(를) 불러오지 못했습니다.", error);
            return null;
        });
    }

    /**
     * 플러그인 폴더의 {@code data.db}에 저장하는 맵을 엽니다.
     *
     * @param plugin 소유 플러그인
     * @param name 영문, 숫자, _로 된 이름
     * @param type 값의 타입
     * @param <T> 값의 타입
     * @return 맵
     */
    public static <T> DataMap<T> of(Plugin plugin, String name, Class<T> type) { return of(plugin, SnowDatabase.sqlite(plugin, "data.db"), name, type); }

    /**
     * 정한 저장소에 저장하는 맵을 엽니다.
     *
     * @param plugin 소유 플러그인
     * @param database 저장소
     * @param name 영문, 숫자, _로 된 이름
     * @param type 값의 타입
     * @param <T> 값의 타입
     * @return 맵
     */
    public static <T> DataMap<T> of(Plugin plugin, SnowDatabase database, String name, Class<T> type) { return new DataMap<>(plugin, database, name, type); }

    /** {@return 저장된 값을 모두 불러오면 완료되는 결과} */
    public CompletableFuture<Void> ready() { return ready; }

    /**
     * 값을 가져옵니다.
     *
     * @param key 이름
     * @return 값
     */
    public Optional<T> get(String key) { return Optional.ofNullable(values.get(key)); }

    /**
     * 값이 있는지 확인합니다.
     *
     * @param key 이름
     * @return 있으면 {@code true}
     */
    public boolean contains(String key) { return values.containsKey(key); }

    /** {@return 값의 수} */
    public int size() { return values.size(); }

    /** {@return 모든 값; 바꿀 수 없음} */
    public Map<String, T> all() { return Collections.unmodifiableMap(values); }

    /**
     * 값을 넣고 저장합니다.
     *
     * @param key 이름
     * @param value 값
     */
    public void put(String key, T value) {
        values.put(key, Objects.requireNonNull(value));
        String text = gson.toJson(value, type);
        write("REPLACE INTO " + table + " (name, data) VALUES (?, ?)", key, text);
    }

    /**
     * 값을 바꾸고 저장합니다.
     *
     * @param key 이름
     * @param change 이전 값으로 새 값을 만드는 함수; 없던 이름이면 {@code null}을 받음
     * @return 새 값
     */
    public synchronized T update(String key, UnaryOperator<T> change) {
        T value = Objects.requireNonNull(change.apply(values.get(key)));
        put(key, value);
        return value;
    }

    /**
     * 값을 지웁니다.
     *
     * @param key 이름
     * @return 지운 값
     */
    public Optional<T> remove(String key) {
        T old = values.remove(key);
        if (!ready.isDone()) removed.add(key); // 아직 불러오는 중이면 뒤늦게 되살아나지 않게 함
        if (old != null || !ready.isDone()) write("DELETE FROM " + table + " WHERE name = ?", key);
        return Optional.ofNullable(old);
    }

    /** 같은 이름을 연달아 바꿔도 순서가 지켜지게 하나씩 저장함 */
    private synchronized void write(String sql, Object... args) {
        last = last.handle((value, error) -> null).thenCompose(ignored -> database.update(sql, args)).whenComplete((value, error) -> {
            if (error != null) plugin.getLogger().log(Level.SEVERE, table + "에 저장하지 못했습니다.", error);
        });
    }
}
