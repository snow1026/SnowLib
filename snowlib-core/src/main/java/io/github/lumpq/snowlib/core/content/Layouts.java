package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.world.Blueprint;
import io.github.lumpq.snowlib.world.RoomLayout;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** 방을 이어 만드는 공간의 정의. 구조물 파일은 쓸 때 읽음 */
final class Layouts {
    record Part(String structure, double weight, int max) {}

    record Definition(String start, String end, Map<String, Part> rooms, Yaml.Range count, Material close, int width, int height, int perTick) {}

    private final ContentImpl content;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));

    Layouts(ContentImpl content) {
        this.content = content;
    }

    private static Definition parse(ConfigurationSection s) {
        Yaml.known(s, "layouts", Set.of("start", "end", "rooms", "count", "close", "door-width", "door-height", "per-tick"));
        Map<String, Part> rooms = new LinkedHashMap<>();
        ConfigurationSection map = s.getConfigurationSection("rooms");
        if (map == null) throw new IllegalArgumentException("rooms에 {방 이름: {structure: 구조물, weight: 3, max: 1}}을 적으세요.");
        for (String name : map.getKeys(false)) {
            ConfigurationSection room = map.getConfigurationSection(name);
            rooms.put(name, room == null ? new Part(map.getString(name), 1, 0) : new Part(room.getString("structure", name), room.getDouble("weight", 1), room.getInt("max")));
        }
        Material close = null;
        if (s.contains("close")) {
            close = Material.matchMaterial(s.getString("close", ""));
            if (close == null || !close.isBlock()) throw new IllegalArgumentException("close에 쓸 수 없는 블록: " + s.getString("close"));
        }
        return new Definition(Yaml.required(s, "start"), s.getString("end"), rooms, Yaml.Range.of(s, "count", 8), close, s.getInt("door-width", 1), s.getInt("door-height", 2), s.getInt("per-tick", 2000));
    }

    RoomLayout get(String id) {
        Definition definition = store.get(id);
        if (definition == null) throw new IllegalArgumentException("정의되지 않은 배치: " + id);
        RoomLayout layout = RoomLayout.of(content.plugin()).start(Blueprint.named(definition.start())).rooms(definition.count().min(), definition.count().max()).perTick(definition.perTick());
        if (definition.end() != null) layout.end(Blueprint.named(definition.end()));
        definition.rooms().forEach((name, room) -> layout.room(name, Blueprint.named(room.structure()), room.weight(), room.max()));
        if (definition.close() != null) layout.close(definition.close(), definition.width(), definition.height());
        return layout;
    }
}
