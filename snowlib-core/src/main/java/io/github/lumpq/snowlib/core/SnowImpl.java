package io.github.lumpq.snowlib.core;

import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.Platform;
import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.version.VersionBridge;
import io.github.lumpq.snowlib.event.EventBuilder;
import io.github.lumpq.snowlib.core.command.CommandRegistryImpl;
import io.github.lumpq.snowlib.core.command.CommandsImpl;
import io.github.lumpq.snowlib.core.config.SnowConfigImpl;
import io.github.lumpq.snowlib.core.event.EventBuilderImpl;
import io.github.lumpq.snowlib.core.gui.GuiConfigLoader;
import io.github.lumpq.snowlib.core.gui.GuiRegistryImpl;
import io.github.lumpq.snowlib.core.gui.GuiManager;
import io.github.lumpq.snowlib.core.gui.SnowGuiImpl;
import io.github.lumpq.snowlib.core.item.SnowItemImpl;
import io.github.lumpq.snowlib.core.pack.SnowPackImpl;
import io.github.lumpq.snowlib.core.platform.PlatformAdapter;
import io.github.lumpq.snowlib.core.platform.TextAdapter;
import io.github.lumpq.snowlib.core.registry.ActionRegistryImpl;
import io.github.lumpq.snowlib.core.registry.ConfigRegistryImpl;
import io.github.lumpq.snowlib.core.registry.CustomRegistryImpl;
import io.github.lumpq.snowlib.core.registry.PlaceholderRegistryImpl;
import io.github.lumpq.snowlib.core.text.PapiBridge;
import io.github.lumpq.snowlib.core.text.SnowTextImpl;
import io.github.lumpq.snowlib.core.util.CooldownsImpl;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.lookup.GameLookup;
import io.github.lumpq.snowlib.registry.CustomRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.Cooldowns;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

@SuppressWarnings("unused")
public final class SnowImpl implements Snow, Listener {
    private final PlatformAdapter platform;
    private final Map<Plugin, SnowScheduler> schedulers = new ConcurrentHashMap<>();
    private final Map<String, CustomRegistryImpl<?>> customs = new ConcurrentHashMap<>();
    private final CommandRegistryImpl commands;
    private final ConfigRegistryImpl configs = new ConfigRegistryImpl();
    private final PlaceholderRegistryImpl placeholders = new PlaceholderRegistryImpl(new PapiBridge());
    private final GuiManager guiManager = new GuiManager();
    private final GuiRegistryImpl guis = new GuiRegistryImpl();
    private final ActionRegistryImpl actions = new ActionRegistryImpl();
    private final Map<String, CooldownsImpl> cooldowns = new ConcurrentHashMap<>();
    private final VersionBridge bridge;
    private final SnowPackImpl pack;

    public SnowImpl(Plugin library, PlatformAdapter platform, VersionBridge bridge) {
        this.pack = new SnowPackImpl(library);
        this.platform = platform;
        this.bridge = bridge;
        this.commands = new CommandRegistryImpl(platform, this::scheduler);
    }

    /** core 내부에서 쓰는 접근자 */
    public static SnowImpl get() {
        return (SnowImpl) SnowProvider.get();
    }

    public VersionBridge bridge() { return bridge; }

    @Override
    public SnowPackImpl pack() { return pack; }

    @Override
    public GameLookup lookup() { return bridge.registries(); }

    @Override
    public MinecraftVersion version() {
        return MinecraftVersion.current();
    }

    public PlatformAdapter adapter() { return platform; }

    @Override
    public Platform platform() {
        return Platform.valueOf(platform.name().toUpperCase(Locale.ROOT));
    }

    public TextAdapter textAdapter() { return platform.text(); }

    public GuiManager guiManager() { return guiManager; }

    @Override
    public SnowScheduler scheduler(Plugin owner) {
        return schedulers.computeIfAbsent(owner, platform::createScheduler);
    }

    @Override public CommandRegistryImpl commands() { return commands; }

    @Override public ConfigRegistryImpl configs() { return configs; }

    @Override public PlaceholderRegistryImpl placeholders() { return placeholders; }

    @Override public GuiRegistryImpl guis() { return guis; }

    @Override public ActionRegistryImpl actions() { return actions; }

    @Override
    @SuppressWarnings("unchecked")
    public <T> CustomRegistry<T> custom(String id, Class<T> type, Function<T, String> keyOf) {
        CustomRegistryImpl<?> registry = customs.computeIfAbsent(id.toLowerCase(Locale.ROOT),
                key -> new CustomRegistryImpl<>(key, type, keyOf, this::scheduler));
        if (registry.type() != type) {
            throw new IllegalStateException("registry '" + id + "'는 이미 다른 타입으로 정의됨");
        }
        return (CustomRegistry<T>) registry;
    }

    @Override
    public Collection<CustomRegistry<?>> customRegistries() {
        return List.copyOf(customs.values());
    }

    @Override
    public <E extends Event> EventBuilder<E> listen(Plugin plugin, Class<E> type) {
        return new EventBuilderImpl<>(plugin, type);
    }

    @Override
    public Cooldowns cooldowns(String id) {
        return cooldowns.computeIfAbsent(id.toLowerCase(Locale.ROOT), key -> new CooldownsImpl());
    }

    @Override public Commands command(String name) { return new CommandsImpl(name); }

    @Override public SnowConfig config(Plugin plugin, String fileName) { return new SnowConfigImpl(plugin, fileName); }

    @Override public SnowText text(String mini) { return new SnowTextImpl(mini, Map.of()); }

    @Override public SnowItem item(Material material) { return new SnowItemImpl(new ItemStack(material)); }

    @Override public SnowItem item(ItemStack item) { return new SnowItemImpl(item.clone()); }

    @Override public SnowGui gui(Plugin plugin, String title) { return new SnowGuiImpl(plugin, text(title)); }

    @Override
    public SnowGui gui(Plugin plugin, ConfigurationSection section) {
        return GuiConfigLoader.load(plugin, section.getName(), section);
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        release(event.getPlugin());
    }

    public void shutdown() {
        pack.stop();
        Set<Plugin> owners = new HashSet<>(schedulers.keySet());
        owners.addAll(commands.owners());
        owners.addAll(configs.owners());
        owners.addAll(placeholders.owners());
        owners.addAll(guis.owners());
        owners.addAll(actions.owners());
        customs.values().forEach(registry -> owners.addAll(registry.owners()));
        owners.forEach(this::release);
    }

    private void release(Plugin owner) {
        guiManager.closeAll(owner);
        // 저장 설정이 있는 custom registry는 releaseAll 안에서 먼저 저장됨
        customs.values().forEach(registry -> registry.releaseAll(owner));
        SnowScheduler scheduler = schedulers.remove(owner);
        if (scheduler != null) scheduler.cancelAll();
        commands.releaseAll(owner);
        configs.releaseAll(owner);
        placeholders.releaseAll(owner);
        actions.releaseAll(owner);
        guis.releaseAll(owner);
        pack.release(owner);
    }
}
