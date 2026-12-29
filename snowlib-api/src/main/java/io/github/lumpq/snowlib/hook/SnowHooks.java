package io.github.lumpq.snowlib.hook;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.UUID;

/** 다른 플러그인과의 연동 구현입니다. 보통 {@link Protection}과 {@link Bedrock}을 쓰세요. */
public interface SnowHooks {
    /**
     * 할 수 있는지 확인합니다.
     *
     * @param player 플레이어
     * @param at 자리
     * @param action 하려는 일
     * @return 아무도 막지 않으면 {@code true}
     */
    boolean allows(Player player, Location at, Protection.Action action);

    /**
     * 자리에 있는 땅의 이름을 구합니다.
     *
     * @param at 위치
     * @return SnowLibrary의 구역과 다른 플러그인의 땅
     */
    List<String> regions(Location at);

    /**
     * 땅을 지키는 플러그인을 더합니다.
     *
     * @param plugin 소유 플러그인; 꺼지면 함께 빠짐
     * @param guard 확인할 코드
     */
    void guard(Plugin plugin, Guard guard);

    /**
     * Bedrock Edition으로 접속했는지 확인합니다.
     *
     * @param player UUID
     * @return Geyser로 접속했으면 {@code true}
     */
    boolean bedrock(UUID player);

    /**
     * 기기의 이름을 구합니다.
     *
     * @param player UUID
     * @return 기기; 알 수 없으면 빈 글
     */
    String device(UUID player);
}
