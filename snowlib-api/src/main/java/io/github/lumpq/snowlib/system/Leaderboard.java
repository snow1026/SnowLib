package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.UUID;

/**
 * 수식의 값이 높은 순서로 줄 세우는 순위표입니다. 접속하지 않은 플레이어도 마지막 값으로 남습니다. yml에서는 {@code content/leaderboards}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code value}(수식), {@code decimals}, {@code size}, {@code lowest-first}, {@code if}(올릴 조건). {@code <top:순위표:1:name>}, {@code <top:순위표:1:value>}로 표시합니다.
 */
public interface Leaderboard extends SnowEntry {
    /**
     * 순위 하나입니다.
     *
     * @param rank 1부터 시작하는 순위
     * @param player 플레이어의 UUID
     * @param name 마지막으로 본 이름
     * @param value 값
     */
    record Entry(int rank, UUID player, String name, double value) {}

    /**
     * ID로 순위표를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static Leaderboard fromId(String id) { return SnowProvider.get().systems().entry(Leaderboard.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<Leaderboard> all() { return SnowProvider.get().systems().entries(Leaderboard.class); }

    /**
     * 코드로 순위표를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@return 1위부터 {@code size}위까지; 1분마다 갱신됨} */
    List<Entry> top();

    /** 접속 중인 플레이어의 값을 바로 반영합니다. */
    void refresh();

    /** {@link Leaderboard}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<Leaderboard, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, Leaderboard.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 순위를 매길 값을 정합니다.
         *
         * @param value 수식. 예: {@code "balance.gold"}
         * @param decimals 소수점 자리
         * @return 이 builder
         */
        public Builder value(Object value, int decimals) { return set("value", value).set("decimals", decimals); }

        /**
         * 보여 줄 순위의 개수를 정합니다.
         *
         * @param size 개수
         * @return 이 builder
         */
        public Builder size(int size) { return set("size", size); }

        /**
         * 값이 작을수록 높은 순위로 봅니다. 기록 시간에 씁니다.
         *
         * @return 이 builder
         */
        public Builder lowestFirst() { return set("lowest-first", true); }

        /**
         * 순위에 올릴 조건을 정합니다.
         *
         * @param condition yml의 {@code if}와 같은 조건
         * @return 이 builder
         */
        public Builder condition(String condition) { return set("if", condition); }
    }
}
