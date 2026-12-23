package io.github.lumpq.snowlib.core.registry;

import io.github.lumpq.snowlib.registry.SnowRegistry;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

public abstract class BaseRegistry<T> implements SnowRegistry<T> {
    protected record Entry<V>(Plugin owner, V value) {}

    private final String id;
    private final Class<T> type;
    private final Function<T, String> keyOf;
    private final boolean scoped;
    protected final Map<String, Entry<T>> entries = new ConcurrentHashMap<>();

    protected BaseRegistry(String id, Class<T> type, Function<T, String> keyOf, boolean scoped) {
        this.id = id;
        this.type = type;
        this.keyOf = keyOf;
        this.scoped = scoped;
    }

    @Override public String id() { return id; }

    @Override public Class<T> type() { return type; }

    @Override
    public void register(Plugin owner, T value) {
        put(owner, keyOf.apply(value), value);
    }

    protected void put(Plugin owner, String key, T value) {
        String full = qualify(owner, key);
        Entry<T> old = entries.get(full);
        if (old != null && old.owner() != owner) {
            throw new IllegalStateException(id + " '" + full + "'는 이미 "
                    + old.owner().getName() + " 플러그인이 등록함");
        }
        if (old != null) remove(full);
        entries.put(full, new Entry<>(owner, value));
        added(owner, full, value);
    }

    @Override
    public Optional<T> get(String key) {
        Entry<T> entry = entries.get(normalize(key));
        return entry == null ? Optional.empty() : Optional.of(entry.value());
    }

    @Override
    public Collection<T> values() {
        return entries.values().stream().map(Entry::value).toList();
    }

    @Override public Set<String> keys() { return Set.copyOf(entries.keySet()); }

    @Override public boolean contains(String key) { return entries.containsKey(normalize(key)); }

    @Override
    public Optional<Plugin> owner(String key) {
        Entry<T> entry = entries.get(normalize(key));
        return entry == null ? Optional.empty() : Optional.of(entry.owner());
    }

    @Override public boolean unregister(String key) { return remove(normalize(key)); }

    public void releaseAll(Plugin owner) {
        entries.entrySet().stream()
                .filter(e -> e.getValue().owner() == owner)
                .map(Map.Entry::getKey)
                .toList()
                .forEach(this::remove);
    }

    public Set<Plugin> owners() {
        return entries.values().stream().map(Entry::owner).collect(Collectors.toSet());
    }

    protected boolean remove(String full) {
        Entry<T> entry = entries.remove(full);
        if (entry == null) return false;
        removed(full, entry.value());
        return true;
    }

    protected String qualify(Plugin owner, String key) {
        String base = normalize(key);
        return scoped ? owner.getName().toLowerCase(Locale.ROOT) + ":" + base : base;
    }

    protected static String normalize(String key) {
        return key.toLowerCase(Locale.ROOT);
    }

    protected void added(Plugin owner, String key, T value) {}

    protected void removed(String key, T value) {}
}
