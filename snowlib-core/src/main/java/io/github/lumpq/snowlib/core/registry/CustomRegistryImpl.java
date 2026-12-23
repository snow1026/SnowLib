package io.github.lumpq.snowlib.core.registry;

import io.github.lumpq.snowlib.registry.CustomRegistry;
import io.github.lumpq.snowlib.registry.RegistrySerializer;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.function.Function;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

@SuppressWarnings("unused")
public final class CustomRegistryImpl<T> extends BaseRegistry<T> implements CustomRegistry<T> {
    private static final class Storage<V> {
        final File file;
        final RegistrySerializer<V> serializer;
        SnowTask autoSave;

        Storage(File file, RegistrySerializer<V> serializer) {
            this.file = file;
            this.serializer = serializer;
        }
    }

    private final Function<Plugin, SnowScheduler> schedulers;
    private final Map<Plugin, Storage<T>> storages = new ConcurrentHashMap<>();

    public CustomRegistryImpl(String id, Class<T> type, Function<T, String> keyOf,
                              Function<Plugin, SnowScheduler> schedulers) {
        super(id, type, keyOf, false);
        this.schedulers = schedulers;
    }

    @Override
    public void register(Plugin owner, String key, T value) {
        put(owner, key, value);
    }

    @Override
    public CustomRegistry<T> persist(Plugin owner, String fileName, RegistrySerializer<T> serializer) {
        Storage<T> storage = new Storage<>(new File(owner.getDataFolder(), fileName), serializer);
        storages.put(owner, storage);
        load(owner, storage);
        return this;
    }

    @Override
    public CustomRegistry<T> autoSave(Plugin owner, int ticks) {
        Storage<T> storage = storageOf(owner);
        if (storage.autoSave != null) storage.autoSave.cancel();
        storage.autoSave = schedulers.apply(owner).global().runTimer(ticks, ticks, task -> write(owner, true));
        return this;
    }

    @Override
    public void save(Plugin owner) {
        write(owner, false);
    }

    @Override
    public void saveAll() {
        storages.keySet().forEach(owner -> write(owner, false));
    }

    @Override
    public void releaseAll(Plugin owner) {
        if (storages.containsKey(owner)) {
            write(owner, false);
            storages.remove(owner);
        }
        super.releaseAll(owner);
    }

    private Storage<T> storageOf(Plugin owner) {
        Storage<T> storage = storages.get(owner);
        if (storage == null) throw new IllegalStateException("persist(...)를 먼저 호출하세요.");
        return storage;
    }

    private void load(Plugin owner, Storage<T> storage) {
        if (!storage.file.exists()) return;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        try {
            yaml.load(storage.file);
        } catch (IOException | InvalidConfigurationException e) {
            File broken = new File(storage.file.getParentFile(), storage.file.getName() + ".broken");
            boolean renamed = storage.file.renameTo(broken);
            String message = storage.file.getName() + " 읽기 실패. ";
            message += renamed ? broken.getName() + "로 옮겼습니다." : broken.getName() + "로 옮기지 못했습니다.";
            owner.getLogger().log(Level.SEVERE, message, e);
            return;
        }
        ConfigurationSection entries = yaml.getConfigurationSection("entries");
        if (entries == null) return;
        for (String key : entries.getKeys(false)) {
            ConfigurationSection section = entries.getConfigurationSection(key);
            if (section == null) continue;
            try {
                put(owner, key, storage.serializer.deserialize(toMap(section)));
            } catch (RuntimeException e) {
                owner.getLogger().log(Level.WARNING, storage.file.getName() + "의 '" + key + "' 항목을 건너뜁니다.", e);
            }
        }
    }

    private void write(Plugin owner, boolean async) {
        Storage<T> storage = storages.get(owner);
        if (storage == null) return;
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('/');
        ConfigurationSection root = yaml.createSection("entries");
        for (Map.Entry<String, Entry<T>> e : entries.entrySet()) {
            if (e.getValue().owner() != owner) continue;
            root.createSection(e.getKey(), storage.serializer.serialize(e.getValue().value()));
        }
        String text = yaml.saveToString();
        Runnable task = () -> writeFile(owner, storage.file, text);
        if (async) schedulers.apply(owner).async().run(task);
        else task.run();
    }

    private static void writeFile(Plugin owner, File file, String text) {
        synchronized (file.getPath().intern()) {
            try {
                Files.createDirectories(file.toPath().getParent());
                Path temp = file.toPath().resolveSibling(file.getName() + ".tmp");
                Files.writeString(temp, text, StandardCharsets.UTF_8);
                try {
                    Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                owner.getLogger().log(Level.SEVERE, file.getName() + " 저장 실패", e);
            }
        }
    }

    private static Map<String, Object> toMap(ConfigurationSection section) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            Object value = section.get(key);
            map.put(key, value instanceof ConfigurationSection child ? toMap(child) : value);
        }
        return map;
    }
}
