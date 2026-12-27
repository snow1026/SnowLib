package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 하나만 고를 수 있는 능력치와 기술의 묶음입니다. 직업, 종족, 진영, 칭호에 씁니다. yml에서는 {@code content/profiles}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code lore}, {@code icon}, {@code slot}(같은 slot에서는 하나만 고름), {@code if}, {@code default}(처음부터 선택), {@code stats}, {@code abilities},
 * {@code select}, {@code deselect}(효과 목록)
 */
public interface Profile extends SnowEntry {
    /**
     * ID로 프로필을 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static Profile fromId(String id) { return SnowProvider.get().systems().entry(Profile.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<Profile> all() { return SnowProvider.get().systems().entries(Profile.class); }

    /**
     * 코드로 프로필을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static EntryBuilder<Profile> builder(Plugin plugin, String name) { return new EntryBuilder<>(plugin, Profile.class, name); }

    /**
     * 플레이어가 고른 프로필을 가져옵니다.
     *
     * @param player 플레이어
     * @param slot {@code class}처럼 yml에 적은 slot
     * @return 고르지 않았으면 {@code null}
     */
    static Profile of(Player player, String slot) {
        return all().stream().filter(profile -> profile.slot().equals(slot) && profile.selected(player)).findFirst().orElse(null);
    }

    /** {@return 정의에 적은 slot} */
    String slot();

    /**
     * 프로필을 고릅니다. 같은 slot의 이전 프로필은 해제됩니다.
     *
     * @param player 플레이어
     * @return {@code if} 조건이 맞지 않거나 이벤트가 취소되었으면 {@code false}
     */
    boolean select(Player player);

    /**
     * 프로필을 해제합니다.
     *
     * @param player 플레이어
     */
    void deselect(Player player);

    /**
     * 고른 상태인지 확인합니다.
     *
     * @param player 플레이어
     * @return 골랐으면 {@code true}
     */
    boolean selected(Player player);
}
