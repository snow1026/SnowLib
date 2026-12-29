package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.content.Dialogue;
import io.github.lumpq.snowlib.content.DialoguePageEvent;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.platform.FormBridge;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 페이지와 선택지로 이어지는 대화. 고른 순간에 조건을 다시 확인하므로 서버에 상태를 두지 않음 */
final class Dialogues {
    /** @param to 다음 페이지; null이면 대화를 끝냄 */
    record Choice(String text, String condition, String to, List<String> run) {}

    record Page(String speaker, List<String> text, List<String> run, List<Choice> choices) {}

    record Definition(String start, Map<String, Page> pages) {}

    private final ContentImpl content;
    final Store<Definition> store = new Store<>(Dialogues::parse);

    Dialogues(ContentImpl content) {
        this.content = content;
    }

    private static Definition parse(String name, ConfigurationSection s) {
        Map<String, Page> pages = new LinkedHashMap<>();
        String speaker = s.getString("speaker", "");
        Yaml.children(s, "pages").forEach((key, page) -> {
            List<Choice> choices = new ArrayList<>();
            for (ConfigurationSection choice : Yaml.children(page, "choices").values()) {
                choices.add(new Choice(Yaml.required(choice, "text"), choice.getString("if"), choice.getString("to"), Yaml.lines(choice, "run")));
            }
            if (choices.isEmpty()) choices.add(new Choice(page.contains("next") ? "계속" : "닫기", null, page.getString("next"), List.of()));
            if (choices.size() > 45) throw new IllegalArgumentException("선택지는 45개까지입니다: " + key);
            pages.put(key, new Page(page.getString("speaker", speaker), Yaml.lines(page, "text"), Yaml.lines(page, "run"), choices));
        });
        if (pages.isEmpty()) throw new IllegalArgumentException("pages에 페이지를 하나 이상 적으세요.");
        String start = s.getString("start", pages.keySet().iterator().next());
        if (!pages.containsKey(start)) throw new IllegalArgumentException("start의 페이지가 없습니다: " + start);
        pages.forEach((key, page) -> page.choices().forEach(choice -> {
            if (choice.to() != null && !pages.containsKey(choice.to())) throw new IllegalArgumentException("'" + key + "'에서 가는 페이지가 없습니다: " + choice.to());
        }));
        return new Definition(start, pages);
    }

    boolean start(String id, Player player, Entity speaker) {
        Definition dialogue = store.get(id);
        if (dialogue == null) return false;
        SnowScheduler.of(content.plugin()).runOwned(player, () -> show(id, dialogue, dialogue.start(), player, speaker));
        return true;
    }

    private void show(String id, Definition dialogue, String name, Player player, Entity speaker) {
        Page page = dialogue.pages().get(name);
        Plugin owner = store.owner(id);
        if (owner == null) return; // 대화하는 동안 지워짐
        DialoguePageEvent event = new DialoguePageEvent(player, new Dialogue(id), name, speaker);
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return;
        ActionContext context = new ActionContext(player, owner, null, speaker);
        SnowRegistry.actions().run(page.run(), context);
        // cost가 든 조건은 확인하는 것만으로 대가를 받으므로 고를 때만 확인함
        List<Choice> choices = page.choices().stream().filter(choice -> choice.condition() == null || choice.condition().contains("cost ")
                || Conditions.test(choice.condition(), context)).toList();
        List<String> text = page.text().stream().map(line -> SnowText.of(line).build(player)).toList();
        List<String> labels = choices.stream().map(choice -> SnowText.of(choice.text()).build(player)).toList();
        FormBridge forms = SnowImpl.get().hooks().forms(player);
        if (forms != null) {
            forms.choose(player, SnowText.of(page.speaker()).build(player), text, labels, index -> SnowScheduler.of(content.plugin()).runOwned(player,
                    () -> pick(id, dialogue, choices.get(index), player, speaker, context)));
            return;
        }
        int rows = Math.clamp(2 + (choices.size() + 8) / 9, 3, 6);
        SnowGui gui = SnowGui.of(owner, page.speaker().isEmpty() ? " " : page.speaker()).rows(rows);
        SnowItem book = SnowItem.of(Material.WRITTEN_BOOK).name(page.speaker().isEmpty() ? " " : page.speaker()).hideAll();
        for (String line : page.text()) book.addLore("<white>" + line);
        gui.set(4, book, null);
        for (int i = 0; i < Math.min(choices.size(), (rows - 1) * 9); i++) {
            Choice choice = choices.get(i);
            gui.set(9 + i, SnowItem.of(Material.PAPER).name("<yellow>" + choice.text()), click -> {
                if (choice.to() == null) click.close();
                SnowScheduler.of(content.plugin()).entity(player).run(() -> pick(id, dialogue, choice, player, speaker, context)); // 클릭 이벤트 안에서는 다른 창을 열 수 없음
            });
        }
        gui.open(player);
    }

    private void pick(String id, Definition dialogue, Choice choice, Player player, Entity speaker, ActionContext context) {
        if (!player.isOnline()) return;
        if (choice.condition() != null && !Conditions.test(choice.condition(), context)) { // 창을 연 뒤에 아이템이 없어진 경우 등
            SnowText.of("<red>조건이 맞지 않습니다").actionBar(player);
            return;
        }
        SnowRegistry.actions().run(choice.run(), context);
        if (choice.to() != null) show(id, dialogue, choice.to(), player, speaker);
    }
}
