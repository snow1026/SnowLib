package io.github.lumpq.snowlib.core;

import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.Platform;
import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.ai.BrainsImpl;
import io.github.lumpq.snowlib.core.combat.CombatImpl;
import io.github.lumpq.snowlib.core.command.CommandRegistryImpl;
import io.github.lumpq.snowlib.core.command.CommandsImpl;
import io.github.lumpq.snowlib.core.config.SnowConfigImpl;
import io.github.lumpq.snowlib.core.content.ContentImpl;
import io.github.lumpq.snowlib.core.data.DataStores;
import io.github.lumpq.snowlib.core.editor.WebEditor;
import io.github.lumpq.snowlib.core.event.EventBuilderImpl;
import io.github.lumpq.snowlib.core.gui.GuiConfigLoader;
import io.github.lumpq.snowlib.core.gui.GuiManager;
import io.github.lumpq.snowlib.core.gui.GuiRegistryImpl;
import io.github.lumpq.snowlib.core.gui.SnowGuiImpl;
import io.github.lumpq.snowlib.core.hook.Hooks;
import io.github.lumpq.snowlib.core.input.Inputs;
import io.github.lumpq.snowlib.core.item.SnowItemImpl;
import io.github.lumpq.snowlib.core.ledger.LedgerImpl;
import io.github.lumpq.snowlib.core.network.NetworkImpl;
import io.github.lumpq.snowlib.core.pack.SnowPackImpl;
import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.core.perf.TimedScheduler;
import io.github.lumpq.snowlib.core.platform.PlatformAdapter;
import io.github.lumpq.snowlib.core.platform.TextAdapter;
import io.github.lumpq.snowlib.core.registry.ActionRegistryImpl;
import io.github.lumpq.snowlib.core.registry.ConfigRegistryImpl;
import io.github.lumpq.snowlib.core.registry.CustomRegistryImpl;
import io.github.lumpq.snowlib.core.registry.PlaceholderRegistryImpl;
import io.github.lumpq.snowlib.core.reload.AutoReload;
import io.github.lumpq.snowlib.core.system.Systems;
import io.github.lumpq.snowlib.core.text.Languages;
import io.github.lumpq.snowlib.core.text.PapiBridge;
import io.github.lumpq.snowlib.core.text.SnowTextImpl;
import io.github.lumpq.snowlib.core.util.CooldownsImpl;
import io.github.lumpq.snowlib.core.version.VersionBridge;
import io.github.lumpq.snowlib.data.PlayerData;
import io.github.lumpq.snowlib.data.SnowDatabase;
import io.github.lumpq.snowlib.event.EventBuilder;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.input.FormResult;
import io.github.lumpq.snowlib.input.SnowForm;
import io.github.lumpq.snowlib.input.SnowInput;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.lookup.GameLookup;
import io.github.lumpq.snowlib.registry.CustomRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.Cooldowns;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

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
    private final Plugin library;
    private final Systems systems;
    private final ContentImpl content;
    private final CombatImpl combat;
    private final BrainsImpl brains;
    private final Inputs inputs;
    private final WebEditor editor;
    private final NetworkImpl network;
    private final DataStores data;
    private final LedgerImpl ledger;
    private final PerfImpl perf;
    private final Hooks hooks;
    private final Languages languages;
    private final AutoReload reloader;

    public SnowImpl(Plugin library, PlatformAdapter platform, VersionBridge bridge) {
        this.library = library;
        this.perf = new PerfImpl(library);
        this.hooks = new Hooks(library);
        this.network = new NetworkImpl(library, perf::tps);
        this.data = new DataStores(network.sessions());
        this.ledger = new LedgerImpl(library);
        this.pack = new SnowPackImpl(library);
        this.systems = new Systems(library);
        this.content = new ContentImpl(library, pack, systems);
        this.combat = new CombatImpl(library);
        this.brains = new BrainsImpl(library, platform.walker());
        this.languages = new Languages(library);
        this.reloader = new AutoReload(library);
        this.inputs = new Inputs(library);
        this.editor = new WebEditor(library);
        this.platform = platform;
        this.bridge = bridge;
        this.commands = new CommandRegistryImpl(platform, this::scheduler);
    }

    /** core 내부에서 쓰는 접근자 */
    public static SnowImpl get() {
        return (SnowImpl) SnowProvider.get();
    }

    public VersionBridge bridge() { return bridge; }

    public Plugin library() { return library; }

    @Override
    public SnowPackImpl pack() { return pack; }

    @Override
    public ContentImpl content() { return content; }

    @Override
    public Systems systems() { return systems; }

    @Override
    public CombatImpl combat() { return combat; }

    @Override
    public BrainsImpl brains() { return brains; }

    @Override
    public NetworkImpl network() { return network; }

    @Override
    public LedgerImpl ledger() { return ledger; }

    @Override
    public PerfImpl perf() { return perf; }

    @Override
    public Hooks hooks() { return hooks; }

    public Inputs inputs() { return inputs; }

    public Languages languages() { return languages; }

    public AutoReload reloader() { return reloader; }

    @Override
    public SnowLang lang(Plugin plugin, String standard, List<String> more) { return languages.load(plugin, standard, more); }

    @Override
    public String localeOf(CommandSender viewer) { return languages.localeOf(viewer); }

    @Override
    public void locale(Player player, String locale) { languages.locale(player, locale); }

    public WebEditor editor() { return editor; }

    @Override
    public CompletableFuture<Optional<String>> ask(SnowInput input, Player player) { return inputs.ask(input, player); }

    @Override
    public CompletableFuture<Optional<FormResult>> open(SnowForm form, Player player) { return inputs.open(form, player); }

    @Override
    public SnowDatabase sqlite(Plugin plugin, String file) { return data.sqlite(plugin, file); }

    @Override
    public SnowDatabase mysql(Plugin plugin, String host, int port, String database, String user, String password) {
        return data.mysql(plugin, host, port, database, user, password);
    }

    @Override
    public <T> PlayerData<T> playerData(Plugin plugin, String name, Class<T> type, Supplier<T> defaults, SnowDatabase database, Duration autoSave,
                                        Function<T, String> writer, Function<String, T> reader) {
        return data.players(plugin, name, type, defaults, database, autoSave, writer, reader);
    }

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
        return schedulers.computeIfAbsent(owner, plugin -> new TimedScheduler(platform.createScheduler(plugin), plugin.getName()));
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
        editor.stop();
        brains.stop();
        combat.stop();
        systems.stop(); // 상태와 위치를 되돌려야 하므로 데이터를 저장하기 전에
        content.stop();
        ledger.stop();
        pack.stop();
        Set<Plugin> owners = new HashSet<>(schedulers.keySet());
        owners.addAll(commands.owners());
        owners.addAll(configs.owners());
        owners.addAll(placeholders.owners());
        owners.addAll(guis.owners());
        owners.addAll(actions.owners());
        owners.addAll(data.owners());
        customs.values().forEach(registry -> owners.addAll(registry.owners()));
        owners.forEach(this::release);
        network.stop(); // 모든 데이터를 저장한 뒤 세션을 놓음
        perf.stop();
    }

    private void release(Plugin owner) {
        data.release(owner); // 가장 먼저, 작업을 취소하기 전에 남은 데이터를 저장함
        guiManager.closeAll(owner);
        inputs.release(owner);
        brains.release(owner);
        network.release(owner);
        hooks.release(owner);
        // 저장 설정이 있는 custom registry는 releaseAll 안에서 먼저 저장됨
        customs.values().forEach(registry -> registry.releaseAll(owner));
        SnowScheduler scheduler = schedulers.remove(owner);
        if (scheduler != null) scheduler.cancelAll();
        commands.releaseAll(owner);
        configs.releaseAll(owner);
        languages.release(owner);
        placeholders.releaseAll(owner);
        actions.releaseAll(owner);
        guis.releaseAll(owner);
        content.release(owner);
        systems.release(owner);
        pack.release(owner);
    }
}
