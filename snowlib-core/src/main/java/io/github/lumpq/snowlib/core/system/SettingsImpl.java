package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.action.ActionScript;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.system.Effect;
import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.system.Settings;
import io.github.lumpq.snowlib.system.Targeter;
import org.bukkit.configuration.ConfigurationSection;

import java.time.Duration;
import java.util.List;

/** yml 항목을 읽는 도구. 코드로 만든 Effect와 Targeter가 값으로 들어 있을 수도 있음 */
record SettingsImpl(Systems systems, ConfigurationSection section) implements Settings {
    @Override
    public boolean has(String key) { return section.contains(key); }

    @Override
    public Object raw(String key) { return section.get(key); }

    @Override
    public String text(String key, String def) { return section.getString(key, def); }

    @Override
    public String required(String key) { return Yaml.required(section, key); }

    @Override
    public List<String> texts(String key) { return Yaml.lines(section, key); }

    @Override
    public Formula number(String key, String def) {
        try {
            return systems.formula(section.getString(key, def));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(key + ": " + e.getMessage());
        }
    }

    @Override
    public boolean flag(String key, boolean def) { return section.getBoolean(key, def); }

    @Override
    public Duration duration(String key, Duration def) { return has(key) ? ActionScript.duration(section.getString(key)) : def; }

    @Override
    public Effect effects(String key) { return systems.effects().compile(raw(key), key); }

    @Override
    public Targeter targets(String key, Targeter def) { return has(key) ? systems.targeting().compile(raw(key)) : def; }

    /** 시간을 적거나(1m30s) 초를 수식으로 적음 */
    Formula seconds(String key, String def) {
        String text = section.getString(key, def);
        return text.matches("(\\d+[dhms])+") || text.matches("\\d+\\.\\d+s") ? systems.formula(String.valueOf(ActionScript.duration(text).toMillis() / 1000.0)) : number(key, def);
    }

    int whole(String key, int def, int min) {
        int value = section.getInt(key, def);
        if (value < min) throw new IllegalArgumentException(key + "은(는) " + min + " 이상이어야 합니다: " + value);
        return value;
    }
}
