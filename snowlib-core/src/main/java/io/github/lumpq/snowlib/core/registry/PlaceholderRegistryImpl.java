package io.github.lumpq.snowlib.core.registry;

import io.github.lumpq.snowlib.core.text.PapiBridge;
import io.github.lumpq.snowlib.registry.PlaceholderRegistry;
import io.github.lumpq.snowlib.text.SnowPlaceholder;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.text.Tags;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.logging.Level;

public final class PlaceholderRegistryImpl extends BaseRegistry<SnowPlaceholder> implements PlaceholderRegistry {
    private final PapiBridge papi;

    public PlaceholderRegistryImpl(PapiBridge papi) {
        super("placeholder", SnowPlaceholder.class, SnowPlaceholder::key, false);
        this.papi = papi;
    }

    @Override
    public void register(Plugin owner, String key, BiFunction<CommandSender, List<String>, String> resolver) {
        register(owner, SnowPlaceholder.plain(key, resolver));
    }

    @Override
    public void registerRaw(Plugin owner, String key, BiFunction<CommandSender, List<String>, String> resolver) {
        register(owner, SnowPlaceholder.raw(key, resolver));
    }

    @Override
    public String resolve(String template, CommandSender context) {
        return resolve(template, context, true);
    }

    /** 명령어처럼 MiniMessage로 해석하지 않는 문자열용. 결과를 escape하지 않음 */
    public String resolvePlain(String template, CommandSender context) {
        return resolve(template, context, false);
    }

    private String resolve(String template, CommandSender context, boolean mini) {
        String text = entries.isEmpty() ? template : Tags.replace(template, tag -> {
            Entry<SnowPlaceholder> entry = entries.get(tag.name().toLowerCase(Locale.ROOT));
            if (entry == null) return null;
            SnowPlaceholder placeholder = entry.value();
            try {
                String value = placeholder.resolver().apply(context, tag.args());
                if (value == null) return "";
                return placeholder.raw() ? value : PapiBridge.guard(mini ? SnowText.escape(value) : value);
            } catch (RuntimeException e) {
                entry.owner().getLogger().log(Level.WARNING, "치환자 오류: " + tag.name(), e);
                return null;
            }
        });
        return PapiBridge.unguard(papi.apply(context, text, mini));
    }
}
