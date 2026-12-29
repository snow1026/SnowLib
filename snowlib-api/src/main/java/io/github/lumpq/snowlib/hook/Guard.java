package io.github.lumpq.snowlib.hook;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;

/** 땅을 지키는 플러그인 하나입니다. {@link Protection#register}로 등록합니다. */
@FunctionalInterface
public interface Guard {
    /**
     * 플레이어가 이 자리에서 할 수 있는지 정합니다. 자주 불리므로 빨리 끝나야 합니다.
     *
     * @param player 플레이어
     * @param at 자리; 때리는 것이면 맞는 플레이어의 위치
     * @param action 하려는 일
     * @return 막지 않으면 {@code true}
     */
    boolean allows(Player player, Location at, Protection.Action action);

    /**
     * 이 자리에 있는 땅의 이름을 돌려줍니다.
     *
     * @param at 위치
     * @return 이름
     */
    default List<String> regions(Location at) { return List.of(); }
}
