package io.github.lumpq.snowlib.content;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * yml과 같은 이름의 설정으로 콘텐츠를 만드는 builder입니다. {@code CustomMob.builder(...)}처럼 각 타입의 메서드로 시작합니다.
 *
 * @param <T> 콘텐츠의 타입
 * @param <B> builder 자신의 타입
 */
public abstract class ContentBuilder<T, B extends ContentBuilder<T, B>> {
    private final Plugin plugin;
    private final String kind;
    private final String name;
    private final Function<String, T> handle;
    private final Map<String, Object> values = new LinkedHashMap<>();

    ContentBuilder(Plugin plugin, String kind, String name, Function<String, T> handle) {
        this.plugin = plugin;
        this.kind = kind;
        this.name = name;
        this.handle = handle;
    }

    @SuppressWarnings("unchecked")
    final B self() { return (B) this; }

    @SuppressWarnings("unchecked")
    final B add(String path, Object... items) {
        ((List<Object>) values.computeIfAbsent(path, key -> new ArrayList<>())).addAll(Arrays.asList(items));
        return self();
    }

    /**
     * 설정 하나를 정합니다.
     *
     * @param path yml의 이름; 하위 설정은 {@code brain.patrol}처럼 점으로 이음
     * @param value 숫자, 글, 참거짓, 목록, 맵, {@link Duration}
     * @return 이 builder
     */
    public B set(String path, Object value) {
        values.put(path, value instanceof Duration time ? (Object) (time.toMillis() / 1000.0) : value);
        return self();
    }

    /**
     * 등록합니다. 같은 플러그인이 같은 이름으로 다시 등록하면 바뀝니다. 플러그인이 꺼지면 사라집니다.
     *
     * @return 등록한 콘텐츠
     * @throws IllegalArgumentException 설정이 잘못된 경우
     * @throws IllegalStateException 다른 플러그인이 같은 ID를 등록한 경우
     */
    public T register() {
        SnowContent content = SnowProvider.get().content();
        content.define(plugin, kind, name, values);
        String id = name.contains(":") ? name : plugin.getName().toLowerCase(java.util.Locale.ROOT) + ":" + name;
        return handle.apply(content.exists(kind, id) ? id : content.resolve(kind, name));
    }

    /**
     * 등록한 콘텐츠를 지웁니다.
     *
     * @param plugin 등록한 플러그인
     * @param kind 종류
     * @param name 이름
     * @return 지웠으면 {@code true}
     */
    static boolean remove(Plugin plugin, String kind, String name) { return SnowProvider.get().content().undefine(plugin, kind, name); }
}
