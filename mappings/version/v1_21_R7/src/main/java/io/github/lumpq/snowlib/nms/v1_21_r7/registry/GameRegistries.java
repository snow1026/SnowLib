package io.github.lumpq.snowlib.nms.v1_21_r7.registry;

import io.github.lumpq.snowlib.core.version.registry.RegistryBridge;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class GameRegistries implements RegistryBridge {
    @Override
    public Optional<Sound> sound(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (String candidate : new String[] {lower, lower.replace('_', '.')}) {
            NamespacedKey key = NamespacedKey.fromString(candidate);
            Sound sound = key == null ? null : Registry.SOUNDS.get(key);
            if (sound != null) return Optional.of(sound);
        }
        return Optional.empty();
    }

    @Override
    public Optional<Attribute> attribute(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        String path = lower.substring(lower.indexOf(':') + 1);
        String plain = path.substring(path.indexOf('.') + 1); // "generic.attack_damage" → "attack_damage"
        for (String candidate : new String[] {lower, path, plain}) {
            NamespacedKey key = NamespacedKey.fromString(candidate);
            Attribute attribute = key == null ? null : Registry.ATTRIBUTE.get(key);
            if (attribute != null) return Optional.of(attribute);
        }
        return Optional.empty();
    }

    @Override
    public List<String> soundKeys() {
        List<String> keys = new ArrayList<>();
        Registry.SOUNDS.forEach(sound -> keys.add(Registry.SOUNDS.getKeyOrThrow(sound).toString()));
        return keys;
    }

    @Override
    public List<String> attributeKeys() {
        List<String> keys = new ArrayList<>();
        Registry.ATTRIBUTE.forEach(attribute -> keys.add(Registry.ATTRIBUTE.getKeyOrThrow(attribute).toString()));
        return keys;
    }
}
