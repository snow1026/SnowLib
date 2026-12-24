package io.github.lumpq.snowlib.nms.v1_21_r1.registry;

import io.github.lumpq.snowlib.core.version.registry.RegistryBridge;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class GameRegistries implements RegistryBridge {
    @Override
    public Optional<Sound> sound(String name) {
        try {
            return Optional.of(Sound.valueOf(path(name).replace('.', '_').toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<Attribute> attribute(String name) {
        String id = path(name).replace('.', '_').toUpperCase(Locale.ROOT);
        for (String prefix : new String[] {"", "GENERIC_", "PLAYER_", "ZOMBIE_", "HORSE_"}) {
            try {
                return Optional.of(Attribute.valueOf(prefix + id));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return Optional.empty();
    }

    @Override
    public List<String> soundKeys() {
        return Arrays.stream(Sound.values()).map(sound -> Registry.SOUNDS.getKeyOrThrow(sound).getKey()).toList();
    }

    @Override
    public List<String> attributeKeys() {
        // "generic.attack_damage" → "attack_damage" (새 버전의 이름과 맞춤)
        return Arrays.stream(Attribute.values()).map(attribute -> {
            String key = Registry.ATTRIBUTE.getKeyOrThrow(attribute).getKey();
            return key.substring(key.indexOf('.') + 1);
        }).toList();
    }

    private static String path(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.substring(lower.indexOf(':') + 1);
    }
}
