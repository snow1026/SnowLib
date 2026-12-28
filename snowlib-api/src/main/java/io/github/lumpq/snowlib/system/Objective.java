package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;

/**
 * 플레이어가 한 일을 세어 끝내는 목표입니다. 퀘스트, 업적, 일일 임무, 튜토리얼에 씁니다. yml에서는 {@code content/objectives}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code description}, {@code icon}, {@code category}, {@code if}, {@code requires}(먼저 끝낼 목표), {@code auto}(조건이 맞으면 저절로 시작),
 * {@code repeat}(never, always, daily, weekly 또는 시간), {@code ordered}(위에서부터 하나씩), {@code time-limit}, {@code auto-complete}, {@code share}(그룹 종류), {@code share-range},
 * {@code goals}, {@code start}, {@code complete}, {@code fail}(효과 목록)
 *
 * <p>goals의 {@code type}은 {@link Activity}의 종류이거나, 조건을 계속 확인하는 {@code condition}입니다.
 */
public interface Objective extends SnowEntry {
    /** 진행 상태입니다. */
    enum State {
        /** 조건이 맞지 않아 시작할 수 없음 */
        LOCKED,
        /** 시작할 수 있음 */
        AVAILABLE,
        /** 진행 중 */
        ACTIVE,
        /** 목표를 모두 채웠고 {@link Objective#complete}를 기다리는 중 */
        READY,
        /** 끝냈고 지금은 다시 할 수 없음 */
        DONE
    }

    /**
     * 목표에 든 세부 목표 하나입니다.
     *
     * @param name yml의 이름
     * @param text 표시할 글(MiniMessage)
     * @param progress 지금까지 한 양
     * @param amount 필요한 양
     */
    record Goal(String name, String text, double progress, double amount) {
        /** {@return 다 채웠는지} */
        public boolean done() { return progress >= amount; }
    }

    /**
     * ID로 목표를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static Objective fromId(String id) { return SnowProvider.get().systems().entry(Objective.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<Objective> all() { return SnowProvider.get().systems().entries(Objective.class); }

    /**
     * 코드로 목표를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@return 정의에 적은 분류} */
    String category();

    /**
     * 상태를 구합니다.
     *
     * @param player 플레이어
     * @return 상태
     */
    State state(Player player);

    /**
     * 세부 목표와 진행도를 봅니다.
     *
     * @param player 플레이어
     * @return 정의한 순서의 목록
     */
    List<Goal> goals(Player player);

    /**
     * 목표를 시작합니다.
     *
     * @param player 플레이어
     * @return {@link State#AVAILABLE}이 아니거나 이벤트가 취소되었으면 {@code false}
     */
    boolean start(Player player);

    /**
     * 진행도를 직접 더합니다.
     *
     * @param player 플레이어
     * @param goal 세부 목표의 이름
     * @param amount 더할 양
     */
    void progress(Player player, String goal, double amount);

    /**
     * 다 채운 목표를 끝내고 보상을 줍니다.
     *
     * @param player 플레이어
     * @return {@link State#READY}가 아니면 {@code false}
     */
    boolean complete(Player player);

    /**
     * 진행 중인 목표를 그만둡니다.
     *
     * @param player 플레이어
     */
    void abandon(Player player);

    /**
     * 끝낸 기록까지 지워 처음 상태로 되돌립니다.
     *
     * @param player 플레이어
     */
    void reset(Player player);

    /**
     * 끝낸 횟수를 구합니다.
     *
     * @param player 플레이어
     * @return 횟수
     */
    int completed(Player player);

    /**
     * 남은 시간을 구합니다.
     *
     * @param player 플레이어
     * @return 제한 시간이 없거나 진행 중이 아니면 {@code null}
     */
    Duration remaining(Player player);

    /** {@link Objective}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<Objective, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, Objective.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 설명을 정합니다.
         *
         * @param lines MiniMessage 줄
         * @return 이 builder
         */
        public Builder description(String... lines) { return list("description", (Object[]) lines); }

        /**
         * 메뉴에 표시할 아이템을 정합니다.
         *
         * @param item 바닐라 이름이나 커스텀 아이템 ID
         * @return 이 builder
         */
        public Builder icon(String item) { return set("icon", item); }

        /**
         * 분류를 정합니다.
         *
         * @param category 분류의 이름
         * @return 이 builder
         */
        public Builder category(String category) { return set("category", category); }

        /**
         * 시작할 수 있는 조건을 정합니다.
         *
         * @param condition yml의 {@code if}와 같은 조건
         * @return 이 builder
         */
        public Builder condition(String condition) { return set("if", condition); }

        /**
         * 먼저 끝내야 하는 목표를 정합니다.
         *
         * @param objectives 목표의 이름
         * @return 이 builder
         */
        public Builder requires(String... objectives) { return list("requires", (Object[]) objectives); }

        /**
         * 조건이 맞으면 저절로 시작합니다.
         *
         * @return 이 builder
         */
        public Builder auto() { return set("auto", true); }

        /**
         * 다시 할 수 있게 합니다.
         *
         * @param every {@code always}, {@code daily}, {@code weekly} 또는 {@code 6h} 같은 시간
         * @return 이 builder
         */
        public Builder repeat(String every) { return set("repeat", every); }

        /**
         * 세부 목표를 위에서부터 하나씩 하게 합니다.
         *
         * @return 이 builder
         */
        public Builder ordered() { return set("ordered", true); }

        /**
         * 제한 시간을 정합니다.
         *
         * @param time 제한 시간
         * @return 이 builder
         */
        public Builder timeLimit(Duration time) { return set("time-limit", time); }

        /**
         * 다 채워도 {@link Objective#complete}를 부를 때까지 끝내지 않습니다.
         *
         * @return 이 builder
         */
        public Builder manual() { return set("auto-complete", false); }

        /**
         * 가까운 그룹원과 진행도를 함께 올립니다.
         *
         * @param group 그룹 종류
         * @param range 함께 오르는 거리
         * @return 이 builder
         */
        public Builder share(String group, double range) { return set("share", group).set("share-range", range); }

        /**
         * 활동으로 채우는 세부 목표를 추가합니다.
         *
         * @param key 목표의 이름
         * @param text 표시할 글
         * @param activity {@code kill}, {@code break} 같은 활동
         * @param match 대상의 이름, 커스텀 ID, {@code #tag}
         * @param amount 채울 숫자나 수식
         * @return 이 builder
         */
        public Builder goal(String key, String text, String activity, String match, Object amount) { return set("goals." + key, java.util.Map.of("text", text, "type", activity, "match", java.util.List.of(match), "amount", String.valueOf(amount))); }

        /**
         * 시작할 때 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onStart(Effect... effects) { return effects("start", effects); }

        /**
         * 끝내면 실행합니다. 보상을 줄 때 씁니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onComplete(Effect... effects) { return effects("complete", effects); }

        /**
         * 제한 시간을 넘기면 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onFail(Effect... effects) { return effects("fail", effects); }
    }
}
