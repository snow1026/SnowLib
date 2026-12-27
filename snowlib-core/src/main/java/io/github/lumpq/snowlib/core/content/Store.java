package io.github.lumpq.snowlib.core.content;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/** yml로 정의하는 콘텐츠 한 종류를 ID별로 보관함 */
public final class Store<T> {
    private final Map<String, ContentImpl.Owned<T>> entries = new ConcurrentHashMap<>();
    private final BiFunction<String, ConfigurationSection, T> parser;
    private final BiConsumer<String, T> added;
    private final Consumer<String> removed;

    /**
     * @param added 등록하거나 바꾼 뒤에 호출
     * @param removed 지운 뒤에 호출
     */
    public Store(BiFunction<String, ConfigurationSection, T> parser, BiConsumer<String, T> added, Consumer<String> removed) {
        this.parser = parser;
        this.added = added;
        this.removed = removed;
    }

    public Store(BiFunction<String, ConfigurationSection, T> parser) { this(parser, (id, value) -> {}, id -> {}); }

    /** @return 등록을 취소하는 방법 */
    public Runnable load(Plugin owner, String id, String name, ConfigurationSection section) {
        ContentImpl.Owned<T> entry = new ContentImpl.Owned<>(owner, parser.apply(name, section));
        entries.compute(id, (key, old) -> {
            if (old != null && old.owner() != owner) throw new IllegalStateException("'" + id + "'는 이미 " + old.owner().getName() + " 플러그인이 등록함");
            return entry;
        });
        added.accept(id, entry.value());
        return () -> {
            if (entries.remove(id, entry)) removed.accept(id);
        };
    }

    public void release(Plugin owner) {
        entries.forEach((id, entry) -> {
            if (entry.owner() == owner && entries.remove(id, entry)) removed.accept(id);
        });
    }

    /** 없으면 null */
    public T get(String id) {
        ContentImpl.Owned<T> entry = entries.get(id);
        return entry == null ? null : entry.value();
    }

    /** 액션을 실행할 때 기준이 되는 플러그인. 없으면 null */
    public Plugin owner(String id) {
        ContentImpl.Owned<T> entry = entries.get(id);
        return entry == null ? null : entry.owner();
    }

    public boolean isEmpty() { return entries.isEmpty(); }

    public void forEach(BiConsumer<String, T> action) { entries.forEach((id, entry) -> action.accept(id, entry.value())); }

    public List<String> ids() { return entries.keySet().stream().sorted().toList(); }
}
