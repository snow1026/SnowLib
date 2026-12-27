package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.data.BlockData;
import io.github.lumpq.snowlib.system.Formula;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 플레이어가 한 일이 설정과 맞는지 확인함. 트랙의 sources와 목표의 goals가 함께 씀 */
record Matcher(String type, List<String> match, String condition, boolean ignorePlaced, Formula value) {
    /** @param key 값을 적는 이름 */
    static List<Matcher> list(Systems systems, ConfigurationSection s, String path, String key) {
        List<Matcher> result = new ArrayList<>();
        for (ConfigurationSection each : Yaml.children(s, path).values()) result.add(of(systems, each, key));
        return List.copyOf(result);
    }

    static Matcher of(Systems systems, ConfigurationSection s, String key) {
        return new Matcher(Yaml.required(s, "type").toLowerCase(Locale.ROOT), Yaml.lines(s, "match").stream().map(text -> text.toLowerCase(Locale.ROOT)).toList(), s.getString("if"),
                s.getBoolean("ignore-placed", true), systems.formula(s.getString(key, "1")));
    }

    boolean matches(Player player, String activity, List<String> subjects, Block block, Plugin owner) {
        if (!type.equals(activity)) return false;
        if (!match.isEmpty() && match.stream().noneMatch(wanted -> subjects.stream().anyMatch(subject -> same(wanted, subject)))) return false;
        // 놓고 캐기를 되풀이하는 것을 막음
        if (ignorePlaced && block != null && activity.equals("break") && BlockData.get(Systems.get().plugin(), block, "placed") != null) return false;
        return condition == null || Conditions.test(condition, new ActionContext(player, owner, null));
    }

    private static boolean same(String wanted, String subject) {
        if (wanted.equals("*") || wanted.equals(subject)) return true;
        if (wanted.startsWith("#")) {
            NamespacedKey key = NamespacedKey.fromString(wanted.substring(1));
            Material material = Material.matchMaterial(subject);
            if (key == null || material == null) return false;
            for (String registry : List.of(Tag.REGISTRY_BLOCKS, Tag.REGISTRY_ITEMS)) {
                Tag<Material> tag = Bukkit.getTag(registry, key, Material.class);
                if (tag != null && tag.isTagged(material)) return true;
            }
            return false;
        }
        return !wanted.contains(":") && subject.substring(subject.indexOf(':') + 1).equals(wanted);
    }
}
