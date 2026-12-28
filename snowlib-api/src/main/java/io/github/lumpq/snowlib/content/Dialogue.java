package io.github.lumpq.snowlib.content;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import org.bukkit.plugin.Plugin;
import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * 선택지를 고르며 이어지는 대화입니다. {@code plugins/SnowLibrary/content/dialogues}의 yml로 만듭니다.
 *
 * <p>Paper와 Folia 1.21.7 이상에서는 Dialog 화면, 그 외 서버에서는 상자 창으로 보여 줍니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record Dialogue(String id) {
    /**
     * ID로 대화를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 대화
     */
    public static Dialogue fromId(String id) { return new Dialogue(SnowProvider.get().content().resolve("dialogues", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("dialogues", id); }

    /**
     * 등록된 모든 대화를 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<Dialogue> all() { return SnowProvider.get().content().dialogues(); }

    /**
     * 플레이어에게 첫 페이지를 보여 줍니다.
     *
     * @param player 대화할 플레이어
     * @return 시작했으면 {@code true}; 등록되지 않은 대화면 {@code false}
     */
    public boolean start(Player player) { return SnowProvider.get().content().startDialogue(this, player, null); }

    /**
     * 코드로 대화를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@link Dialogue}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    public static final class Builder extends ContentBuilder<Dialogue, Builder> {
        private Builder(Plugin plugin, String name) {
            super(plugin, "dialogues", name, Dialogue::new);
        }

        /**
         * 말하는 사람의 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder speaker(String mini) { return set("speaker", mini); }

        /**
         * 페이지를 더합니다. 처음 더한 페이지에서 시작합니다.
         *
         * @param page 이름
         * @param setup 페이지를 채울 작업
         * @return 이 builder
         */
        public Builder page(String page, Consumer<Page> setup) {
            Page next = new Page();
            setup.accept(next);
            next.values.forEach((key, value) -> set("pages." + page + "." + key, value));
            return this;
        }
    }

    /** 대화의 한 페이지입니다. */
    public static final class Page {
        private final Map<String, Object> values = new LinkedHashMap<>();
        private final List<Map<String, Object>> choices = new ArrayList<>();

        private Page() {}

        /**
         * 말을 정합니다.
         *
         * @param lines MiniMessage 글
         * @return 이 페이지
         */
        public Page text(String... lines) {
            values.put("text", List.of(lines));
            return this;
        }

        /**
         * 페이지가 열릴 때 실행할 액션을 정합니다.
         *
         * @param actions 액션
         * @return 이 페이지
         */
        public Page run(String... actions) {
            values.put("run", List.of(actions));
            return this;
        }

        /**
         * 선택지 없이 다음 페이지로 잇습니다.
         *
         * @param page 다음 페이지
         * @return 이 페이지
         */
        public Page next(String page) {
            values.put("next", page);
            return this;
        }

        /**
         * 선택지를 더합니다.
         *
         * @param text 보일 글
         * @param to 갈 페이지; {@code null}이면 대화를 끝냄
         * @param actions 고르면 실행할 액션
         * @return 이 페이지
         */
        public Page choice(String text, String to, String... actions) { return choiceIf(null, text, to, actions); }

        /**
         * 조건이 맞을 때만 보이는 선택지를 더합니다.
         *
         * @param condition 액션의 {@code if}와 같은 조건
         * @param text 보일 글
         * @param to 갈 페이지; {@code null}이면 대화를 끝냄
         * @param actions 고르면 실행할 액션
         * @return 이 페이지
         */
        public Page choiceIf(String condition, String text, String to, String... actions) {
            Map<String, Object> choice = new LinkedHashMap<>();
            choice.put("text", text);
            if (condition != null) choice.put("if", condition);
            if (to != null) choice.put("to", to);
            if (actions.length > 0) choice.put("run", List.of(actions));
            choices.add(choice);
            values.put("choices", choices);
            return this;
        }
    }
}
