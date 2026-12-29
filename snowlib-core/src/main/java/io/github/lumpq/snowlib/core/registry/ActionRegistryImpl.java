package io.github.lumpq.snowlib.core.registry;

import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.action.SnowAction;
import io.github.lumpq.snowlib.action.SnowActionEntry;
import io.github.lumpq.snowlib.core.action.ActionScript;
import io.github.lumpq.snowlib.registry.ActionRegistry;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Locale;
import java.util.logging.Level;

public final class ActionRegistryImpl extends BaseRegistry<SnowActionEntry> implements ActionRegistry {
    public ActionRegistryImpl() {
        super("action", SnowActionEntry.class, SnowActionEntry::name, false);
    }

    @Override
    public void register(Plugin owner, String name, SnowAction action) {
        register(owner, new SnowActionEntry(name.toLowerCase(Locale.ROOT), action));
    }

    @Override
    public void run(List<String> lines, ActionContext context) { ActionScript.run(lines, context, this::run); }

    @Override
    public void run(String line, ActionContext context) {
        String trimmed = line.trim();
        if (trimmed.isEmpty()) return;
        int space = trimmed.indexOf(' ');
        String name = (space < 0 ? trimmed : trimmed.substring(0, space)).toLowerCase(Locale.ROOT);
        String args = space < 0 ? "" : trimmed.substring(space + 1).trim();
        Entry<SnowActionEntry> entry = entries.get(name);
        if (entry == null) {
            context.owner().getLogger().warning("알 수 없는 액션: " + name);
            return;
        }
        // 대상 플레이어가 없는 몹 기술에서는 몹이 하는 액션만 실행함
        if (context.player() == null && !name.startsWith("mob-") && !name.equals("console") && !name.equals("broadcast")) return;
        try (Perf.Span ignored = PerfImpl.span("action", name)) {
            entry.value().action().run(context, args);
        } catch (RuntimeException e) {
            context.owner().getLogger().log(Level.SEVERE, "액션 실행 오류: " + trimmed, e);
        }
    }
}
