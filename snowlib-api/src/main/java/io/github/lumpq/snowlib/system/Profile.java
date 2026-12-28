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
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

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

    /** {@link Profile}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends GrantBuilder<Profile, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, Profile.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 하나만 고를 수 있는 묶음을 정합니다.
         *
         * @param slot {@code class}, {@code race} 같은 이름
         * @return 이 builder
         */
        public Builder slot(String slot) { return set("slot", slot); }

        /**
         * 고를 수 있는 조건을 정합니다.
         *
         * @param condition yml의 {@code if}와 같은 조건
         * @return 이 builder
         */
        public Builder condition(String condition) { return set("if", condition); }

        /**
         * 아직 고르지 않은 플레이어가 저절로 고르게 합니다.
         *
         * @return 이 builder
         */
        public Builder initial() { return set("default", true); }

        /**
         * 고를 때 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onSelect(Effect... effects) { return effects("select", effects); }

        /**
         * 그만둘 때 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onDeselect(Effect... effects) { return effects("deselect", effects); }
    }
}
