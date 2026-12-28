package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 선행 조건으로 이어진 항목의 묶음입니다. 기술 나무, 연구, 전직, 도감에 씁니다. yml에서는 {@code content/unlocks}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code rows}, {@code refund}(되돌릴 때 돌려주는 비율), {@code nodes}. 노드마다 {@code name}, {@code lore}, {@code icon}, {@code slot}, {@code max},
 * {@code requires}(노드 또는 {@code 노드:레벨}), {@code requires-any}, {@code if}, {@code cost}(재화: 수식; {@code level}은 올라갈 레벨), {@code stats}, {@code abilities}, {@code run}
 */
public interface UnlockTree extends SnowEntry {
    /** 해금 결과입니다. */
    enum Result {
        /** 해금함 */
        SUCCESS,
        /** 이미 최대 레벨 */
        MAXED,
        /** 선행 노드가 부족함 */
        REQUIRES,
        /** {@code if} 조건이 맞지 않음 */
        CONDITION,
        /** 재화가 모자람 */
        COST,
        /** 이벤트가 취소됨 */
        CANCELLED
    }

    /**
     * ID로 묶음을 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static UnlockTree fromId(String id) { return SnowProvider.get().systems().entry(UnlockTree.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<UnlockTree> all() { return SnowProvider.get().systems().entries(UnlockTree.class); }

    /**
     * 코드로 묶음을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@return 정의한 순서의 노드 이름} */
    List<String> nodes();

    /**
     * 노드의 레벨을 구합니다.
     *
     * @param player 플레이어
     * @param node 노드 이름
     * @return 해금하지 않았으면 0
     */
    int level(Player player, String node);

    /**
     * 노드를 한 레벨 올립니다. 재화를 씁니다.
     *
     * @param player 플레이어
     * @param node 노드 이름
     * @return 결과
     */
    Result unlock(Player player, String node);

    /**
     * 조건과 재화를 무시하고 노드의 레벨을 정합니다.
     *
     * @param player 플레이어
     * @param node 노드 이름
     * @param level 레벨; 0이면 잠금
     */
    void set(Player player, String node, int level);

    /**
     * 모두 잠그고 {@code refund} 비율만큼 재화를 돌려줍니다.
     *
     * @param player 플레이어
     */
    void reset(Player player);

    /**
     * 노드를 누를 수 있는 화면을 엽니다.
     *
     * @param player 플레이어
     */
    void open(Player player);

    /** {@link UnlockTree}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<UnlockTree, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, UnlockTree.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 메뉴의 줄 수를 정합니다.
         *
         * @param rows 1~6
         * @return 이 builder
         */
        public Builder rows(int rows) { return set("rows", rows); }

        /**
         * 되돌릴 때 돌려주는 비율을 정합니다.
         *
         * @param percent 0~100
         * @return 이 builder
         */
        public Builder refund(double percent) { return set("refund", percent); }

        /**
         * 노드를 추가합니다.
         *
         * @param key 노드의 이름
         * @param settings yml의 노드와 같은 설정
         * @return 이 builder
         */
        public Builder node(String key, java.util.Map<String, ?> settings) { return set("nodes." + key, settings); }
    }
}
