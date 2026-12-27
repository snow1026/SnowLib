package io.github.lumpq.snowlib.system;

import org.bukkit.entity.Player;

import java.util.Map;

/**
 * 플레이어가 숫자 키로 쓰는 기술 칸입니다. 켜져 있는 동안 1~9번 키를 누르면 손에 든 아이템이 바뀌는 대신 기술이 나갑니다.
 *
 * <p>{@code snowlib-bar} 액션이나 {@link #toggle}로 켜고 끕니다. config.yml의 {@code systems.ability-bar-key}를 {@code swap}으로 두면 F키로도 켜고 끌 수 있습니다.
 */
public interface AbilityBar {
    /**
     * 칸에 기술을 넣습니다. 플레이어 데이터에 저장됩니다.
     *
     * @param player 플레이어
     * @param slot 1부터 9
     * @param ability 기술; {@code null}이면 비움
     */
    void bind(Player player, int slot, Ability ability);

    /**
     * 칸에 넣은 기술을 봅니다.
     *
     * @param player 플레이어
     * @return 칸 번호와 기술
     */
    Map<Integer, Ability> bound(Player player);

    /**
     * 켜져 있는지 확인합니다.
     *
     * @param player 플레이어
     * @return 켜져 있으면 {@code true}
     */
    boolean active(Player player);

    /**
     * 켜거나 끕니다.
     *
     * @param player 플레이어
     * @param active 켤지 여부
     */
    void toggle(Player player, boolean active);
}
