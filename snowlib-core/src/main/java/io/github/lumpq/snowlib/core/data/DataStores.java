package io.github.lumpq.snowlib.core.data;

import io.github.lumpq.snowlib.core.network.Sessions;
import io.github.lumpq.snowlib.data.PlayerData;
import io.github.lumpq.snowlib.data.SnowDatabase;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

/** 플러그인이 연 저장소를 기억했다가 비활성화될 때 저장하고 닫음 */
public final class DataStores {
    private record Owned<T>(Plugin owner, T value) {}

    private final Sessions sessions;

    public DataStores(Sessions sessions) {
        this.sessions = sessions;
    }

    private final Map<String, Owned<SqlDatabase>> databases = new ConcurrentHashMap<>();
    private final List<Owned<PlayerDataImpl<?>>> players = new CopyOnWriteArrayList<>();

    public SnowDatabase sqlite(Plugin plugin, String file) {
        Path root = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
        Path path = root.resolve(file).normalize();
        if (!path.startsWith(root)) throw new IllegalArgumentException("플러그인 폴더 안의 파일만 열 수 있습니다: " + file);
        return databases.computeIfAbsent(path.toString(), key -> {
            try {
                Files.createDirectories(path.getParent());
            } catch (IOException e) {
                throw new IllegalStateException("저장소 폴더를 만들 수 없습니다: " + path.getParent(), e);
            }
            return new Owned<>(plugin, SqlDatabase.sqlite(plugin, key));
        }).value();
    }

    public SnowDatabase mysql(Plugin plugin, String host, int port, String database, String user, String password) {
        return databases.computeIfAbsent(plugin.getName() + " " + user + "@" + host + ":" + port + "/" + database,
                key -> new Owned<>(plugin, SqlDatabase.mysql(plugin, host, port, database, user, password))).value();
    }

    public <T> PlayerData<T> players(Plugin plugin, String name, Class<T> type, Supplier<T> defaults, SnowDatabase database, Duration autoSave,
                                     Function<T, String> writer, Function<String, T> reader) {
        PlayerDataImpl<T> data = new PlayerDataImpl<>(sessions, plugin, name, type, defaults, database, autoSave, writer, reader);
        players.add(new Owned<>(plugin, data));
        return data;
    }

    public Set<Plugin> owners() {
        Set<Plugin> result = new HashSet<>();
        databases.values().forEach(entry -> result.add(entry.owner()));
        players.forEach(entry -> result.add(entry.owner()));
        return result;
    }

    public void release(Plugin owner) {
        players.removeIf(entry -> {
            if (entry.owner() != owner) return false;
            entry.value().close();
            return true;
        });
        databases.values().removeIf(entry -> {
            if (entry.owner() != owner) return false;
            entry.value().close();
            return true;
        });
    }
}
