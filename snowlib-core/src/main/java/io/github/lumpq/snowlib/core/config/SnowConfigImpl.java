package io.github.lumpq.snowlib.core.config;

import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.gui.GuiConfigLoader;
import io.github.lumpq.snowlib.core.item.SnowItemImpl;
import io.github.lumpq.snowlib.core.reload.AutoReload;
import io.github.lumpq.snowlib.core.reload.YamlDoctor;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.lang.invoke.MethodType;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;

public final class SnowConfigImpl implements SnowConfig {
    private record Default(String path, Object value, List<String> comments) {}

    private final Plugin plugin;
    private final String fileName;
    private final File file;
    private final List<Default> defaults = new ArrayList<>();
    private final List<Runnable> listeners = new ArrayList<>();
    private volatile YamlConfiguration yaml = new YamlConfiguration();
    private volatile boolean broken;

    public SnowConfigImpl(Plugin plugin, String fileName) {
        this.plugin = plugin;
        this.fileName = fileName;
        this.file = new File(plugin.getDataFolder(), fileName);
    }

    /** 파일에 없는 키만 추가되고 주석도 같이 들어감 */
    public SnowConfig defaults(String path, Object value, String... comments) {
        defaults.add(new Default(path, value, List.of(comments)));
        return this;
    }

    public SnowConfig onReload(Runnable listener) {
        listeners.add(listener);
        return this;
    }

    /** 파일 생성, 읽기, 기본값 병합, registry 등록까지 한 번에 */
    public SnowConfig load() {
        if (!file.exists()) create();
        read();
        applyDefaults();
        SnowImpl.get().configs().register(plugin, this);
        return this;
    }

    public void reload() {
        if (read()) {
            applyDefaults();
            for (Runnable listener : listeners) {
                try {
                    listener.run();
                } catch (RuntimeException e) { // 하나가 실패해도 나머지 설정은 계속 적용
                    plugin.getLogger().log(Level.SEVERE, fileName + " reload 처리 중 오류", e);
                }
            }
        }
    }

    public void save() {
        if (broken) return;
        try {
            yaml.save(file);
            SnowImpl.get().reloader().mark(file.toPath());
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, fileName + " 저장 실패", e);
        }
    }

    public String name() { return fileName; }

    public Plugin plugin() { return plugin; }

    public YamlConfiguration yaml() { return yaml; }

    // ---- 값 읽기 ----
    public <T> T read(String path, Class<T> type, T def) {
        T value = convert(yaml.get(path), type);
        return value != null ? value : def;
    }

    public String getString(String path, String def) { return read(path, String.class, def); }
    public int getInt(String path, int def) { return read(path, Integer.class, def); }
    public long getLong(String path, long def) { return read(path, Long.class, def); }
    public double getDouble(String path, double def) { return read(path, Double.class, def); }
    public boolean getBoolean(String path, boolean def) { return read(path, Boolean.class, def); }
    public List<String> getStringList(String path) { return yaml.getStringList(path); }
    public boolean contains(String path) { return yaml.contains(path, true); }

    public <E extends Enum<E>> E getEnum(String path, Class<E> type, E def) {
        return read(path, type, def);
    }

    /** "1h30m" 형식 또는 초 단위 숫자 */
    public Duration getDuration(String path, Duration def) {
        Object raw = yaml.get(path);
        if (raw instanceof Number n) return Duration.ofSeconds(n.longValue());
        if (raw instanceof String s) {
            try {
                return Arguments.duration("value").parser().apply(null, s);
            } catch (CommandException ignored) {
            }
        }
        return def;
    }

    public ConfigurationSection section(String path) {
        return yaml.getConfigurationSection(path);
    }

    public Set<String> keys(String path) {
        ConfigurationSection section = path.isEmpty() ? yaml : yaml.getConfigurationSection(path);
        return section == null ? Set.of() : section.getKeys(false);
    }

    public void set(String path, Object value) {
        yaml.set(path, value);
    }

    // ---- 텍스트: config에 prefix 키가 있으면 <prefix> 자동 치환 ----
    public SnowText text(String path) {
        return wrap(getString(path, ""), path);
    }

    public List<SnowText> texts(String path) {
        return getStringList(path).stream().map(line -> wrap(line, path)).toList();
    }

    @Override
    public SnowItem item(String path) {
        ConfigurationSection section = section(path);
        if (section == null) {
            throw new IllegalArgumentException("설정 섹션을 찾을 수 없습니다: " + path);
        }
        return SnowItemImpl.fromConfig(section);
    }

    @Override
    public SnowGui gui(String path) {
        ConfigurationSection section = yaml.getConfigurationSection(path);
        if (section == null) {
            throw new IllegalArgumentException(fileName + "에 '" + path + "' 항목이 없습니다.");
        }
        return GuiConfigLoader.load(plugin, path, section);
    }

    private SnowText wrap(String line, String path) {
        SnowText text = SnowText.of(line);
        String prefix = yaml.getString("prefix");
        return prefix == null || path.equals("prefix") ? text : text.raw("prefix", prefix);
    }

    // ---- 내부 ----
    private void create() {
        try {
            if (plugin.getResource(fileName) != null) {
                plugin.saveResource(fileName, false);
            } else {
                File parent = file.getParentFile();
                if (parent != null) {
                    Files.createDirectories(parent.toPath());
                }
                if (!file.createNewFile() && !file.isFile()) {
                    throw new IOException("파일을 생성할 수 없습니다: " + file);
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, fileName + " 생성 실패", e);
        }
    }

    private boolean read() {
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            String text = Files.readString(file.toPath());
            try {
                loaded.loadFromString(text);
            } catch (InvalidConfigurationException e) {
                broken = true; // 문법 오류 파일을 빈 값으로 덮어쓰지 않도록 저장 차단
                String problem = fileName + " " + YamlDoctor.explain(text, e.getMessage());
                plugin.getLogger().severe(problem + " (고칠 때까지 이전 값을 쓰고 저장하지 않습니다)");
                AutoReload.report(problem);
                return false;
            }
        } catch (IOException e) {
            broken = true;
            plugin.getLogger().log(Level.SEVERE, fileName + " 읽기 실패. 수정 전까지 저장하지 않습니다.", e);
            AutoReload.report(fileName + " 파일을 읽을 수 없습니다: " + e.getMessage());
            return false;
        }
        yaml = loaded;
        broken = false;
        return true;
    }

    private void applyDefaults() {
        boolean changed = false;
        for (Default d : defaults) {
            if (!yaml.contains(d.path(), true)) {
                yaml.set(d.path(), d.value());
                if (!d.comments().isEmpty()) yaml.setComments(d.path(), d.comments());
                changed = true;
            }
        }
        if (changed) save();
    }

    @SuppressWarnings("unchecked")
    private static <T> T convert(Object raw, Class<T> type) {
        if (raw == null) return null;
        Class<?> target = MethodType.methodType(type).wrap().returnType();
        if (target.isInstance(raw)) return (T) raw;
        if (raw instanceof Number n) {
            if (target == Integer.class) return (T) Integer.valueOf(n.intValue());
            if (target == Long.class) return (T) Long.valueOf(n.longValue());
            if (target == Double.class) return (T) Double.valueOf(n.doubleValue());
            if (target == Float.class) return (T) Float.valueOf(n.floatValue());
            if (target == Short.class) return (T) Short.valueOf(n.shortValue());
            if (target == Byte.class) return (T) Byte.valueOf(n.byteValue());
        }
        if (target == String.class) return (T) raw.toString();
        if (target.isEnum() && raw instanceof String s) {
            for (Object constant : target.getEnumConstants()) {
                if (((Enum<?>) constant).name().equalsIgnoreCase(s)) return (T) constant;
            }
        }
        return null;
    }
}
