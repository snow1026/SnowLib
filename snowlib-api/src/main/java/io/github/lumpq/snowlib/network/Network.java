package io.github.lumpq.snowlib.network;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * 프록시(Velocity, BungeeCord) 뒤의 여러 서버를 하나처럼 다룹니다.
 *
 * <pre>{@code
 * Network.send(player, "survival");                               // 서버 이동
 * Network.sendToGroup(player, "lobby");                           // 가장 한가한 로비로
 * Network.teleport(player, warp);                                 // 다른 서버의 좌표로
 * Network.message(uuid, "<green>친구가 접속했습니다");             // 어느 서버에 있든
 * Network.player("Steve").ifPresent(found -> ...);                // 어느 서버에 있는지
 * Network.once("daily-reset", Duration.ofMinutes(5), this::reset);  // 서버 중 하나에서만
 * }</pre>
 *
 * <p>{@code config.yml}의 {@code network}에서 켜며 Redis가 필요합니다. 켜지 않은 서버에서는 이 서버만 있는 네트워크처럼 동작하므로 같은 코드를 그대로 쓸 수 있습니다.
 */
@SuppressWarnings({"unused", "UnusedReturnValue"})
public final class Network {
    private Network() {}

    static SnowNetwork access() { return SnowProvider.get().network(); }

    /** {@return config.yml에서 네트워크를 켰는지} */
    public static boolean enabled() { return access().enabled(); }

    /** {@return 지금 다른 서버와 통신할 수 있는지} */
    public static boolean connected() { return access().connected(); }

    // ---- 서버 ----
    /** {@return 이 서버} */
    public static NetworkServer server() { return access().self(); }

    /**
     * 서버를 찾습니다.
     *
     * @param name 서버의 이름
     * @return 연결된 서버
     */
    public static Optional<NetworkServer> server(String name) { return servers().stream().filter(server -> server.name().equalsIgnoreCase(name)).findFirst(); }

    /** {@return 이 서버를 포함해 연결된 서버} */
    public static List<NetworkServer> servers() { return access().servers(); }

    /**
     * 같은 역할의 서버를 찾습니다.
     *
     * @param group config.yml의 {@code network.group}
     * @return 접속자가 적은 순서의 서버
     */
    public static List<NetworkServer> servers(String group) {
        return servers().stream().filter(server -> server.group().equalsIgnoreCase(group)).sorted(Comparator.comparingInt(NetworkServer::players)).toList();
    }

    /**
     * 이 서버의 값을 다른 서버에 알립니다. 진행 중인 맵이나 게임 상태처럼 서버 목록에 보여 줄 값에 씁니다.
     *
     * @param key 이름
     * @param value 값; {@code null}이면 지움
     */
    public static void property(String key, String value) { access().property(key, value); }

    /**
     * 플레이어를 더 받을지 정합니다. 닫아도 {@link #sendToGroup}에서만 빠지고 접속을 막지는 않습니다.
     *
     * @param open 받으면 {@code true}
     */
    public static void open(boolean open) { access().open(open); }

    // ---- 플레이어 ----
    /** {@return 모든 서버의 접속자} */
    public static List<NetworkPlayer> players() { return access().players(); }

    /** {@return 모든 서버의 접속자 수} */
    public static int online() { return players().size(); }

    /**
     * 접속자를 찾습니다.
     *
     * @param player UUID
     * @return 어느 서버에든 접속해 있으면 그 플레이어
     */
    public static Optional<NetworkPlayer> player(UUID player) { return Optional.ofNullable(access().player(player)); }

    /**
     * 이름으로 접속자를 찾습니다.
     *
     * @param name 이름; 대소문자를 가리지 않음
     * @return 어느 서버에든 접속해 있으면 그 플레이어
     */
    public static Optional<NetworkPlayer> player(String name) { return players().stream().filter(player -> player.name().equalsIgnoreCase(name)).findFirst(); }

    /**
     * 플레이어를 다른 서버로 보냅니다. 저장하는 값은 새 서버가 읽기 전에 먼저 저장됩니다.
     *
     * @param player 플레이어
     * @param server 프록시에 등록한 서버의 이름
     * @return 옮겨 가면 {@code true}; 서버가 꺼져 있거나 10초 안에 옮겨 가지 못하면 {@code false}
     */
    public static CompletableFuture<Boolean> send(Player player, String server) { return access().send(player, server, null, null); }

    /**
     * 같은 역할의 서버 중 접속자가 가장 적은 곳으로 보냅니다. 이미 그 역할의 서버에 있으면 다른 서버로 보냅니다.
     *
     * @param player 플레이어
     * @param group config.yml의 {@code network.group}
     * @return 옮겨 가면 {@code true}; 갈 수 있는 서버가 없으면 {@code false}
     */
    public static CompletableFuture<Boolean> sendToGroup(Player player, String group) {
        String here = server().name();
        return servers(group).stream().filter(server -> server.joinable() && !server.name().equals(here)).findFirst()
                .map(server -> send(player, server.name())).orElseGet(() -> CompletableFuture.completedFuture(false));
    }

    /**
     * 어느 서버의 위치로든 옮깁니다.
     *
     * @param player 플레이어
     * @param to 도착할 위치
     * @return 옮겨 가면 {@code true}
     */
    public static CompletableFuture<Boolean> teleport(Player player, NetworkLocation to) { return access().send(player, to.server(), to, null); }

    /**
     * 어느 서버에 있든 다른 플레이어 옆으로 옮깁니다.
     *
     * @param player 옮길 플레이어
     * @param friend 찾아갈 플레이어
     * @return 옮겨 가면 {@code true}; 접속해 있지 않으면 {@code false}
     */
    public static CompletableFuture<Boolean> teleport(Player player, UUID friend) {
        return player(friend).map(found -> access().send(player, found.server(), null, friend)).orElseGet(() -> CompletableFuture.completedFuture(false));
    }

    // ---- 알림 ----
    /**
     * 어느 서버에 있든 글을 보냅니다.
     *
     * @param player 받을 플레이어
     * @param mini MiniMessage 글
     * @return 접속해 있어 보냈으면 {@code true}
     */
    public static CompletableFuture<Boolean> message(UUID player, String mini) { return access().message(player, mini); }

    /**
     * 모든 서버에 알립니다.
     *
     * @param mini MiniMessage 글
     */
    public static void broadcast(String mini) { access().broadcast(mini, null); }

    /**
     * 권한이 있는 사람에게만 모든 서버에서 알립니다. 관리자 채팅에 씁니다.
     *
     * @param mini MiniMessage 글
     * @param permission 권한
     */
    public static void broadcast(String mini, String permission) { access().broadcast(mini, permission); }

    /**
     * 다른 서버의 콘솔로 명령어를 실행합니다. 받는 서버의 config.yml에서 {@code network.remote-commands}를 켜야 합니다.
     *
     * @param server 서버의 이름
     * @param line {@code /}를 뺀 명령어
     * @return 실행했으면 {@code true}
     */
    public static CompletableFuture<Boolean> command(String server, String line) { return access().command(server, line); }

    // ---- 한 서버에서만 ----
    /**
     * 잠금을 얻어 봅니다. 기다리지 않습니다.
     *
     * @param name 이름; 다른 플러그인과 겹치지 않게 플러그인 이름을 앞에 붙일 것
     * @param hold 닫지 않아도 풀리는 시간. 서버가 갑자기 꺼져도 이만큼만 막힘
     * @return 얻었으면 잠금
     */
    public static CompletableFuture<Optional<NetworkLock>> lock(String name, Duration hold) { return access().lock(name, hold); }

    /**
     * 모든 서버가 같은 때에 불러도 한 서버에서만 실행합니다.
     *
     * @param name 작업의 이름
     * @param window 이 시간 안에는 다시 실행하지 않음
     * @param action 전역 스레드에서 실행할 작업
     */
    public static void once(String name, Duration window, Runnable action) { access().once(name, window, action); }
}
