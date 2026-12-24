package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** 소리, 언어, 글꼴 파일, 파티클, 셰이더를 만듦 */
final class MediaCompiler {
    private MediaCompiler() {}

    static void compile(PackInput input, PackTarget target, Map<String, byte[]> files) {
        sounds(input, files);
        input.languages().forEach((id, texts) -> {
            JsonObject json = new JsonObject();
            texts.forEach(json::addProperty);
            files.put("assets/" + id.namespace() + "/lang/" + id.path() + ".json", PackCompiler.json(json));
        });
        fonts(input, files);
        particles(input, files);
        shaders(input, target, files);
    }

    // ---- 소리 ----
    private static void sounds(PackInput input, Map<String, byte[]> files) {
        Map<String, JsonObject> indexes = new TreeMap<>();
        Map<String, String> replaced = new TreeMap<>();
        for (SoundAsset sound : input.sounds().values()) {
            AssetId id = sound.id();
            files.put("assets/" + id.namespace() + "/sounds/" + sound.file() + ".ogg", sound.ogg());
            JsonArray list = new JsonArray();
            list.add(entry(sound));
            for (AssetId other : sound.settings().alternatives()) {
                SoundAsset found = input.sounds().get(other);
                if (found != null) list.add(entry(found));
                else input.report().warn(sound.origin(), "alternatives의 '" + other + "'를 찾을 수 없습니다.");
            }
            JsonObject event = new JsonObject();
            event.add("sounds", list);
            if (sound.settings().subtitle() != null) event.addProperty("subtitle", sound.settings().subtitle());
            indexes.computeIfAbsent(id.namespace(), key -> new JsonObject()).add(id.path(), event);
            for (String vanilla : sound.settings().replaces()) {
                String owner = replaced.putIfAbsent(vanilla, sound.origin());
                if (owner != null) {
                    input.report().warn(sound.origin(), "바닐라 소리 '" + vanilla + "'는 이미 " + owner + "이(가) 바꾸고 있습니다.");
                    continue;
                }
                JsonObject copy = event.deepCopy();
                copy.addProperty("replace", true);
                indexes.computeIfAbsent("minecraft", key -> new JsonObject()).add(vanilla, copy);
            }
        }
        indexes.forEach((namespace, index) -> files.put("assets/" + namespace + "/sounds.json", PackCompiler.json(index)));
    }

    private static JsonObject entry(SoundAsset sound) {
        JsonObject entry = new JsonObject();
        entry.addProperty("name", sound.id().namespace() + ":" + sound.file());
        if (sound.settings().volume() != 1) entry.addProperty("volume", sound.settings().volume());
        if (sound.settings().pitch() != 1) entry.addProperty("pitch", sound.settings().pitch());
        if (sound.settings().stream()) entry.addProperty("stream", true);
        return entry;
    }

    // ---- 글꼴 ----
    private static void fonts(PackInput input, Map<String, byte[]> files) {
        for (FontAsset font : input.fonts().values()) {
            AssetId id = font.id();
            String file = id.path() + font.extension();
            files.put("assets/" + id.namespace() + "/font/" + file, font.data());
            JsonObject ttf = new JsonObject();
            ttf.addProperty("type", "ttf");
            ttf.addProperty("file", id.namespace() + ":" + file);
            ttf.addProperty("size", font.size());
            ttf.addProperty("oversample", font.oversample());
            JsonArray shift = new JsonArray();
            shift.add(font.shiftX());
            shift.add(font.shiftY());
            ttf.add("shift", shift);
            JsonObject fallback = new JsonObject(); // 글꼴에 없는 글자는 기본 폰트로 표시
            fallback.addProperty("type", "reference");
            fallback.addProperty("id", "minecraft:default");
            JsonArray providers = new JsonArray();
            providers.add(ttf);
            providers.add(fallback);
            JsonObject root = new JsonObject();
            root.add("providers", providers);
            files.put("assets/" + id.namespace() + "/font/" + id.path() + ".json", PackCompiler.json(root));
        }
    }

    // ---- 파티클 ----
    private static void particles(PackInput input, Map<String, byte[]> files) {
        Map<String, String> owners = new TreeMap<>();
        for (ParticleAsset particle : input.particles().values()) {
            AssetId id = particle.id();
            String owner = owners.putIfAbsent(id.path(), particle.origin());
            if (owner != null) {
                input.report().warn(particle.origin(), "파티클 '" + id.path() + "'는 이미 " + owner + "이(가) 바꾸고 있습니다.");
                continue;
            }
            JsonArray textures = new JsonArray();
            for (int i = 0; i < particle.frames().size(); i++) {
                String name = id.path() + "/" + i;
                files.put("assets/" + id.namespace() + "/textures/particle/" + name + ".png", particle.frames().get(i));
                textures.add(id.namespace() + ":" + name);
            }
            JsonObject root = new JsonObject();
            root.add("textures", textures);
            files.put("assets/minecraft/particles/" + id.path() + ".json", PackCompiler.json(root));
        }
    }

    // ---- 셰이더 ----
    private static void shaders(PackInput input, PackTarget target, Map<String, byte[]> files) {
        if (input.shaders().isEmpty()) return;
        List<ShaderAsset> usable = new ArrayList<>();
        Set<String> versions = new LinkedHashSet<>();
        for (ShaderAsset shader : input.shaders()) {
            if (shader.versions().contains(target.version())) usable.add(shader);
            versions.add(shader.versions().toString());
        }
        if (usable.isEmpty()) {
            input.report().warn("shaders", target.version() + "용 셰이더가 없어 제외합니다 (있는 버전: " + String.join(", ", versions) + ").");
        }
        Map<String, String> owners = new TreeMap<>();
        for (ShaderAsset shader : usable) {
            String owner = owners.putIfAbsent(shader.path(), shader.origin());
            if (owner == null) files.put("assets/minecraft/" + shader.path(), shader.data());
            else input.report().warn(shader.origin(), shader.path() + "는 이미 " + owner + "의 파일을 사용합니다.");
        }
    }
}
