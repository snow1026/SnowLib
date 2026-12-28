package io.github.lumpq.snowlib.core.text;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.text.Tags;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 플러그인마다 읽은 번역과 &lt;t:이름&gt; 처리 */
public final class Languages {
    private static final NamespacedKey LOCALE = Objects.requireNonNull(NamespacedKey.fromString("snowlib:locale"));
    private static final Set<String> PLURAL = Set.of("zero", "one", "two", "few", "many", "other");

    private final Plugin library;
    private final Map<String, Bundle> bundles = new ConcurrentHashMap<>(); // 소문자 플러그인 이름
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private volatile String standard = "ko_kr";

    public Languages(Plugin library) {
        this.library = library;
    }

    public static SnowConfig defaults(SnowConfig config) {
        return config.defaults("language.default", "ko_kr", "lang 폴더의 번역 중 플레이어의 언어가 없을 때 쓸 언어");
    }

    /** SnowLibrary 폴더의 lang을 읽음 */
    public void start(SnowConfig config) {
        standard = normal(config.getString("language.default", "ko_kr"));
        load(library, standard, List.of());
        config.onReload(() -> {
            standard = normal(config.getString("language.default", "ko_kr"));
            load(library, standard, List.of());
        });
    }

    /** SnowLibrary 폴더의 lang에 파일이 생기거나 없어졌을 때 */
    public void reload() { load(library, standard, List.of()); }

    public SnowLang load(Plugin plugin, String standard, List<String> more) {
        String name = plugin.getName().toLowerCase(Locale.ROOT);
        Bundle bundle = bundles.get(name);
        if (bundle == null || bundle.plugin != plugin || !bundle.main.equals(normal(standard))) { // 다시 부르면 새로 생긴 파일만 더 읽음
            bundle = new Bundle(plugin, normal(standard), more.stream().map(Languages::normal).toList());
            bundles.put(name, bundle);
        }
        bundle.read();
        return bundle;
    }

    public void release(Plugin plugin) { bundles.values().removeIf(bundle -> bundle.plugin == plugin); }

    public Collection<Bundle> bundles() { return bundles.values().stream().sorted(Comparator.comparing(bundle -> bundle.plugin.getName())).toList(); }

    private static String normal(String locale) { return locale.trim().toLowerCase(Locale.ROOT).replace('-', '_'); }

    // ---- 플레이어의 언어 ----
    public String localeOf(CommandSender viewer) {
        if (!(viewer instanceof Player player)) return standard;
        String chosen = player.getPersistentDataContainer().get(LOCALE, PersistentDataType.STRING);
        if (chosen != null) return chosen;
        String client = player.getLocale();
        return client == null || client.isBlank() ? standard : normal(client);
    }

    public void locale(Player player, String locale) {
        if (locale == null) player.getPersistentDataContainer().remove(LOCALE);
        else player.getPersistentDataContainer().set(LOCALE, PersistentDataType.STRING, normal(locale));
    }

    // ---- 치환 ----
    /** &lt;t:이름&gt;을 번역으로 바꿈. 번역 안의 &lt;t:&gt;도 바꾸되 서로 부르면 멈춤 */
    public String expand(String template, CommandSender viewer, Map<String, String> values) { return expand(template, viewer, values, 0); }

    private String expand(String template, CommandSender viewer, Map<String, String> values, int depth) {
        if (!template.contains("<t:") || depth > 5) return template;
        return Tags.replace(template, tag -> !tag.name().equals("t") || tag.args().isEmpty() ? null : expand(translate(tag.args(), viewer, values), viewer, values, depth + 1));
    }

    private String translate(List<String> args, CommandSender viewer, Map<String, String> values) {
        String locale = localeOf(viewer);
        int used = 1;
        Object found = null;
        Bundle named = args.size() > 1 ? bundles.get(args.get(0).toLowerCase(Locale.ROOT)) : null;
        if (named != null) {
            found = named.find(args.get(1), locale);
            used = 2;
        }
        if (found == null) {
            Bundle own = bundles.get(library.getName().toLowerCase(Locale.ROOT));
            if (own != null) found = own.find(args.get(0), locale);
            if (found == null) for (Bundle bundle : bundles()) if ((found = bundle.find(args.get(0), locale)) != null) break;
            if (found != null) used = 1;
        }
        if (found == null) {
            String key = String.join(":", args.subList(0, Math.min(used, args.size())));
            if (warned.size() < 1000 && warned.add(key)) library.getLogger().warning("번역이 없습니다: " + key);
            return SnowText.escape(key);
        }
        List<String> extra = args.subList(used, args.size());
        String text = pick(found, values.getOrDefault("count", extra.isEmpty() ? "" : extra.getFirst()));
        return extra.isEmpty() ? text : Tags.replace(text, tag -> {
            if (!tag.args().isEmpty() || !tag.name().matches("arg[1-9]")) return null;
            int index = tag.name().charAt(3) - '1';
            return index < extra.size() ? extra.get(index) : null;
        });
    }

    /** 하나일 때와 여럿일 때 글이 다른 말 */
    private static String pick(Object found, String count) {
        if (!(found instanceof Map<?, ?> forms)) return String.valueOf(found);
        String form = "other";
        try {
            double number = Double.parseDouble(count.replace(",", ""));
            if (number == 0 && forms.containsKey("zero")) form = "zero";
            else if (number == 1 && forms.containsKey("one")) form = "one";
            else if (number == 2 && forms.containsKey("two")) form = "two";
        } catch (NumberFormatException ignored) {
            // 수를 모르면 여럿으로 봄
        }
        return String.valueOf(forms.get(form));
    }

    /** 플러그인 하나의 번역 */
    public final class Bundle implements SnowLang {
        private final Plugin plugin;
        private final String main;
        private final List<String> shipped;
        private final Map<String, SnowConfig> files = new TreeMap<>();
        private volatile Map<String, Map<String, Object>> texts = Map.of(); // 언어 → 이름 → 글이나 수에 따른 글

        private Bundle(Plugin plugin, String main, List<String> more) {
            this.plugin = plugin;
            this.main = main;
            List<String> all = new ArrayList<>(more);
            if (!all.contains(main)) all.addFirst(main);
            this.shipped = List.copyOf(all);
        }

        public Plugin plugin() { return plugin; }

        public String main() { return main; }

        private void read() {
            Set<String> names = new TreeSet<>();
            for (String locale : shipped) if (plugin.getResource("lang/" + locale + ".yml") != null) names.add(locale + ".yml");
            File[] added = new File(plugin.getDataFolder(), "lang").listFiles((folder, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
            if (added != null) for (File file : added) names.add(file.getName());
            for (String name : names) files.computeIfAbsent(name, key -> SnowConfig.of(plugin, "lang/" + key).load().onReload(this::merge));
            merge();
        }

        private void merge() {
            Map<String, Map<String, Object>> next = new TreeMap<>();
            files.forEach((name, file) -> {
                if (!new File(plugin.getDataFolder(), "lang/" + name).isFile()) return; // 지운 언어
                String locale = normal(name.substring(0, name.length() - 4));
                Map<String, Object> all = new LinkedHashMap<>();
                try (InputStream stream = plugin.getResource("lang/" + name)) { // 사용자의 오래된 파일에 없는 새 글
                    if (stream != null) flatten(YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8)), "", all);
                } catch (java.io.IOException e) {
                    plugin.getLogger().warning("JAR의 lang/" + name + "을 읽을 수 없습니다: " + e.getMessage());
                }
                flatten(file.yaml(), "", all);
                next.put(locale, all);
            });
            texts = next;
            warned.clear();
            for (String locale : next.keySet()) {
                List<String> missing = missing(locale);
                if (!missing.isEmpty()) plugin.getLogger().info("lang/" + locale + ".yml에 없는 글 " + missing.size() + "개는 " + main + "로 표시합니다: "
                        + String.join(", ", missing.subList(0, Math.min(5, missing.size()))) + (missing.size() > 5 ? " ..." : ""));
            }
        }

        private static void flatten(ConfigurationSection section, String prefix, Map<String, Object> out) {
            for (String key : section.getKeys(false)) {
                Object value = section.get(key);
                String path = prefix + key;
                if (value instanceof ConfigurationSection child) {
                    if (child.contains("other") && PLURAL.containsAll(child.getKeys(false))) out.put(path, child.getValues(false));
                    else flatten(child, path + ".", out);
                } else if (value instanceof List<?> lines) {
                    out.put(path, String.join("\n", lines.stream().map(String::valueOf).toList()));
                } else if (value != null) {
                    out.put(path, String.valueOf(value));
                }
            }
        }

        /** 같은 언어 → 같은 말의 다른 나라 → 기본 언어 */
        private Object find(String key, String locale) {
            Map<String, Map<String, Object>> all = texts;
            Object exact = all.getOrDefault(locale, Map.of()).get(key);
            if (exact != null) return exact;
            String language = locale.split("_")[0];
            for (Map.Entry<String, Map<String, Object>> entry : all.entrySet()) {
                if (entry.getKey().split("_")[0].equals(language) && entry.getValue().containsKey(key)) return entry.getValue().get(key);
            }
            return all.getOrDefault(main, Map.of()).get(key);
        }

        @Override
        public SnowText text(String key, Object... values) {
            if (values.length % 2 != 0) throw new IllegalArgumentException("이름과 값을 번갈아 적으세요: " + Arrays.toString(values));
            SnowText text = SnowText.of("<t:" + plugin.getName().toLowerCase(Locale.ROOT) + ":" + key + ">");
            for (int i = 0; i < values.length; i += 2) {
                String name = String.valueOf(values[i]);
                text = values[i + 1] instanceof SnowText nested ? text.raw(name, nested.template()) : text.with(name, values[i + 1]);
            }
            return text;
        }

        @Override public boolean has(String key) { return texts.getOrDefault(main, Map.of()).containsKey(key); }

        @Override public Set<String> locales() { return Collections.unmodifiableSet(texts.keySet()); }

        @Override
        public List<String> missing(String locale) {
            Map<String, Object> has = texts.getOrDefault(normal(locale), Map.of());
            return texts.getOrDefault(main, Map.of()).keySet().stream().filter(key -> !has.containsKey(key)).sorted().toList();
        }
    }

    /** 다른 치환자의 값 안에 있는 &lt;t:&gt;용 */
    public String resolve(CommandSender viewer, List<String> args) { return expand(translate(args, viewer, Map.of()), viewer, Map.of(), 1); }

    /** core 안에서 쓰는 접근자 */
    static Languages get() { return SnowImpl.get().languages(); }
}
