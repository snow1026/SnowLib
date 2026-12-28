package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 경험치를 모아 레벨을 올리는 트랙입니다. 캐릭터 레벨, 채광 숙련도, 평판을 저마다 다른 트랙으로 만들어 동시에 쓸 수 있습니다. yml에서는 {@code content/tracks}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code max-level}, {@code start-level}, {@code xp}(다음 레벨까지 필요한 양; {@code level} 변수), {@code sources}(한 일마다 주는 경험치),
 * {@code stats}, {@code abilities}({@code level} 변수), {@code level-up}(오를 때마다), {@code rewards}(레벨: 효과 목록), {@code vanilla-bar}(경험치 막대에 표시)
 */
public interface Track extends SnowEntry {
    /**
     * ID로 트랙을 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static Track fromId(String id) { return SnowProvider.get().systems().entry(Track.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<Track> all() { return SnowProvider.get().systems().entries(Track.class); }

    /**
     * 코드로 트랙을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@return 최대 레벨} */
    int maxLevel();

    /**
     * 레벨을 구합니다.
     *
     * @param player 플레이어
     * @return 레벨
     */
    int level(Player player);

    /**
     * 현재 레벨에서 모은 경험치를 구합니다.
     *
     * @param player 플레이어
     * @return 경험치
     */
    double xp(Player player);

    /**
     * 다음 레벨까지 필요한 전체 경험치를 구합니다.
     *
     * @param player 플레이어
     * @return 필요한 양; 최대 레벨이면 0
     */
    double required(Player player);

    /**
     * 경험치를 주고 레벨을 올립니다.
     *
     * @param player 플레이어
     * @param amount 양; 음수면 현재 레벨 안에서 줄어듦
     * @return 오른 레벨 수
     */
    int addXp(Player player, double amount);

    /**
     * 레벨을 정합니다. 경험치는 0이 되고 보상은 주지 않습니다.
     *
     * @param player 플레이어
     * @param level 레벨
     */
    void setLevel(Player player, int level);

    /** {@link Track}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends GrantBuilder<Track, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, Track.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 처음 레벨과 최고 레벨을 정합니다.
         *
         * @param start 처음 레벨
         * @param max 최고 레벨
         * @return 이 builder
         */
        public Builder levels(int start, int max) { return set("start-level", start).set("max-level", max); }

        /**
         * 다음 레벨까지 필요한 경험치를 정합니다.
         *
         * @param need 숫자나 수식. {@code "100 * level ^ 1.5"}처럼 {@code level}을 씀
         * @return 이 builder
         */
        public Builder xp(Object need) { return set("xp", need); }

        /**
         * 활동으로 경험치를 얻게 합니다. 여러 번 부를 수 있습니다.
         *
         * @param activity {@code kill}, {@code break} 같은 활동
         * @param match 대상의 이름, 커스텀 ID, {@code #tag}
         * @param xp 얻을 숫자나 수식
         * @return 이 builder
         */
        public Builder source(String activity, String match, Object xp) { return add("sources", java.util.Map.of("type", activity, "match", java.util.List.of(match), "xp", String.valueOf(xp))); }

        /**
         * 레벨이 오를 때마다 실행합니다.
         *
         * @param effects 실행할 효과. {@code level}은 새 레벨
         * @return 이 builder
         */
        public Builder onLevelUp(Effect... effects) { return effects("level-up", effects); }

        /**
         * 정한 레벨이 되면 실행합니다.
         *
         * @param level 레벨
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder reward(int level, Effect... effects) { return effects("rewards." + level, effects); }

        /**
         * 바닐라 경험치 막대에 표시합니다.
         *
         * @return 이 builder
         */
        public Builder vanillaBar() { return set("vanilla-bar", true); }
    }
}
