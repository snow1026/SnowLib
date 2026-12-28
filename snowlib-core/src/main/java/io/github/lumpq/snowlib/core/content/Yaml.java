package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.core.util.Suggest;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.inventory.EquipmentSlot;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** 콘텐츠 yml을 읽는 공통 도구. 잘못된 값은 이유를 담은 예외로 알림 */
public final class Yaml {
    private Yaml() {}

    /** 최솟값과 최댓값. 숫자 하나나 "1-3" 형식 */
    public record Range(int min, int max) {
        public static Range of(ConfigurationSection s, String key, int def) {
            String text = s.getString(key);
            if (text == null) return new Range(def, def);
            String[] part = text.trim().split("\\s*-\\s*");
            try {
                Range range = new Range(Integer.parseInt(part[0]), Integer.parseInt(part[part.length - 1]));
                if (part.length <= 2 && range.min >= 0 && range.max >= range.min) return range;
            } catch (NumberFormatException ignored) {
                // 아래에서 알림
            }
            throw new IllegalArgumentException(key + "은(는) 2나 1-3 형식이어야 합니다: " + text);
        }

        public int pick() { return min == max ? min : ThreadLocalRandom.current().nextInt(min, max + 1); }

        public int pick(Random random) { return min == max ? min : min + random.nextInt(max - min + 1); }
    }

    public static String required(ConfigurationSection s, String key) {
        String value = s.getString(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(key + "을(를) 적으세요.");
        return value;
    }

    /** 모르는 키가 있으면 비슷한 이름과 함께 알림 */
    public static void known(ConfigurationSection s, String where, Collection<String> keys) {
        for (String key : s.getKeys(false)) {
            if (!keys.contains(key)) throw new IllegalArgumentException(where + "에 '" + key + "'은(는) 쓸 수 없습니다." + Suggest.hint(key, keys) + " 사용 가능: " + String.join(", ", keys.stream().sorted().toList()));
        }
    }

    /** 글 하나나 목록 */
    public static List<String> lines(ConfigurationSection s, String key) {
        return s.isList(key) ? s.getStringList(key) : s.contains(key) ? List.of(s.getString(key, "")) : List.of();
    }

    /** 맵의 목록이나 이름 붙은 하위 항목을 섹션으로 바꿈. 이름은 목록이면 번호 */
    public static Map<String, ConfigurationSection> children(ConfigurationSection s, String key) {
        Map<String, ConfigurationSection> result = new LinkedHashMap<>();
        ConfigurationSection named = s.getConfigurationSection(key);
        if (named != null) {
            for (String name : named.getKeys(false)) {
                ConfigurationSection child = named.getConfigurationSection(name);
                if (child == null) throw new IllegalArgumentException(key + "의 '" + name + "'에 설정을 적으세요.");
                result.put(name, child);
            }
            return result;
        }
        for (Map<?, ?> map : s.getMapList(key)) {
            ConfigurationSection section = new MemoryConfiguration();
            map.forEach((name, value) -> {
                if (value instanceof Map<?, ?> child) section.createSection(String.valueOf(name), child);
                else section.set(String.valueOf(name), value);
            });
            result.put(section.getString("name", String.valueOf(result.size() + 1)), section);
        }
        return result;
    }

    /** 숫자는 초 단위. 결과는 틱 */
    public static int ticks(ConfigurationSection s, String key, int def) {
        Duration value = ContentLoader.duration(s, key, null);
        return value == null ? def : (int) (value.toMillis() / 50);
    }

    public static double percent(ConfigurationSection s, String key, double def) {
        String text = s.getString(key);
        if (text == null) return def;
        try {
            double value = Double.parseDouble(text.replace("%", "").trim());
            if (value >= 0 && value <= 100) return value;
        } catch (NumberFormatException ignored) {
            // 아래에서 알림
        }
        throw new IllegalArgumentException(key + "은(는) 0부터 100까지의 확률(%)입니다: " + text);
    }

    public static <E extends Enum<E>> E choose(ConfigurationSection s, String key, Class<E> type, E def) { return ContentLoader.choose(s, key, type, def); }

    /** hand, offhand, head, chest, legs, feet */
    public static Map<EquipmentSlot, String> equipment(ConfigurationSection s) {
        Map<EquipmentSlot, String> result = new EnumMap<>(EquipmentSlot.class);
        ConfigurationSection map = s.getConfigurationSection("equipment");
        if (map == null) return result;
        for (String key : map.getKeys(false)) {
            result.put(switch (key) {
                case "hand" -> EquipmentSlot.HAND;
                case "offhand" -> EquipmentSlot.OFF_HAND;
                case "head" -> EquipmentSlot.HEAD;
                case "chest" -> EquipmentSlot.CHEST;
                case "legs" -> EquipmentSlot.LEGS;
                case "feet" -> EquipmentSlot.FEET;
                default -> throw new IllegalArgumentException("equipment에는 hand, offhand, head, chest, legs, feet만 쓸 수 있습니다: " + key);
            }, map.getString(key));
        }
        return result;
    }

    public static double[] vector(ConfigurationSection s, String key) {
        List<Double> list = s.getDoubleList(key);
        if (list.size() != 3) throw new IllegalArgumentException(key + "은(는) [x, y, z] 형식이어야 합니다.");
        return new double[] {list.get(0), list.get(1), list.get(2)};
    }
}
