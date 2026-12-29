package io.github.lumpq.snowlib.hook;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 플레이어가 그 자리에서 할 수 있는지 한 번에 확인합니다. SnowLibrary의 구역과 WorldGuard, 직접 등록한 땅 플러그인을 모두 봅니다.
 *
 * <pre>{@code
 * if (!Protection.canBuild(player, block.getLocation())) return;
 *
 * // 내 땅 플러그인 연결: 기술, 펫, 탈것이 이 규칙을 따름
 * Protection.register(plugin, (player, at, action) -> action != Protection.Action.BUILD || claims.isMember(at, player));
 * }</pre>
 *
 * <p>기술의 대상 찾기와 시전, 탈것은 알아서 확인합니다. WorldGuard에는 {@code snow-abilities}와 {@code snow-mounts} 플래그가 추가됩니다.
 */
@SuppressWarnings("unused")
public final class Protection {
    /** 확인할 일입니다. */
    public enum Action {
        /** 블록을 놓거나 캠 */
        BUILD,
        /** 상자나 문을 씀 */
        INTERACT,
        /** 다른 플레이어를 때림 */
        ATTACK,
        /** 기술을 씀 */
        ABILITY,
        /** {@code Mount}나 펫을 탐 */
        RIDE
    }

    private Protection() {}

    private static SnowHooks access() { return SnowProvider.get().hooks(); }

    /**
     * 할 수 있는지 확인합니다.
     *
     * @param player 플레이어
     * @param at 자리
     * @param action 하려는 일
     * @return 아무도 막지 않으면 {@code true}
     */
    public static boolean allows(Player player, Location at, Action action) { return access().allows(player, at, action); }

    /**
     * 블록을 바꿀 수 있는지 확인합니다. 코드로 블록을 바꾸면 {@code BlockBreakEvent}가 불리지 않으므로 직접 확인해야 합니다.
     *
     * @param player 플레이어
     * @param at 자리
     * @return 바꿀 수 있으면 {@code true}
     */
    public static boolean canBuild(Player player, Location at) { return allows(player, at, Action.BUILD); }

    /**
     * 상자나 문을 쓸 수 있는지 확인합니다.
     *
     * @param player 플레이어
     * @param at 자리
     * @return 쓸 수 있으면 {@code true}
     */
    public static boolean canInteract(Player player, Location at) { return allows(player, at, Action.INTERACT); }

    /**
     * 다른 플레이어를 때릴 수 있는지 확인합니다. 두 사람이 선 자리를 모두 봅니다.
     *
     * @param attacker 때리는 플레이어
     * @param victim 맞는 플레이어
     * @return 때릴 수 있으면 {@code true}
     */
    public static boolean canAttack(Player attacker, Player victim) { return allows(attacker, victim.getLocation(), Action.ATTACK) && allows(victim, attacker.getLocation(), Action.ATTACK); }

    /**
     * 이 자리에 있는 땅의 이름을 구합니다.
     *
     * @param at 위치
     * @return SnowLibrary의 구역 ID와 WorldGuard의 구역 이름
     */
    public static List<String> regions(Location at) { return access().regions(at); }

    /**
     * 땅을 지키는 코드를 더합니다.
     *
     * @param plugin 소유 플러그인; 꺼지면 함께 빠짐
     * @param guard 확인할 코드
     */
    public static void register(Plugin plugin, Guard guard) { access().guard(plugin, guard); }
}
