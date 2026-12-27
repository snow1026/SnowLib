package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * yml과 같은 이름의 설정으로 항목을 만드는 builder입니다. yml에서 쓸 수 있는 설정은 모두 코드에서도 쓸 수 있습니다.
 *
 * <pre>{@code
 * Ability.builder(plugin, "fire_slash")
 *         .set("cost.mana", "20 + level * 2")
 *         .set("cooldown", "8 - stat.haste * 0.05")
 *         .set("target", Targets.cone(5, 90))
 *         .effects("effects", Effects.damage("fire", "stat.strength * 1.8"), context -> ...)
 *         .register();
 * }</pre>
 *
 * @param <T> 항목의 타입
 */
public final class EntryBuilder<T extends SnowEntry> {
    private final Plugin plugin;
    private final Class<T> type;
    private final String name;
    private final Map<String, Object> values = new LinkedHashMap<>();

    /**
     * 보통은 {@code Stat.builder(...)}처럼 각 타입의 메서드로 만듭니다.
     *
     * @param plugin 소유 플러그인; 비활성화되면 항목도 사라짐
     * @param type 항목의 타입
     * @param name 이름; ID는 {@code 플러그인이름:이름}이 됨
     */
    public EntryBuilder(Plugin plugin, Class<T> type, String name) {
        this.plugin = plugin;
        this.type = type;
        this.name = name;
    }

    /**
     * 설정 하나를 정합니다.
     *
     * @param path yml의 이름; 하위 설정은 {@code cost.mana}처럼 점으로 이음
     * @param value 숫자, 글, 참거짓, 목록, 맵, {@link Effect}, {@link Targeter}
     * @return 이 builder
     */
    public EntryBuilder<T> set(String path, Object value) {
        values.put(path, value);
        return this;
    }

    /**
     * 목록 설정을 정합니다.
     *
     * @param path yml의 이름
     * @param items 목록의 값
     * @return 이 builder
     */
    public EntryBuilder<T> list(String path, Object... items) {
        values.put(path, List.of(items));
        return this;
    }

    /**
     * 효과 목록에 효과를 추가합니다. 람다로 직접 만든 효과와 {@link Effects}의 효과를 섞을 수 있습니다.
     *
     * @param path {@code effects}, {@code tick}처럼 효과를 받는 설정의 이름
     * @param effects 차례로 실행할 효과
     * @return 이 builder
     */
    @SuppressWarnings("unchecked")
    public EntryBuilder<T> effects(String path, Effect... effects) {
        ((List<Object>) values.computeIfAbsent(path, key -> new ArrayList<>())).addAll(Arrays.asList(effects));
        return this;
    }

    /**
     * 항목을 등록합니다. 같은 플러그인이 같은 이름으로 다시 등록하면 바뀝니다.
     *
     * @return 등록한 항목
     * @throws IllegalArgumentException 설정이 잘못된 경우
     * @throws IllegalStateException 다른 플러그인이 같은 ID를 등록했거나 {@code systems.enabled}가 꺼진 경우
     */
    public T register() { return SnowProvider.get().systems().register(plugin, type, name, values); }
}
