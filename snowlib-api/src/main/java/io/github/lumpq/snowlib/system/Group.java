package io.github.lumpq.snowlib.system;

import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 만들어진 그룹 하나입니다. 해체된 뒤에는 {@link #exists()}가 {@code false}가 됩니다. */
public interface Group {
    /** {@return 그룹마다 다른 ID} */
    UUID id();

    /** {@return 그룹의 종류} */
    GroupType type();

    /** {@return 이름} */
    String name();

    /**
     * 이름을 바꿉니다.
     *
     * @param name 새 이름
     */
    void name(String name);

    /** {@return 해체되지 않았는지} */
    boolean exists();

    /** {@return 구성원의 UUID와 역할} */
    Map<UUID, String> members();

    /** {@return 이 서버에 접속 중인 구성원} */
    List<Player> online();

    /** {@return 어느 서버에든 접속 중인 구성원} */
    List<io.github.lumpq.snowlib.network.NetworkPlayer> connected();

    /** {@return 가장 높은 역할을 가진 구성원} */
    UUID leader();

    /** {@return 최대 인원} */
    int maxMembers();

    /**
     * 역할을 확인합니다.
     *
     * @param player 플레이어
     * @return 구성원이 아니면 {@code null}
     */
    String role(OfflinePlayer player);

    /**
     * 역할을 바꿉니다. 가장 높은 역할을 주면 이전 사람은 그다음 역할이 됩니다.
     *
     * @param player 플레이어
     * @param role yml에 적은 역할
     */
    void role(OfflinePlayer player, String role);

    /**
     * 역할이 어떤 일을 할 수 있는지 확인합니다. 가장 높은 역할은 모두 할 수 있습니다.
     *
     * @param player 플레이어
     * @param permission {@code invite}, {@code kick}처럼 yml에 적은 이름
     * @return 할 수 있으면 {@code true}
     */
    boolean can(OfflinePlayer player, String permission);

    /**
     * 초대합니다. {@link GroupAccess#accept}로 들어옵니다.
     *
     * @param player 초대할 플레이어
     */
    void invite(Player player);

    /**
     * 다른 서버에 있는 플레이어도 초대합니다. 초대받은 플레이어의 서버에서 {@link GroupEvent.Type#INVITE}가 호출되므로 거기서 안내를 보내세요.
     *
     * @param player 초대할 플레이어
     * @return 어느 서버에든 접속해 있으면 {@code true}
     */
    boolean invite(UUID player);

    /**
     * 바로 넣습니다.
     *
     * @param player 플레이어
     * @return 가득 찼거나 같은 종류의 그룹에 이미 있거나 이벤트가 취소되었으면 {@code false}
     */
    boolean add(Player player);

    /**
     * 내보냅니다. 이끌던 사람이 나가면 다음 역할의 사람이 이어받고, 아무도 남지 않으면 해체됩니다.
     *
     * @param player 플레이어
     */
    void remove(OfflinePlayer player);

    /** 해체합니다. */
    void disband();

    /**
     * 접속 중인 구성원에게 메시지를 보냅니다.
     *
     * @param mini MiniMessage 글
     */
    void broadcast(String mini);

    /**
     * 그룹에 저장한 값을 읽습니다. 길드 레벨, 공지, 창고 단계 같은 값을 직접 정해 씁니다.
     *
     * @param key 이름
     * @param def 없을 때의 값
     * @return 값
     */
    String get(String key, String def);

    /**
     * 그룹에 값을 저장합니다.
     *
     * @param key 이름
     * @param value 값; {@code null}이면 지움
     */
    void set(String key, String value);
}
