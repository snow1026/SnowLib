package io.github.lumpq.snowlib.network;

import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 다른 서버의 같은 플러그인과 주고받는 통로입니다. 값은 JSON으로 보냅니다.
 *
 * <pre>{@code
 * record Notice(String title, int minutes) {}
 *
 * NetChannel<Notice> notices = NetChannel.of(plugin, "notice", Notice.class);
 * notices.listen((notice, server) -> Bukkit.broadcastMessage(notice.title()));
 * notices.sendAll(new Notice("점검", 10));      // 이 서버를 포함한 모든 서버
 *
 * NetChannel<String> stock = NetChannel.of(plugin, "stock", String.class);
 * stock.answer(Integer.class, item -> CompletableFuture.completedFuture(count(item)));
 * stock.ask("survival", "diamond", Integer.class).thenAccept(count -> ...);
 * }</pre>
 *
 * <p>네트워크를 켜지 않은 서버에서는 이 서버 안에서만 오갑니다. 연결이 끊긴 동안 보낸 것은 다시 보내지 않으므로, 잃으면 안 되는 값은 데이터베이스에 저장하세요.
 *
 * @param <T> 보내는 값의 타입; record를 권장
 */
@SuppressWarnings({"unused", "UnusedReturnValue"})
public interface NetChannel<T> {
    /**
     * 통로를 엽니다. 같은 이름으로 여러 번 열어도 됩니다.
     *
     * @param plugin 소유 플러그인; 모든 서버에서 이름이 같아야 함
     * @param name 통로의 이름
     * @param type 보내는 값의 타입
     * @param <T> 보내는 값의 타입
     * @return 통로
     */
    static <T> NetChannel<T> of(Plugin plugin, String name, Class<T> type) { return Network.access().channel(plugin, name, type); }

    /**
     * 받았을 때 할 일을 추가합니다. 전역 스레드에서 실행합니다.
     *
     * @param handler 값과 보낸 서버의 이름을 받을 작업
     * @return 이 통로
     */
    NetChannel<T> listen(BiConsumer<T, String> handler);

    /**
     * {@link #ask}에 답합니다. 전역 스레드에서 실행하며 통로마다 하나만 정할 수 있습니다.
     *
     * @param reply 답의 타입
     * @param handler 물어본 값으로 답을 구하는 함수
     * @param <R> 답의 타입
     * @return 이 통로
     */
    <R> NetChannel<T> answer(Class<R> reply, Function<T, CompletableFuture<R>> handler);

    /**
     * 다른 모든 서버에 보냅니다.
     *
     * @param value 보낼 값
     * @return 보내면 완료되는 작업
     */
    CompletableFuture<Void> send(T value);

    /**
     * 이 서버를 포함한 모든 서버에 보냅니다.
     *
     * @param value 보낼 값
     * @return 보내면 완료되는 작업
     */
    CompletableFuture<Void> sendAll(T value);

    /**
     * 서버 하나에 보냅니다.
     *
     * @param server 서버의 이름
     * @param value 보낼 값
     * @return 그 서버가 연결되어 있어 받았으면 {@code true}
     */
    CompletableFuture<Boolean> sendTo(String server, T value);

    /**
     * 서버 하나에 물어보고 답을 기다립니다. 5초 안에 답이 없으면 실패합니다.
     *
     * @param server 서버의 이름
     * @param value 물어볼 값
     * @param reply 답의 타입
     * @param <R> 답의 타입
     * @return 답
     */
    default <R> CompletableFuture<R> ask(String server, T value, Class<R> reply) { return ask(server, value, reply, Duration.ofSeconds(5)); }

    /**
     * 서버 하나에 물어보고 답을 기다립니다.
     *
     * @param server 서버의 이름
     * @param value 물어볼 값
     * @param reply 답의 타입
     * @param timeout 기다릴 시간
     * @param <R> 답의 타입
     * @return 답; 서버가 없거나 늦으면 실패
     */
    <R> CompletableFuture<R> ask(String server, T value, Class<R> reply, Duration timeout);
}
