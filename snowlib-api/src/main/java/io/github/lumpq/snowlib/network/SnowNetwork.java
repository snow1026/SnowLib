package io.github.lumpq.snowlib.network;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** 네트워크 기능의 구현입니다. 보통 {@link Network}, {@link NetChannel}, {@link SharedMap}을 쓰세요. */
public interface SnowNetwork {
    /** {@return config.yml에서 네트워크를 켰는지} */
    boolean enabled();

    /** {@return 지금 다른 서버와 통신할 수 있는지} */
    boolean connected();

    /** {@return 이 서버} */
    NetworkServer self();

    /** {@return 이 서버를 포함해 연결된 서버} */
    List<NetworkServer> servers();

    /** {@return 모든 서버의 접속자} */
    List<NetworkPlayer> players();

    /**
     * 접속자를 찾습니다.
     *
     * @param player UUID
     * @return 접속자; 어디에도 없으면 {@code null}
     */
    NetworkPlayer player(UUID player);

    /**
     * 이 서버의 값을 다른 서버에 알립니다.
     *
     * @param key 이름
     * @param value 값; {@code null}이면 지움
     */
    void property(String key, String value);

    /**
     * 플레이어를 더 받을지 정합니다.
     *
     * @param open 받으면 {@code true}
     */
    void open(boolean open);

    /**
     * 플레이어를 다른 서버로 보냅니다.
     *
     * @param player 플레이어
     * @param server 서버의 이름
     * @param to 도착한 뒤의 위치; 정하지 않으면 {@code null}
     * @param friend 도착한 뒤 옆으로 갈 플레이어; 정하지 않으면 {@code null}
     * @return 옮겨 가면 {@code true}
     */
    CompletableFuture<Boolean> send(Player player, String server, NetworkLocation to, UUID friend);

    /**
     * 어느 서버에 있든 글을 보냅니다.
     *
     * @param player 받을 플레이어
     * @param mini MiniMessage 글
     * @return 접속해 있어 보냈으면 {@code true}
     */
    CompletableFuture<Boolean> message(UUID player, String mini);

    /**
     * 모든 서버에 알립니다.
     *
     * @param mini MiniMessage 글
     * @param permission 받을 사람의 권한; 모두에게면 {@code null}
     */
    void broadcast(String mini, String permission);

    /**
     * 다른 서버의 콘솔로 명령어를 실행합니다.
     *
     * @param server 서버의 이름
     * @param line {@code /}를 뺀 명령어
     * @return 실행했으면 {@code true}; 그 서버가 허용하지 않으면 {@code false}
     */
    CompletableFuture<Boolean> command(String server, String line);

    /**
     * 잠금을 얻어 봅니다.
     *
     * @param name 이름
     * @param hold 닫지 않아도 풀리는 시간
     * @return 얻었으면 잠금
     */
    CompletableFuture<Optional<NetworkLock>> lock(String name, Duration hold);

    /**
     * 여러 서버 중 하나에서만 실행합니다.
     *
     * @param name 작업의 이름
     * @param window 이 시간 안에는 다시 실행하지 않음
     * @param action 전역 스레드에서 실행할 작업
     */
    void once(String name, Duration window, Runnable action);

    /**
     * 통로를 엽니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @param type 값의 타입
     * @param <T> 값의 타입
     * @return 통로
     */
    <T> NetChannel<T> channel(Plugin plugin, String name, Class<T> type);

    /**
     * 함께 보는 맵을 엽니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @param type 값의 타입
     * @param <T> 값의 타입
     * @return 맵
     */
    <T> SharedMap<T> map(Plugin plugin, String name, Class<T> type);
}
