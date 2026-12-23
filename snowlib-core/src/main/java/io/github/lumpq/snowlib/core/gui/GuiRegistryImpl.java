package io.github.lumpq.snowlib.core.gui;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.registry.BaseRegistry;
import io.github.lumpq.snowlib.gui.GuiSource;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.registry.GuiRegistry;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public final class GuiRegistryImpl extends BaseRegistry<SnowGui> implements GuiRegistry {
    private final Map<String, GuiSource> sources = new ConcurrentHashMap<>();
    private final Set<String> defined = ConcurrentHashMap.newKeySet();

    public GuiRegistryImpl() {
        super("gui", SnowGui.class, gui -> Objects.requireNonNull(gui.id(), "SnowGui.id(...)로 이름을 먼저 지정하세요."), true);
    }

    @Override
    public void register(Plugin owner, String name, SnowGui gui) {
        gui.id(name);
        register(owner, gui);
    }

    @Override
    public Optional<SnowGui> get(Plugin owner, String name) {
        return get(qualify(owner, name));
    }

    @Override
    public boolean open(Player player, Plugin owner, String name) {
        return open(player, qualify(owner, name));
    }

    @Override
    public boolean open(Player player, String key) {
        Optional<SnowGui> gui = get(key);
        gui.ifPresent(found -> found.open(player));
        return gui.isPresent();
    }

    @Override
    public SnowGui define(SnowConfig config, String path) {
        Plugin owner = config.plugin();
        SnowGui gui = build(config, path);
        register(owner, path, gui);
        if (defined.add(qualify(owner, config.name() + "#" + path))) {
            config.onReload(() -> {
                if (config.section(path) != null) register(owner, path, build(config, path));
                else unregister(qualify(owner, path));
            });
        }
        return gui;
    }

    @Override
    public void defineAll(SnowConfig config) {
        for (String key : config.keys("")) {
            if (config.section(key) != null) define(config, key);
        }
    }

    @Override
    public void source(Plugin owner, String name, GuiSource source) {
        sources.put(qualify(owner, name), source);
    }

    @Override
    public Optional<GuiSource> source(Plugin owner, String name) {
        return Optional.ofNullable(sources.get(qualify(owner, name)));
    }

    @Override
    public void releaseAll(Plugin owner) {
        super.releaseAll(owner);
        String prefix = owner.getName().toLowerCase(Locale.ROOT) + ":";
        sources.keySet().removeIf(key -> key.startsWith(prefix));
        defined.removeIf(key -> key.startsWith(prefix));
    }

    private SnowGui build(SnowConfig config, String path) {
        ConfigurationSection section = config.section(path);
        if (section == null) {
            throw new IllegalArgumentException(config.name() + "에 '" + path + "' 항목이 없습니다.");
        }
        return GuiConfigLoader.load(config.plugin(), path, section);
    }
}
