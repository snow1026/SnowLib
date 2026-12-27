package io.github.lumpq.snowlib.core.system;

import org.bukkit.plugin.Plugin;

import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/** 다른 플러그인이 추가할 수 있는 종류의 목록 */
final class Extensions<T> {
    private record Entry<T>(Plugin owner, T value) {}

    private final String label;
    private final Map<String, Entry<T>> entries = new ConcurrentHashMap<>();

    Extensions(String label) {
        this.label = label;
    }

    /** @param owner 라이브러리의 기본 종류는 null */
    void put(Plugin owner, String name, T value) {
        if (!name.matches("[A-Za-z0-9_.:/-]+")) throw new IllegalArgumentException(label + " 이름에 쓸 수 없는 글자가 있습니다: " + name);
        entries.compute(name.toLowerCase(Locale.ROOT), (key, old) -> {
            if (old != null && old.owner() != owner) {
                throw new IllegalStateException(label + " '" + name + "'은(는) 이미 " + (old.owner() == null ? "기본으로 있습니다" : old.owner().getName() + " 플러그인이 등록했습니다"));
            }
            return new Entry<>(owner, value);
        });
    }

    /** 없으면 null */
    T get(String name) {
        Entry<T> entry = entries.get(name.toLowerCase(Locale.ROOT));
        return entry == null ? null : entry.value();
    }

    T need(String name) {
        T value = get(name);
        if (value == null) throw new IllegalArgumentException("알 수 없는 " + label + " '" + name + "'. 사용 가능: " + String.join(", ", new TreeSet<>(entries.keySet())));
        return value;
    }

    void forEach(BiConsumer<String, T> action) { entries.forEach((name, entry) -> action.accept(name, entry.value())); }

    Plugin owner(String name) {
        Entry<T> entry = entries.get(name.toLowerCase(Locale.ROOT));
        return entry == null ? null : entry.owner();
    }

    boolean isEmpty() { return entries.isEmpty(); }

    void release(Plugin owner) { entries.values().removeIf(entry -> entry.owner() == owner); }
}
