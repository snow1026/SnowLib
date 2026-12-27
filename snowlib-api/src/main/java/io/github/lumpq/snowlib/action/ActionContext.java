package io.github.lumpq.snowlib.action;

import io.github.lumpq.snowlib.gui.GuiClick;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * {@link SnowAction} 실행에 전달되는 컨텍스트입니다.
 *
 * @param player 액션을 실행한 플레이어; 플레이어 없는 실행에서는 {@code null}일 수 있음
 * @param owner 액션을 호출한 플러그인
 * @param click GUI 클릭에서 실행된 경우의 클릭 정보; 그 외에는 {@code null}
 * @param self 기술을 쓴 몹이나 말을 건 NPC; 그 외에는 {@code null}
 */
public record ActionContext(Player player, Plugin owner, GuiClick click, Entity self) {
    /**
     * 몹 없이 실행하는 컨텍스트를 만듭니다.
     *
     * @param player 액션을 실행한 플레이어
     * @param owner 액션을 호출한 플러그인
     * @param click GUI 클릭 정보; 없으면 {@code null}
     */
    public ActionContext(Player player, Plugin owner, GuiClick click) { this(player, owner, click, null); }
}
