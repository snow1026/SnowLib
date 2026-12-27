package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.content.CustomItem;
import io.github.lumpq.snowlib.content.CustomRecipe;
import io.github.lumpq.snowlib.content.Furniture;
import io.github.lumpq.snowlib.content.ItemTrigger;
import io.github.lumpq.snowlib.core.item.SnowItemImpl;
import io.github.lumpq.snowlib.cutscene.Cutscene;
import io.github.lumpq.snowlib.display.Hologram;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.pack.ItemTexture;
import org.bukkit.Color;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.*;

/** yml 항목 하나를 정의로 바꿈. 잘못된 값은 이유를 담은 예외로 알림 */
final class ContentLoader {
    private static final List<String> FURNITURE_ACTIONS = List.of("right-click", "place", "break");

    private ContentLoader() {}

    // ---- 아이템 ----
    static CustomItem.Definition item(String name, ConfigurationSection s) {
        Map<ItemTrigger, CustomItem.Use> uses = new EnumMap<>(ItemTrigger.class);
        ConfigurationSection actions = s.getConfigurationSection("actions");
        if (actions != null) {
            for (String key : actions.getKeys(false)) {
                ItemTrigger trigger = ItemTrigger.of(key).orElseThrow(() -> new IllegalArgumentException("알 수 없는 동작 '" + key + "'. 사용 가능: "
                        + String.join(", ", Arrays.stream(ItemTrigger.values()).map(ItemTrigger::key).toList())));
                ConfigurationSection detail = actions.getConfigurationSection(key);
                uses.put(trigger, detail == null ? new CustomItem.Use(lines(actions, key), null, Duration.ZERO, false, true)
                        : new CustomItem.Use(lines(detail, "run"), null, duration(detail, "cooldown", Duration.ZERO),
                        detail.getBoolean("consume"), detail.getBoolean("cancel", true)));
            }
        }
        return new CustomItem.Definition(stack(name, s), s.getString("permission"), s.getBoolean("vanilla-crafting"), Map.copyOf(uses));
    }

    /** 커스텀 아이템은 대부분 종이에 모양을 입혀 만들므로 material을 생략할 수 있게 함 */
    private static SnowItemImpl stack(String name, ConfigurationSection s) {
        ConfigurationSection copy = new MemoryConfiguration();
        s.getValues(true).forEach((path, value) -> {
            if (!(value instanceof ConfigurationSection)) copy.set(path, value);
        });
        if (!copy.contains("material")) copy.set("material", "PAPER");
        if (!copy.contains("name") && !copy.contains("item-name")) {
            copy.set("item-name", name.substring(name.lastIndexOf('/') + 1));
        } else if (copy.contains("name") && !copy.contains("item-name")) {
            copy.set("item-name", copy.get("name")); // 직접 붙인 이름과 달리 기울어지지 않고 모루에서 지워도 남음
            copy.set("name", null);
        }
        return SnowItemImpl.fromConfig(copy);
    }

    // ---- 제작법 ----
    /** type에 목록을 적으면 방식마다 하나씩 만듦 */
    static List<CustomRecipe> recipes(String name, ConfigurationSection s) {
        List<String> types = s.isList("type") ? s.getStringList("type") : List.of(s.getString("type", "shaped"));
        List<CustomRecipe> result = new ArrayList<>();
        for (String text : types) {
            CustomRecipe.Type type = Arrays.stream(CustomRecipe.Type.values()).filter(value -> value.key().equalsIgnoreCase(text)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("알 수 없는 제작 방식 '" + text + "'. 사용 가능: "
                            + String.join(", ", Arrays.stream(CustomRecipe.Type.values()).map(CustomRecipe.Type::key).toList())));
            result.add(recipe(types.size() == 1 ? name : name + "_" + type.key(), type, s));
        }
        return result;
    }

    private static CustomRecipe recipe(String name, CustomRecipe.Type type, ConfigurationSection s) {
        Map<Character, String> keys = new LinkedHashMap<>();
        List<String> ingredients = switch (type) {
            case SHAPED -> {
                ConfigurationSection map = s.getConfigurationSection("ingredients");
                if (map == null) throw new IllegalArgumentException("ingredients에 shape의 문자마다 재료를 적으세요.");
                for (String key : map.getKeys(false)) {
                    if (key.length() != 1) throw new IllegalArgumentException("ingredients의 이름은 한 글자여야 합니다: " + key);
                    keys.put(key.charAt(0), map.getString(key));
                }
                yield List.of();
            }
            case SHAPELESS -> s.getStringList("ingredients");
            case SMITHING -> List.of(required(s, "template"), required(s, "base"), required(s, "addition"));
            default -> List.of(required(s, "input"));
        };
        Duration time = duration(s, "time", null);
        return new CustomRecipe(name, type, required(s, "result"), s.getInt("amount", 1),
                type == CustomRecipe.Type.SHAPED ? s.getStringList("shape") : List.of(), keys, ingredients, (float) s.getDouble("experience"),
                time == null ? type.defaultTicks() : (int) Math.max(1, time.toMillis() / 50));
    }

    // ---- 가구 ----
    static Furniture.Definition furniture(String name, ConfigurationSection s) {
        String model = s.contains("model") ? s.getString("model") : s.getString("texture");
        if (model == null) throw new IllegalArgumentException("model에 아이템 텍스처의 ID를 적으세요.");
        ConfigurationSection item = new MemoryConfiguration();
        for (String key : List.of("material", "name", "item-name", "lore", "glow", "texture", "max-stack-size", "rarity")) {
            if (s.contains(key)) item.set(key, s.get(key));
        }
        if (!item.contains("texture")) item.set("texture", model);

        Set<Furniture.Surface> surfaces = EnumSet.noneOf(Furniture.Surface.class);
        for (String surface : s.contains("surface") ? lines(s, "surface") : List.of("floor")) {
            try {
                surfaces.add(Furniture.Surface.valueOf(surface.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("surface는 floor, wall, ceiling 중에서 고르세요: " + surface);
            }
        }
        List<Vector> solid = s.isBoolean("solid") ? s.getBoolean("solid") ? List.of(new Vector()) : List.of() : vectors(s, "solid");
        List<Vector> seats = s.isDouble("seat") || s.isInt("seat") ? List.of(new Vector(0, s.getDouble("seat"), 0)) : vectors(s, "seat");
        Map<String, List<String>> actions = new LinkedHashMap<>();
        ConfigurationSection map = s.getConfigurationSection("actions");
        if (map != null) {
            for (String key : map.getKeys(false)) {
                if (!FURNITURE_ACTIONS.contains(key)) throw new IllegalArgumentException("actions에는 " + String.join(", ", FURNITURE_ACTIONS) + "만 쓸 수 있습니다: " + key);
                actions.put(key, lines(map, key));
            }
        }
        String drop = s.getString("drop", "self");
        List<Vector> offset = vectors(s, "offset");
        return new Furniture.Definition(stack(name, item), ItemTexture.fromId(model), s.getDouble("scale", 1), offset.isEmpty() ? new Vector() : offset.getFirst(),
                s.getDouble("hitbox.width", 1), s.getDouble("hitbox.height", 1), solid, s.getInt("directions", 8), surfaces, seats, s.getInt("light"),
                drop.equals("self") ? null : drop.equals("none") ? "" : drop, s.getInt("amount", 1), actions);
    }

    // ---- 홀로그램 ----
    static Hologram.Definition hologram(ConfigurationSection s) {
        ConfigurationSection at = s.getConfigurationSection("location");
        if (at == null) throw new IllegalArgumentException("location에 world, x, y, z를 적으세요.");
        String background = s.getString("background", "default");
        return new Hologram.Definition(required(at, "world"), at.getDouble("x"), at.getDouble("y"), at.getDouble("z"),
                (float) at.getDouble("yaw"), (float) at.getDouble("pitch"), lines(s, "lines"), s.getBoolean("per-player"), ticks(s, "refresh", 0),
                choose(s, "billboard", Display.Billboard.class, Display.Billboard.CENTER), (float) s.getDouble("scale", 1),
                switch (background.toLowerCase(Locale.ROOT)) {
                    case "default" -> null;
                    case "none" -> Color.fromARGB(0);
                    default -> color(background);
                }, s.getBoolean("shadow"), s.getBoolean("see-through"), s.getInt("line-width", 200), s.getDouble("range", 48), s.getString("permission"));
    }

    /** #RRGGBB 또는 #AARRGGBB */
    private static Color color(String text) {
        if (!text.matches("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) throw new IllegalArgumentException("색은 #RRGGBB 또는 #AARRGGBB 형식입니다: " + text);
        long value = Long.parseLong(text.substring(1), 16);
        return Color.fromARGB((int) (text.length() == 7 ? value | 0xFF000000L : value));
    }

    // ---- HUD ----
    static Hud.Definition hud(ConfigurationSection s) {
        Hud.Type type = choose(s, "type", Hud.Type.class, null);
        if (type == null) throw new IllegalArgumentException("type에 bossbar, actionbar, sidebar 중 하나를 적으세요.");
        return new Hud.Definition(type, s.getString("title", s.getString("text", "")), lines(s, "lines"), s.getString("progress", "1"),
                choose(s, "color", BarColor.class, BarColor.WHITE), choose(s, "style", BarStyle.class, BarStyle.SOLID), ticks(s, "refresh", 20),
                s.getBoolean("auto", true), s.getString("permission"), lines(s, "worlds"), s.getInt("priority"));
    }

    // ---- 장면 ----
    static Cutscene.Definition cutscene(ConfigurationSection s) {
        List<Cutscene.Point> points = new ArrayList<>();
        for (ConfigurationSection point : sections(s, "points")) {
            List<Double> pos = point.getDoubleList("pos");
            if (pos.size() != 3) throw new IllegalArgumentException("points의 pos는 [x, y, z] 형식이어야 합니다.");
            points.add(new Cutscene.Point(ticks(point, "at", 0), pos.get(0), pos.get(1), pos.get(2), (float) point.getDouble("yaw"), (float) point.getDouble("pitch")));
        }
        List<Cutscene.Cue> cues = new ArrayList<>();
        for (ConfigurationSection cue : sections(s, "events")) cues.add(new Cutscene.Cue(ticks(cue, "at", 0), lines(cue, "run"), null));
        return new Cutscene.Definition(required(s, "world"), points, cues, s.getBoolean("smooth", true), s.getBoolean("skippable", true), s.getBoolean("return", true));
    }

    /** 맵의 목록을 하나씩 섹션으로 바꿈 */
    private static List<ConfigurationSection> sections(ConfigurationSection s, String key) {
        List<ConfigurationSection> result = new ArrayList<>();
        for (Map<?, ?> map : s.getMapList(key)) {
            ConfigurationSection section = new MemoryConfiguration();
            map.forEach((name, value) -> section.set(String.valueOf(name), value));
            result.add(section);
        }
        return result;
    }

    // ---- 도우미 ----
    private static int ticks(ConfigurationSection s, String key, int def) {
        Duration value = duration(s, key, null);
        return value == null ? def : (int) (value.toMillis() / 50);
    }

    private static <E extends Enum<E>> E choose(ConfigurationSection s, String key, Class<E> type, E def) {
        String text = s.getString(key);
        if (text == null) return def;
        for (E value : type.getEnumConstants()) if (value.name().equalsIgnoreCase(text.replace('-', '_'))) return value;
        throw new IllegalArgumentException(key + "은(는) " + String.join(", ", Arrays.stream(type.getEnumConstants())
                .map(value -> value.name().toLowerCase(Locale.ROOT)).toList()) + " 중에서 고르세요: " + text);
    }

    private static String required(ConfigurationSection s, String key) {
        String value = s.getString(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(key + "을(를) 적으세요.");
        return value;
    }

    private static List<String> lines(ConfigurationSection s, String key) {
        return s.isList(key) ? s.getStringList(key) : s.contains(key) ? List.of(s.getString(key, "")) : List.of();
    }

    /** [x, y, z] 하나 또는 그 목록 */
    private static List<Vector> vectors(ConfigurationSection s, String key) {
        List<?> list = s.getList(key);
        if (list == null) {
            if (s.contains(key)) throw new IllegalArgumentException(key + "은(는) [x, y, z] 형식이어야 합니다.");
            return List.of();
        }
        if (list.stream().allMatch(value -> value instanceof Number)) return List.of(vector(key, list));
        List<Vector> result = new ArrayList<>();
        for (Object value : list) result.add(vector(key, value instanceof List<?> entry ? entry : List.of()));
        return result;
    }

    private static Vector vector(String key, List<?> values) {
        if (values.size() != 3 || !values.stream().allMatch(value -> value instanceof Number)) {
            throw new IllegalArgumentException(key + "은(는) [x, y, z] 형식이어야 합니다.");
        }
        return new Vector(((Number) values.get(0)).doubleValue(), ((Number) values.get(1)).doubleValue(), ((Number) values.get(2)).doubleValue());
    }

    /** 숫자는 초 단위 */
    private static Duration duration(ConfigurationSection s, String key, Duration def) {
        Object value = s.get(key);
        if (value == null) return def;
        if (value instanceof Number number) return Duration.ofMillis((long) (number.doubleValue() * 1000));
        try {
            return Arguments.duration("value").parser().apply(null, String.valueOf(value));
        } catch (CommandException e) {
            throw new IllegalArgumentException(key + "은(는) 초 단위 숫자나 1m30s 형식이어야 합니다: " + value);
        }
    }
}
