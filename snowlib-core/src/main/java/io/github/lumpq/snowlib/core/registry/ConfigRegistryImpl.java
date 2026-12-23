package io.github.lumpq.snowlib.core.registry;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.registry.ConfigRegistry;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.Optional;

public final class ConfigRegistryImpl extends BaseRegistry<SnowConfig> implements ConfigRegistry {
    public ConfigRegistryImpl() {
        super("config", SnowConfig.class, SnowConfig::name, true);
    }

    @Override
    public Optional<SnowConfig> get(Plugin owner, String fileName) {
        return get(qualify(owner, fileName));
    }

    @Override
    public Collection<SnowConfig> of(Plugin owner) {
        return entries.values().stream().filter(e -> e.owner() == owner).map(Entry::value).toList();
    }

    @Override
    public void reload(Plugin owner) {
        of(owner).forEach(SnowConfig::reload);
    }

    @Override
    public void reloadAll() {
        values().forEach(SnowConfig::reload);
    }
}
