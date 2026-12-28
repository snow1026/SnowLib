package io.github.lumpq.snowlib.network;

import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;

/**
 * 모든 서버가 함께 보는 값입니다. 모든 값을 메모리에도 두므로 읽기는 바로 끝나고, 바꾸면 곧 다른 서버에도 보입니다.
 *
 * <pre>{@code
 * SharedMap<Integer> votes = SharedMap.of(plugin, "votes", Integer.class);
 * votes.update("map_desert", old -> old == null ? 1 : old + 1);       // 동시에 바꿔도 하나도 잃지 않음
 * votes.put("event", 1, Duration.ofMinutes(10));                      // 10분 뒤 사라짐
 * votes.onChange((key, value) -> board.refresh());
 * }</pre>
 *
 * <p>서버가 모두 꺼져도 Redis에 남지만, Redis는 보통 저장소가 아니라 잠깐 쓰는 곳입니다. 꼭 남아야 하는 값은 {@link io.github.lumpq.snowlib.data.DataMap#synced()}를 쓰세요.
 * 네트워크를 켜지 않은 서버에서는 메모리에만 있습니다.
 *
 * @param <T> 값의 타입; JSON으로 저장할 수 있어야 함
 */
@SuppressWarnings({"unused", "UnusedReturnValue"})
public interface SharedMap<T> {
    /**
     * 맵을 엽니다. 같은 이름으로 여러 번 열면 같은 맵입니다.
     *
     * @param plugin 소유 플러그인; 모든 서버에서 이름이 같아야 함
     * @param name 맵의 이름
     * @param type 값의 타입
     * @param <T> 값의 타입
     * @return 맵
     */
    static <T> SharedMap<T> of(Plugin plugin, String name, Class<T> type) { return Network.access().map(plugin, name, type); }

    /** {@return 처음 값을 모두 읽으면 완료되는 결과} */
    CompletableFuture<Void> ready();

    /**
     * 값을 가져옵니다.
     *
     * @param key 이름
     * @return 값
     */
    Optional<T> get(String key);

    /** {@return 지금의 모든 값} */
    Map<String, T> all();

    /**
     * 값을 넣습니다.
     *
     * @param key 이름
     * @param value 값
     * @return 모든 서버에 알리면 완료되는 작업
     */
    default CompletableFuture<Void> put(String key, T value) { return put(key, value, null); }

    /**
     * 시간이 지나면 사라지는 값을 넣습니다.
     *
     * @param key 이름
     * @param value 값
     * @param life 남아 있을 시간; {@code null}이면 계속
     * @return 모든 서버에 알리면 완료되는 작업
     */
    CompletableFuture<Void> put(String key, T value, Duration life);

    /**
     * 값을 지웁니다.
     *
     * @param key 이름
     * @return 모든 서버에 알리면 완료되는 작업
     */
    CompletableFuture<Void> remove(String key);

    /**
     * 이전 값을 보고 바꿉니다. 다른 서버가 동시에 바꿨으면 새 값으로 다시 시도하므로 함수가 여러 번 실행될 수 있습니다. 함수는 다른 스레드에서 실행됩니다.
     *
     * @param key 이름
     * @param change 이전 값으로 새 값을 만드는 함수; 값이 없으면 {@code null}을 받고, {@code null}을 돌려주면 지움
     * @return 새 값
     */
    CompletableFuture<Optional<T>> update(String key, UnaryOperator<T> change);

    /**
     * 어느 서버에서든 값이 바뀌면 실행합니다. 전역 스레드에서 실행합니다.
     *
     * @param listener 이름과 새 값을 받을 작업; 지워졌으면 값이 {@code null}
     * @return 이 맵
     */
    SharedMap<T> onChange(BiConsumer<String, T> listener);
}
