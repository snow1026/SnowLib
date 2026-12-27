package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.system.StatModifier.Operation;
import io.github.lumpq.snowlib.system.StatProvider;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** stats와 abilities 설정. 장비, 상태, 프로필, 트랙, 해금이 모두 같은 형식을 씀 */
record Grants(List<Line> stats, Map<String, Formula> abilities) {
    static final Grants NONE = new Grants(List.of(), Map.of());

    /** 5, 10%, x1.5, stat.level * 2% */
    record Value(Operation operation, Formula formula) {}

    record Line(String stat, Value value) {}

    static Value value(Systems systems, String text) {
        String value = text.trim();
        if (value.startsWith("+")) value = value.substring(1).trim();
        if (value.endsWith("%")) return new Value(Operation.PERCENT, systems.formula(value.substring(0, value.length() - 1)));
        if (value.matches("x\\s*[0-9.(].*")) return new Value(Operation.MULTIPLY, systems.formula(value.substring(1)));
        return new Value(Operation.ADD, systems.formula(value));
    }

    static Grants of(Systems systems, ConfigurationSection s) {
        List<Line> stats = new ArrayList<>();
        ConfigurationSection map = s.getConfigurationSection("stats");
        if (map != null) {
            for (String key : map.getKeys(false)) {
                try {
                    stats.add(new Line(key, value(systems, String.valueOf(map.get(key)))));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("stats의 " + key + ": " + e.getMessage());
                }
            }
        }
        Map<String, Formula> abilities = new LinkedHashMap<>();
        ConfigurationSection levels = s.getConfigurationSection("abilities");
        if (levels != null) for (String key : levels.getKeys(false)) abilities.put(key, systems.formula(String.valueOf(levels.get(key))));
        else for (String key : io.github.lumpq.snowlib.core.content.Yaml.lines(s, "abilities")) abilities.put(key, systems.formula("1"));
        return stats.isEmpty() && abilities.isEmpty() ? NONE : new Grants(List.copyOf(stats), Map.copyOf(abilities));
    }

    void give(LivingEntity entity, Map<String, Double> values, StatProvider.Output output) {
        for (Line line : stats) output.stat(line.stat(), line.value().operation(), line.value().formula().eval(entity, values));
        abilities.forEach((ability, level) -> output.ability(ability, (int) level.eval(entity, values)));
    }
}
