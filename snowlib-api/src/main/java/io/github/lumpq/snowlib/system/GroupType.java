package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;

/**
 * 파티, 길드, 팀처럼 플레이어를 묶는 방식입니다. yml에서는 {@code content/groups}에 정의합니다. 한 플레이어는 종류마다 하나의 그룹에만 들어갈 수 있습니다.
 *
 * <p>설정: {@code name}, {@code max-members}(수식; {@code group.이름}으로 저장한 숫자를 씀), {@code roles}(높은 역할부터; 역할: 할 수 있는 일 목록), {@code friendly-fire},
 * {@code save}(모두 나가도 유지), {@code invite-time}
 */
public interface GroupType extends SnowEntry {
    /**
     * ID로 그룹 종류를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static GroupType fromId(String id) { return SnowProvider.get().systems().entry(GroupType.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<GroupType> all() { return SnowProvider.get().systems().entries(GroupType.class); }

    /**
     * 코드로 그룹 종류를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@return 높은 순서의 역할} */
    List<String> roles();

    /**
     * 그룹을 만듭니다.
     *
     * @param leader 이끌 플레이어
     * @param name 이름
     * @return 만든 그룹; 이미 같은 종류의 그룹에 있거나 이벤트가 취소되었으면 {@code null}
     */
    Group create(Player leader, String name);

    /**
     * 플레이어가 든 그룹을 찾습니다.
     *
     * @param player 플레이어
     * @return 없으면 {@code null}
     */
    Group of(OfflinePlayer player);

    /** {@return 이 종류의 모든 그룹} */
    List<Group> groups();

    /** {@link GroupType}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<GroupType, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, GroupType.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 최대 인원을 정합니다.
         *
         * @param count 숫자나 수식. {@code "4 + group.level"}처럼 그룹에 저장한 숫자를 쓸 수 있음
         * @return 이 builder
         */
        public Builder maxMembers(Object count) { return set("max-members", count); }

        /**
         * 역할을 추가합니다. 높은 역할부터 부르세요.
         *
         * @param role 역할의 이름
         * @param permissions 할 수 있는 일
         * @return 이 builder
         */
        public Builder role(String role, String... permissions) { return list("roles." + role, (Object[]) permissions); }

        /**
         * 서로 공격할 수 있게 합니다.
         *
         * @return 이 builder
         */
        public Builder friendlyFire() { return set("friendly-fire", true); }

        /**
         * 모두 나가도 유지하고 저장합니다.
         *
         * @return 이 builder
         */
        public Builder persistent() { return set("save", true); }

        /**
         * 초대가 남아 있는 시간을 정합니다.
         *
         * @param time 유지할 시간
         * @return 이 builder
         */
        public Builder inviteTime(Duration time) { return set("invite-time", time); }
    }
}
