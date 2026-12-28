package io.github.lumpq.snowlib.core.text;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.text.Tags;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class SnowTextImpl implements SnowText {
    private final String template;
    private final Map<String, String> values;

    public SnowTextImpl(String template, Map<String, String> values) {
        this.template = template;
        this.values = values;
    }

    @Override public String template() { return template; }

    @Override
    public SnowText with(String key, Object value) {
        return put(key, PapiBridge.guard(SnowText.escape(String.valueOf(value))));
    }

    @Override
    public SnowText with(Map<String, ?> map) {
        SnowText result = this;
        for (Map.Entry<String, ?> entry : map.entrySet()) {
            result = result.with(entry.getKey(), entry.getValue());
        }
        return result;
    }

    @Override
    public SnowText raw(String key, String mini) {
        return put(key, mini);
    }

    private SnowText put(String key, String value) {
        Map<String, String> copy = new HashMap<>(values);
        copy.put(key.toLowerCase(Locale.ROOT), value);
        return new SnowTextImpl(template, Map.copyOf(copy));
    }

    @Override public SnowText copy() { return this; } // 불변

    @Override
    public String build(CommandSender context) {
        String local = Tags.replace(Languages.get().expand(template, context, values), tag ->
                tag.args().isEmpty() ? values.get(tag.name().toLowerCase(Locale.ROOT)) : null);
        return SnowImpl.get().placeholders().resolve(local, context);
    }

    @Override
    public void send(CommandSender sender) {
        SnowImpl.get().textAdapter().send(sender, build(sender));
    }

    @Override
    public void actionBar(Player player) {
        String text = build(player);
        if (!SnowImpl.get().content().showMessage(player, text)) SnowImpl.get().textAdapter().actionBar(player, text);
    }

    @Override
    public void title(Player player, SnowText subtitle, int fadeIn, int stay, int fadeOut) {
        SnowImpl.get().textAdapter().title(player, build(player),
                subtitle == null ? "" : subtitle.build(player), fadeIn, stay, fadeOut);
    }

    @Override
    public void broadcast() {
        Bukkit.getOnlinePlayers().forEach(this::send);
        send(Bukkit.getConsoleSender());
    }

    @Override
    public String legacy(CommandSender context) {
        return SnowImpl.get().textAdapter().legacy(build(context));
    }

    @Override
    public String plain(CommandSender context) {
        return SnowImpl.get().textAdapter().plain(build(context));
    }
}
