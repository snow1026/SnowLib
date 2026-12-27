package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;

import java.util.List;

/** 그룹 초대를 다루는 객체입니다. */
public interface GroupAccess {
    /**
     * 받은 초대를 봅니다.
     *
     * @param player 플레이어
     * @return 아직 유효한 초대; 최근 것부터
     */
    List<Group> invites(Player player);

    /**
     * 초대를 받아들입니다.
     *
     * @param player 플레이어
     * @param group 초대한 그룹
     * @return 초대가 없거나 들어갈 수 없으면 {@code false}
     */
    boolean accept(Player player, Group group);

    /**
     * 초대를 거절합니다.
     *
     * @param player 플레이어
     * @param group 초대한 그룹
     */
    void decline(Player player, Group group);

    /**
     * 두 플레이어가 서로 공격할 수 없는 같은 그룹에 있는지 확인합니다.
     *
     * @param first 플레이어
     * @param second 다른 플레이어
     * @return {@code friendly-fire}를 끈 그룹에 함께 있으면 {@code true}
     */
    boolean allied(Player first, Player second);
}
