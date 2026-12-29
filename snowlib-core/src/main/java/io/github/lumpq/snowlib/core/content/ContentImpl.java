package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.content.CustomItem;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.content.CustomRecipe;
import io.github.lumpq.snowlib.content.Dialogue;
import io.github.lumpq.snowlib.content.Furniture;
import io.github.lumpq.snowlib.content.LootTable;
import io.github.lumpq.snowlib.content.Npc;
import io.github.lumpq.snowlib.content.Region;
import io.github.lumpq.snowlib.content.SnowContent;
import io.github.lumpq.snowlib.core.cutscene.Cutscenes;
import io.github.lumpq.snowlib.core.display.Holograms;
import io.github.lumpq.snowlib.core.display.Huds;
import io.github.lumpq.snowlib.core.gui.GuiConfigLoader;
import io.github.lumpq.snowlib.core.pack.CustomBlocks;
import io.github.lumpq.snowlib.core.pack.SnowPackImpl;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.reload.AutoReload;
import io.github.lumpq.snowlib.core.reload.YamlDoctor;
import io.github.lumpq.snowlib.core.system.Systems;
import io.github.lumpq.snowlib.core.util.Suggest;
import io.github.lumpq.snowlib.cutscene.Cutscene;
import io.github.lumpq.snowlib.display.Hologram;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.CustomBlock;
import io.github.lumpq.snowlib.pack.engine.AssetId;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.world.RoomLayout;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Stream;

public final class ContentImpl implements SnowContent {
    record Owned<T>(Plugin owner, T value) {}

    /** content 폴더의 종류. 다른 항목을 참조하는 것은 뒤에 둠 */
    public enum Kind {
        STATS, GAUGES, DAMAGE_TYPES, DAMAGE_STAGES, STATUSES, ABILITIES, CURRENCIES, TRACKS, AFFIXES, SLOTS, SETS,
        ITEMS, FURNITURE, RECIPES, HOLOGRAMS, HUDS, CUTSCENES, LOOT, MOBS, ORES, REGIONS, DIALOGUES, NPCS, GUIS,
        UNLOCKS, PROFILES, OBJECTIVES, GROUPS, INSTANCES, LEADERBOARDS, SCHEDULES, ENCHANTS, PETS, LAYOUTS
    }

    private final Plugin plugin;
    private final SnowPackImpl pack;
    private final CustomItems itemUses;
    private final Recipes recipeBook;
    private final FurnitureWorld furnitureWorld;
    private final Map<String, Owned<CustomItem.Definition>> items = new ConcurrentHashMap<>();
    private final Map<String, Owned<Furniture.Definition>> furniture = new ConcurrentHashMap<>();
    private final Map<String, Owned<CustomRecipe>> recipes = new ConcurrentHashMap<>();
    private final Map<String, Owned<Hologram.Definition>> holograms = new ConcurrentHashMap<>();
    private final Map<String, Owned<Hud.Definition>> huds = new ConcurrentHashMap<>();
    private final Map<String, Owned<Cutscene.Definition>> cutscenes = new ConcurrentHashMap<>();
    private final Holograms hologramWorld;
    private final Huds hudScreens;
    private final Cutscenes scenes;
    private final LootTables loot = new LootTables(this);
    private final Mobs mobs = new Mobs(this);
    private final Ores ores;
    private final Regions regions = new Regions(this);
    private final Dialogues dialogues = new Dialogues(this);
    private final Npcs npcs = new Npcs(this);
    private final Layouts layouts = new Layouts(this);
    private final Map<Kind, Store<?>> stores = new EnumMap<>(Kind.class);
    private final Systems systems;
    private final Map<String, Runnable> coded = new ConcurrentHashMap<>(); // 코드로 등록한 항목을 지우는 방법: 플러그인/종류/이름
    private final List<String> problems = Collections.synchronizedList(new ArrayList<>()); // 마지막으로 읽을 때 건너뛴 항목
    private final Map<String, List<Runnable>> loaded = new ConcurrentHashMap<>(); // 설정 파일별로 등록한 항목을 지우는 방법
    private final Map<String, Map<String, ConfigurationSection>> lastFiles = new ConcurrentHashMap<>(); // 문법이 맞던 마지막 내용
    private final Map<String, ConfigurationSection> lastEntries = new ConcurrentHashMap<>(); // 등록에 성공한 마지막 내용
    private SnowConfig config;

    public ContentImpl(Plugin plugin, SnowPackImpl pack, Systems systems) {
        this.plugin = plugin;
        this.systems = systems;
        this.pack = pack;
        this.itemUses = new CustomItems(this);
        this.recipeBook = new Recipes(this);
        this.furnitureWorld = new FurnitureWorld(this);
        this.hologramWorld = new Holograms(plugin);
        this.hudScreens = new Huds(plugin);
        this.scenes = new Cutscenes(plugin);
        this.ores = new Ores(this, pack);
        stores.putAll(Map.of(Kind.LOOT, loot.store, Kind.MOBS, mobs.store, Kind.ORES, ores.store, Kind.REGIONS, regions.store,
                Kind.DIALOGUES, dialogues.store, Kind.NPCS, npcs.store));
        stores.put(Kind.LAYOUTS, layouts.store);
        systems.stores().forEach((name, store) -> stores.put(Kind.valueOf(name.toUpperCase(Locale.ROOT)), store));
    }

    /** 끈 구성 요소의 yml은 읽지 않음 */
    private boolean disabled(Kind kind) { return !systems.enabled() && systems.stores().containsKey(kind.name().toLowerCase(Locale.ROOT)); }

    /** 설정을 읽기 전에 기본값을 넣음 */
    public static SnowConfig defaults(SnowConfig config) {
        return config
                .defaults("content.cooldown-message", "<red><seconds>초 뒤에 사용할 수 있습니다", "커스텀 아이템의 대기시간이 남았을 때 액션바에 표시. 비우면 표시하지 않음")
                .defaults("content.no-permission-message", "<red>사용할 권한이 없습니다")
                .defaults("content.discover-recipes", true, "접속한 플레이어의 제작법 책에 커스텀 제작법을 바로 표시할지 여부");
    }

    public void start(SnowConfig target) {
        config = target;
        for (var listener : List.of(itemUses, recipeBook, furnitureWorld, hologramWorld, hudScreens, scenes, loot, mobs, ores, regions, npcs)) Bukkit.getPluginManager().registerEvents(listener, plugin);
        reload();
        target.onReload(this::reload);
        mobs.start();
        pack.onBuilt(() -> {
            recipeBook.ready();
            ores.retry();
            hudScreens.rebuilt();
        });
    }

    public void stop() {
        furnitureWorld.stop();
        hologramWorld.stop();
        hudScreens.stop();
        scenes.stop();
        mobs.stop();
        regions.stop();
        npcs.stop();
        recipeBook.clear();
    }

    public void release(Plugin owner) {
        String prefix = owner.getName() + "/";
        loaded.keySet().removeIf(key -> key.startsWith(prefix));
        coded.keySet().removeIf(key -> key.startsWith(prefix));
        lastEntries.keySet().removeIf(key -> key.startsWith(prefix));
        items.forEach((id, entry) -> {
            if (entry.owner() == owner) systems.traits().forget(id);
        });
        items.values().removeIf(entry -> entry.owner() == owner);
        furniture.values().removeIf(entry -> entry.owner() == owner);
        drop(holograms, owner, hologramWorld::remove);
        drop(huds, owner, hudScreens::remove);
        scenes.release(owner);
        stores.values().forEach(store -> store.release(owner));
        cutscenes.values().removeIf(entry -> entry.owner() == owner);
        if (recipes.values().removeIf(entry -> entry.owner() == owner) && owner != plugin) recipeBook.refresh();
    }

    private static <T> void drop(Map<String, Owned<T>> map, Plugin owner, Consumer<String> after) {
        map.forEach((id, entry) -> {
            if (entry.owner() == owner && map.remove(id, entry)) after.accept(id);
        });
    }

    Plugin plugin() { return plugin; }

    boolean packBuilding() { return pack.isBuilding(); }

    String setting(String path, String def) { return config == null ? def : config.getString(path, def); }

    boolean setting(String path, boolean def) { return config == null ? def : config.getBoolean(path, def); }

    // ---- 파일 ----
    /**
     * content 폴더 전체를 다시 읽음. 문제가 있는 항목만 건너뜀.
     *
     * @return 건너뛴 항목과 이유
     */
    public synchronized List<String> reload() {
        problems.clear();
        recipeBook.forgetWarnings();
        Path root = plugin.getDataFolder().toPath().resolve("content");
        for (Kind kind : Kind.values()) {
            if (disabled(kind)) continue;
            String name = kind.name().toLowerCase(Locale.ROOT);
            Path folder = root.resolve(name);
            unload(plugin.getName() + "/" + name);
            try {
                Files.createDirectories(folder);
                List<Path> files;
                try (Stream<Path> stream = Files.walk(folder)) {
                    files = stream.filter(file -> file.toString().toLowerCase(Locale.ROOT).endsWith(".yml")).sorted().toList();
                }
                for (Path file : files) {
                    YamlConfiguration yaml = new YamlConfiguration();
                    yaml.options().pathSeparator('\0'); // 이름에 .을 쓸 수 있게 함
                    String origin = "content/" + name + "/" + folder.relativize(file).toString().replace('\\', '/');
                    String source = plugin.getName() + "/" + name;
                    String text = Files.readString(file);
                    try {
                        yaml.loadFromString(text);
                    } catch (InvalidConfigurationException e) {
                        Map<String, ConfigurationSection> old = lastFiles.getOrDefault(origin, Map.of());
                        problem(plugin, origin + " 문법 오류: " + YamlDoctor.explain(text, e.getMessage()) + (old.isEmpty() ? "" : " 고칠 때까지 이전 내용을 유지합니다."));
                        load(plugin, kind, source, origin, old, null);
                        continue;
                    }
                    YamlDoctor.duplicates(text).forEach(each -> problem(plugin, origin + " " + each));
                    Map<String, ConfigurationSection> entries = sections(yaml);
                    lastFiles.put(origin, entries);
                    load(plugin, kind, source, origin, entries, text);
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "content/" + name + " 폴더를 읽을 수 없습니다.", e);
            }
        }
        recipeBook.refresh();
        SnowImpl.get().reloader().markContent();
        return List.copyOf(problems);
    }

    private void problem(Plugin owner, String message) {
        problems.add(message);
        AutoReload.report(message);
        owner.getLogger().warning(message);
    }

    /** 항목 안에서는 다시 .으로 하위 값을 찾을 수 있게 옮김 */
    private static Map<String, ConfigurationSection> sections(ConfigurationSection yaml) {
        Map<String, ConfigurationSection> result = new LinkedHashMap<>();
        YamlConfiguration holder = new YamlConfiguration();
        int index = 0;
        for (String key : yaml.getKeys(false)) {
            ConfigurationSection section = yaml.getConfigurationSection(key);
            result.put(key, section == null ? null : holder.createSection("s" + index++, plain(section)));
        }
        return result;
    }

    private static Map<String, Object> plain(ConfigurationSection section) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            Object value = section.get(key);
            result.put(key, value instanceof ConfigurationSection child ? plain(child) : value);
        }
        return result;
    }

    private void unload(String source) {
        List<Runnable> old = loaded.remove(source);
        if (old != null) old.forEach(Runnable::run);
    }

    /** @param text 파일 내용; 잘못된 줄을 찾는 데 씀. 없으면 null */
    private void load(Plugin owner, Kind kind, String source, String origin, Map<String, ConfigurationSection> entries, String text) {
        List<Runnable> undo = loaded.computeIfAbsent(source, key -> new ArrayList<>());
        entries.forEach((name, section) -> {
            String key = source + "#" + origin + "#" + name;
            try {
                if (section == null) throw new IllegalArgumentException("설정이 비어 있습니다.");
                add(owner, kind, name, section, undo);
                lastEntries.put(key, section);
            } catch (IllegalArgumentException | IllegalStateException e) {
                int line = text == null ? 0 : YamlDoctor.locate(text, name, String.valueOf(e.getMessage()));
                problem(owner, origin + (line > 0 ? " " + line + "번째 줄," : "의") + " '" + name + "' 항목을 건너뜁니다: " + e.getMessage() + (restore(owner, kind, name, key, undo) ? " 고칠 때까지 이전 내용을 유지합니다." : ""));
            }
        });
    }

    /** 고치는 동안 서버에서 사라지지 않게 마지막으로 성공한 내용을 다시 넣음 */
    private boolean restore(Plugin owner, Kind kind, String name, String key, List<Runnable> undo) {
        ConfigurationSection old = lastEntries.get(key);
        if (old == null) return false;
        try {
            add(owner, kind, name, old, undo);
            return true;
        } catch (IllegalArgumentException | IllegalStateException e) {
            return false;
        }
    }

    /** @param undo 등록을 취소하는 방법을 넣을 목록 */
    private void add(Plugin owner, Kind kind, String name, ConfigurationSection section, List<Runnable> undo) {
        switch (kind) {
            case ITEMS -> {
                String id = id(owner, name).toString();
                CustomItem.Definition definition = ContentLoader.item(name, section);
                systems.traits().define(id, section);
                Runnable forget = put(items, owner, name, definition);
                undo.add(() -> {
                    forget.run();
                    if (!items.containsKey(id)) systems.traits().forget(id);
                });
            }
            case FURNITURE -> undo.add(put(furniture, owner, name, ContentLoader.furniture(name, section)));
            case HOLOGRAMS -> {
                Hologram.Definition definition = ContentLoader.hologram(section);
                Runnable forget = put(holograms, owner, name, definition);
                String id = id(owner, name).toString();
                hologramWorld.put(id, definition);
                undo.add(() -> {
                    forget.run();
                    if (!holograms.containsKey(id)) hologramWorld.remove(id);
                });
            }
            case HUDS -> {
                Hud.Definition definition = ContentLoader.hud(section);
                Runnable forget = put(huds, owner, name, definition);
                String id = id(owner, name).toString();
                hudScreens.put(id, definition);
                undo.add(() -> {
                    forget.run();
                    if (!huds.containsKey(id)) hudScreens.remove(id);
                });
            }
            case GUIS -> {
                SnowRegistry.guis().register(owner, name, GuiConfigLoader.load(owner, name, section));
                undo.add(() -> SnowRegistry.guis().unregister(owner.getName().toLowerCase(Locale.ROOT) + ":" + name.toLowerCase(Locale.ROOT)));
            }
            case CUTSCENES -> undo.add(put(cutscenes, owner, name, ContentLoader.cutscene(section)));
            case RECIPES -> {
                for (CustomRecipe recipe : ContentLoader.recipes(name, section)) undo.add(put(recipes, owner, recipe.id(), qualify(owner, recipe)));
            }
            default -> undo.add(stores.get(kind).load(owner, id(owner, name).toString(), name, section));
        }
    }

    private static Kind kind(String name) {
        for (Kind value : Kind.values()) if (value.name().equalsIgnoreCase(name)) return value;
        throw new IllegalArgumentException("없는 종류: " + name + "." + Suggest.hint(name, Arrays.stream(Kind.values()).map(value -> value.name().toLowerCase(Locale.ROOT)).toList()));
    }

    @Override
    public void define(Plugin owner, String kind, String name, Map<String, ?> values) { defineEntry(owner, kind, name, values); }

    /** @return 전체 ID */
    public synchronized String defineEntry(Plugin owner, String kindName, String name, Map<String, ?> values) {
        Kind kind = kind(kindName);
        if (disabled(kind)) throw new IllegalStateException("SnowLibrary의 config.yml에서 systems.enabled가 꺼져 있습니다.");
        ConfigurationSection section = new YamlConfiguration().createSection("entry");
        fill(section, values);
        List<Runnable> undo = new ArrayList<>();
        try {
            add(owner, kind, name, section, undo);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(kindName + " '" + name + "': " + e.getMessage(), e);
        }
        coded.put(owner.getName() + "/" + kind + "/" + name, () -> undo.forEach(Runnable::run));
        if (kind == Kind.ITEMS || kind == Kind.RECIPES || kind == Kind.FURNITURE) recipeBook.refresh();
        return id(owner, name).toString();
    }

    private static void fill(ConfigurationSection section, Map<?, ?> values) {
        values.forEach((key, value) -> {
            if (!(value instanceof Map<?, ?> child)) {
                section.set(String.valueOf(key), value);
                return;
            }
            ConfigurationSection old = section.getConfigurationSection(String.valueOf(key));
            fill(old != null ? old : section.createSection(String.valueOf(key)), child);
        });
    }

    @Override
    public synchronized boolean undefine(Plugin owner, String kindName, String name) {
        Kind kind = kind(kindName);
        Runnable undo = coded.remove(owner.getName() + "/" + kind + "/" + name);
        if (undo == null) return false;
        undo.run();
        if (kind == Kind.ITEMS || kind == Kind.RECIPES || kind == Kind.FURNITURE) recipeBook.refresh();
        return true;
    }

    @Override
    public void defineItems(SnowConfig config) { define(config, Kind.ITEMS); }

    @Override
    public void defineRecipes(SnowConfig config) { define(config, Kind.RECIPES); }

    @Override
    public void defineFurniture(SnowConfig config) { define(config, Kind.FURNITURE); }

    @Override
    public void defineHolograms(SnowConfig config) { define(config, Kind.HOLOGRAMS); }

    @Override
    public void defineHuds(SnowConfig config) { define(config, Kind.HUDS); }

    @Override
    public void defineCutscenes(SnowConfig config) { define(config, Kind.CUTSCENES); }

    /**
     * 명령어로 만든 항목을 yml에 적고 다시 읽음. 이미 있는 이름이면 그 파일을 고치고, 없으면 created.yml에 추가함.
     *
     * @param change 항목을 고치는 함수. false를 돌려주면 항목을 지움
     */
    public synchronized List<String> edit(Kind kind, String name, Predicate<ConfigurationSection> change) throws IOException {
        Path folder = plugin.getDataFolder().toPath().resolve("content").resolve(kind.name().toLowerCase(Locale.ROOT));
        Files.createDirectories(folder);
        Path target = folder.resolve("created.yml");
        try (Stream<Path> stream = Files.walk(folder)) {
            for (Path file : stream.filter(each -> each.toString().toLowerCase(Locale.ROOT).endsWith(".yml")).sorted().toList()) {
                if (read(file).isConfigurationSection(name)) target = file;
            }
        }
        YamlConfiguration yaml = Files.exists(target) ? read(target) : new YamlConfiguration();
        yaml.options().pathSeparator('\0');
        ConfigurationSection section = yaml.getConfigurationSection(name);
        // 하위 값을 .으로 찾을 수 있게 따로 고친 뒤 되돌려 넣음
        ConfigurationSection copy = new YamlConfiguration().createSection("entry", section == null ? Map.of() : plain(section));
        yaml.set(name, change.test(copy) ? plain(copy) : null);
        yaml.save(target.toFile());
        return reload();
    }

    /** 웹 편집기용: 종류별, 이름별 내용. 문법 오류가 있는 파일은 건너뜀 */
    public Map<String, Map<String, Object>> export() throws IOException {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Kind kind : Kind.values()) {
            String name = kind.name().toLowerCase(Locale.ROOT);
            Map<String, Object> entries = new TreeMap<>();
            Path folder = plugin.getDataFolder().toPath().resolve("content").resolve(name);
            Files.createDirectories(folder);
            try (Stream<Path> stream = Files.walk(folder)) {
                for (Path file : stream.filter(each -> each.toString().toLowerCase(Locale.ROOT).endsWith(".yml")).sorted().toList()) {
                    try {
                        entries.putAll(plain(read(file)));
                    } catch (IOException ignored) {
                        // 파일 화면에서 직접 고칠 수 있음
                    }
                }
            }
            result.put(name, entries);
        }
        return result;
    }

    @Override
    public void define(SnowConfig config, String kind) { define(config, kind(kind)); }

    private static YamlConfiguration read(Path file) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().pathSeparator('\0');
        try {
            yaml.load(file.toFile());
        } catch (InvalidConfigurationException e) {
            throw new IOException(file.getFileName() + " 문법 오류: " + e.getMessage(), e);
        }
        return yaml;
    }

    private void define(SnowConfig config, Kind kind) {
        if (disabled(kind)) throw new IllegalStateException("SnowLibrary의 config.yml에서 systems.enabled가 꺼져 있습니다.");
        String source = config.plugin().getName() + "/" + config.name() + "#" + kind;
        boolean first = !loaded.containsKey(source);
        Runnable read = () -> {
            unload(source);
            Map<String, ConfigurationSection> entries = new LinkedHashMap<>();
            for (String key : config.keys("")) if (config.section(key) != null) entries.put(key, config.section(key));
            String text = null;
            try {
                text = Files.readString(config.plugin().getDataFolder().toPath().resolve(config.name()));
            } catch (IOException ignored) {
                // 줄 번호만 알려 주지 못함
            }
            load(config.plugin(), kind, source, config.name(), entries, text);
            recipeBook.refresh();
        };
        read.run();
        if (first) config.onReload(read);
    }

    // ---- 등록 ----
    private AssetId id(Plugin owner, String name) {
        return name.contains(":") || owner == plugin ? pack.parseId(name) : AssetId.of(owner.getName(), name);
    }

    /** @return 등록을 취소하는 방법 */
    private <T> Runnable put(Map<String, Owned<T>> map, Plugin owner, String name, T value) {
        String id = id(owner, name).toString();
        Owned<T> entry = new Owned<>(owner, value);
        map.compute(id, (key, old) -> {
            if (old != null && old.owner() != owner) throw new IllegalStateException("'" + id + "'는 이미 " + old.owner().getName() + " 플러그인이 등록함");
            return entry;
        });
        return () -> map.remove(id, entry);
    }

    private CustomRecipe qualify(Plugin owner, CustomRecipe recipe) {
        Map<Character, String> keys = new HashMap<>();
        recipe.keys().forEach((key, item) -> keys.put(key, normal(item)));
        return new CustomRecipe(id(owner, recipe.id()).toString(), recipe.type(), normal(recipe.result()), recipe.amount(), recipe.shape(), keys,
                recipe.ingredients().stream().map(ContentImpl::normal).toList(), recipe.experience(), recipe.ticks());
    }

    private static String normal(String item) { return item.trim().toLowerCase(Locale.ROOT); }

    @Override
    public CustomItem registerItem(Plugin plugin, String name, CustomItem.Definition definition) { return registerItem(plugin, name, definition, Map.of()); }

    @Override
    public CustomItem registerItem(Plugin plugin, String name, CustomItem.Definition definition, Map<String, ?> traits) {
        ConfigurationSection section = new YamlConfiguration().createSection("entry");
        fill(section, traits);
        String id = id(plugin, name).toString();
        systems.traits().define(id, section);
        put(items, plugin, name, definition);
        recipeBook.refresh();
        return new CustomItem(id);
    }

    @Override
    public CustomRecipe registerRecipe(Plugin plugin, CustomRecipe recipe) {
        CustomRecipe qualified = qualify(plugin, recipe);
        put(recipes, plugin, qualified.id(), qualified);
        recipeBook.refresh();
        return qualified;
    }

    @Override
    public Furniture registerFurniture(Plugin plugin, String name, Furniture.Definition definition) {
        put(furniture, plugin, name, definition);
        recipeBook.refresh();
        return new Furniture(id(plugin, name).toString());
    }

    @Override
    public Hologram registerHologram(Plugin plugin, String name, Hologram.Definition definition) {
        put(holograms, plugin, name, definition);
        String id = id(plugin, name).toString();
        hologramWorld.put(id, definition);
        return new Hologram(id);
    }

    @Override
    public boolean updateHologram(Hologram hologram, List<String> lines) {
        Owned<Hologram.Definition> old = holograms.get(hologram.id());
        if (old == null) return false;
        Hologram.Definition next = old.value().withLines(lines);
        holograms.put(hologram.id(), new Owned<>(old.owner(), next));
        hologramWorld.put(hologram.id(), next);
        return true;
    }

    @Override
    public boolean moveHologram(Hologram hologram, Location to) {
        Owned<Hologram.Definition> old = holograms.get(hologram.id());
        if (old == null) return false;
        Hologram.Definition next = old.value().at(to);
        holograms.put(hologram.id(), new Owned<>(old.owner(), next));
        hologramWorld.put(hologram.id(), next);
        return true;
    }

    @Override
    public boolean removeHologram(Hologram hologram) {
        if (holograms.remove(hologram.id()) == null) return false;
        hologramWorld.remove(hologram.id());
        return true;
    }

    @Override
    public List<Hologram> holograms() { return sorted(holograms, Hologram::new); }

    @Override
    public Hud registerHud(Plugin plugin, String name, Hud.Definition definition) {
        put(huds, plugin, name, definition);
        String id = id(plugin, name).toString();
        hudScreens.put(id, definition);
        return new Hud(id);
    }

    @Override
    public void showHud(Hud hud, Player player, boolean visible) { hudScreens.show(hud.id(), player, visible); }

    @Override
    public List<Hud> huds() {
        Set<String> ids = new TreeSet<>(huds.keySet());
        ids.addAll(hudScreens.overlayIds());
        return ids.stream().map(Hud::new).toList();
    }

    /** 액션바 메시지를 HUD와 함께 그렸으면 true. false면 직접 보내야 함 */
    public boolean showMessage(Player player, String mini) { return hudScreens.message(player, mini); }

    @Override
    public Cutscene registerCutscene(Plugin plugin, String name, Cutscene.Definition definition) {
        put(cutscenes, plugin, name, definition);
        return new Cutscene(id(plugin, name).toString());
    }

    @Override
    public CompletableFuture<Boolean> playCutscene(Cutscene cutscene, Player player) {
        Owned<Cutscene.Definition> found = cutscenes.get(cutscene.id());
        if (found == null) return CompletableFuture.failedFuture(new IllegalArgumentException("등록되지 않은 장면: " + cutscene.id()));
        return scenes.play(found.value(), found.owner(), player);
    }

    @Override
    public boolean stopCutscene(Player player) { return scenes.stop(player); }

    @Override
    public List<Cutscene> cutscenes() { return sorted(cutscenes, Cutscene::new); }

    // ---- 조회 ----
    Owned<CustomItem.Definition> itemDefinition(String id) { return items.get(id); }

    Owned<Furniture.Definition> furnitureDefinition(String id) { return furniture.get(id); }

    /** 콘텐츠 ID와 바닐라 이름을 비교할 수 있는 형태로 맞춤 */
    public String fullId(String text) { return text.contains(":") ? text.toLowerCase(Locale.ROOT) : id(text); }

    /** 채굴 권한을 확인하려고 부른 가짜 블록 파괴 이벤트인지 */
    public boolean probing() { return Probe.active(); }

    @Override
    public LivingEntity spawnMob(CustomMob mob, Location location, int level) { return mobs.spawn(mob.id(), location, level); }

    @Override
    public int mobLevel(Entity entity) { return mobs.levelOf(entity); }

    /** 커스텀 몹의 stats와 abilities. 없으면 null */
    public ConfigurationSection mobGrants(Entity entity) { return mobs.grants(entity); }

    public String mobDamageType(Entity entity) { return mobs.damageType(entity); }

    /** 짧은 이름을 ID로 바꿈 */
    String id(String text) { return pack.parseId(text).toString(); }

    /** 드롭 설정(아이템 ID나 loot:이름)을 아이템으로 바꿈. 찾을 수 없으면 null */
    public List<ItemStack> drops(String text, int amount, Player player, ItemStack tool) { return loot.resolve(text, amount, player, tool, 0); }

    /** 드롭 테이블에 적은 경험치. 섬세한 손길로 자기 자신이 나올 때는 0 */
    public int lootExperience(String text, ItemStack tool) {
        LootTables.Table table = loot.table(text);
        return table == null || table.silkTouch() != null && tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0 ? 0 : table.experience().pick();
    }

    @Override
    public List<LootTable> lootTables() { return loot.store.ids().stream().map(LootTable::new).toList(); }

    @Override
    public List<ItemStack> loot(LootTable table, Player player, ItemStack tool) {
        LootTables.Table found = loot.store.get(table.id());
        return found == null ? List.of() : loot.roll(found, player, tool, 0);
    }

    @Override
    public List<CustomMob> mobs() { return mobs.store.ids().stream().map(CustomMob::new).toList(); }

    @Override
    public LivingEntity spawnMob(CustomMob mob, Location location) { return mobs.spawn(mob.id(), location); }

    @Override
    public CustomMob mobOf(Entity entity) {
        String id = mobs.idOf(entity);
        return id == null ? null : new CustomMob(id);
    }

    @Override
    public List<Region> regions() { return regions.store.ids().stream().map(Region::new).toList(); }

    @Override
    public List<Region> regionsAt(Location location) { return regions.at(location); }

    /** 치환자용 */
    public String regionName(Location location) { return regions.name(location); }

    public boolean allows(Player player, Location at, io.github.lumpq.snowlib.hook.Protection.Action action) { return regions.allows(player, at, action); }

    @Override
    public List<Npc> npcs() { return npcs.store.ids().stream().map(Npc::new).toList(); }

    @Override
    public Npc npcOf(Entity entity) {
        String id = npcs.idOf(entity);
        return id == null ? null : new Npc(id);
    }

    @Override
    public Entity npcEntity(Npc npc) { return npcs.entity(npc.id()); }

    private Collection<String> idsOf(Kind kind) {
        return switch (kind) {
            case ITEMS -> items.keySet();
            case FURNITURE -> furniture.keySet();
            case RECIPES -> recipes.keySet();
            case HOLOGRAMS -> holograms.keySet();
            case HUDS -> huds().stream().map(Hud::id).toList();
            case CUTSCENES -> cutscenes.keySet();
            case GUIS -> SnowRegistry.guis().keys();
            default -> stores.get(kind).ids();
        };
    }

    /** snowlib에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀 */
    @Override
    public String resolve(String kindName, String text) {
        String first = id(text);
        if (text.contains(":")) return first;
        Collection<String> ids = idsOf(kind(kindName));
        if (ids.contains(first)) return first;
        String name = first.substring(first.indexOf(':') + 1);
        List<String> found = ids.stream().filter(id -> id.substring(id.indexOf(':') + 1).equals(name)).toList();
        return found.size() == 1 ? found.getFirst() : first;
    }

    @Override
    public List<String> ids(String kind) { return idsOf(kind(kind)).stream().sorted().toList(); }

    @Override
    public boolean exists(String kind, String id) { return idsOf(kind(kind)).contains(id); }

    @Override
    public RoomLayout layout(String id) { return layouts.get(resolve("layouts", id)); }

    @Override
    public List<String> layouts() { return layouts.store.ids(); }

    @Override
    public File structureFile(String name) {
        String file = name.endsWith(".nbt") ? name.substring(0, name.length() - 4) : name;
        if (!file.matches("[A-Za-z0-9_.-]+(/[A-Za-z0-9_.-]+)*") || file.contains("..")) throw new IllegalArgumentException("구조물 이름에는 영문, 숫자, _, -, /만 쓸 수 있습니다: " + name);
        return plugin.getDataFolder().toPath().resolve("structures").resolve(file + ".nbt").toFile();
    }

    @Override
    public List<Dialogue> dialogues() { return dialogues.store.ids().stream().map(Dialogue::new).toList(); }

    @Override
    public boolean startDialogue(Dialogue dialogue, Player player, Entity speaker) { return dialogues.start(dialogue.id(), player, speaker); }

    /** 짧은 이름으로 시작 */
    boolean startDialogue(String name, Player player, Entity speaker) { return dialogues.start(id(name), player, speaker); }

    /** 바닐라 재료나 태그를 뜻하는 ID인지 */
    static boolean vanilla(String id) { return !id.contains(":") || id.startsWith("minecraft:") || id.startsWith("#"); }

    /** 새 블록은 예전처럼 노트블록이 들어가는 곳에 쓸 수 있음 */
    boolean usableInVanilla(String id) {
        Owned<CustomItem.Definition> item = items.get(id);
        return item != null ? item.value().vanillaCrafting() : !furniture.containsKey(id);
    }

    @Override
    public Optional<ItemStack> item(String text, int amount, CommandSender viewer) {
        String id = normal(text);
        if (vanilla(id)) {
            Material material = Material.matchMaterial(id);
            return material == null || !material.isItem() || material.isAir() ? Optional.empty() : Optional.of(new ItemStack(material, amount));
        }
        Owned<CustomItem.Definition> item = items.get(id);
        if (item != null) {
            return Optional.of(systems.traits().create(id, SnowItem.of(item.value().item().build(viewer)).amount(amount).data(SnowItem.ID_KEY, PersistentDataType.STRING, id).build(viewer)));
        }
        CustomBlock block = new CustomBlock(id);
        if (pack.customBlocks().contains(block)) return Optional.of(block.item(amount));
        Owned<Furniture.Definition> found = furniture.get(id);
        return found == null ? Optional.empty() : Optional.of(SnowItem.of(found.value().item().build(viewer)).amount(amount)
                .data(FurnitureWorld.FURNITURE, PersistentDataType.STRING, id).build(viewer));
    }

    @Override
    public String idOf(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        String id = SnowItem.idOf(item);
        if (id != null && items.containsKey(id)) return id;
        id = SnowItem.get(item, CustomBlocks.ITEM, PersistentDataType.STRING);
        return id != null ? id : SnowItem.get(item, FurnitureWorld.FURNITURE, PersistentDataType.STRING);
    }

    @Override
    public List<String> ids() {
        Set<String> result = new TreeSet<>(items.keySet());
        pack.customBlocks().forEach(block -> result.add(block.id()));
        result.addAll(furniture.keySet());
        return List.copyOf(result);
    }

    @Override
    public CustomItem customItem(ItemStack stack) {
        String id = stack == null || stack.getType().isAir() ? null : SnowItem.idOf(stack);
        return id != null && items.containsKey(id) ? new CustomItem(id) : null;
    }

    @Override
    public List<CustomItem> customItems() { return sorted(items, CustomItem::new); }

    @Override
    public List<CustomRecipe> recipes() {
        return new TreeMap<>(recipes).values().stream().map(Owned::value).toList();
    }

    @Override
    public List<Furniture> furniture() { return sorted(furniture, Furniture::new); }

    private static <T> List<T> sorted(Map<String, ?> map, Function<String, T> type) {
        return map.keySet().stream().sorted().map(type).toList();
    }

    // ---- 가구 ----
    @Override
    public Entity placeFurniture(Furniture value, Block block, float yaw) { return furnitureWorld.place(value.id(), block, yaw); }

    @Override
    public Furniture furnitureOf(Entity entity) { return furnitureWorld.of(entity); }

    @Override
    public boolean removeFurniture(Entity entity) { return furnitureWorld.remove(entity); }

    /** 점검용: 등록하지 않고 서버 제작법으로 바꿔 봄 */
    public void checkRecipe(CustomRecipe recipe) { recipeBook.build(recipe, Objects.requireNonNull(NamespacedKey.fromString(recipe.id()))); }
}
