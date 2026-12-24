package io.github.lumpq.snowlib.core.version.registry;

import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;

import java.util.List;
import java.util.Optional;

/** 버전 모듈이 없을 때: 소리와 속성 조회를 지원하지 않음 */
public final class BaselineRegistryBridge implements RegistryBridge {
    @Override public Optional<Sound> sound(String name) { return Optional.empty(); }

    @Override public Optional<Attribute> attribute(String name) { return Optional.empty(); }

    @Override public List<String> soundKeys() { return List.of(); }

    @Override public List<String> attributeKeys() { return List.of(); }
}
