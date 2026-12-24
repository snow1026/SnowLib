package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lumpq.snowlib.MinecraftVersion;

import java.io.Reader;

/** 만들 팩의 Minecraft 버전과 팩 형식 번호 */
public record PackTarget(MinecraftVersion version, int major, int minor) {
    private record Format(MinecraftVersion since, int major, int minor) {}

    // NMS 모듈과 경계가 다르므로 따로 관리함 (낮은 버전부터)
    private static final Format[] FORMATS = {
            format("1.21", 34, 0), format("1.21.2", 42, 0), format("1.21.4", 46, 0), format("1.21.5", 55, 0),
            format("1.21.6", 63, 0), format("1.21.7", 64, 0), format("1.21.9", 69, 0), format("1.21.11", 75, 0),
            format("26.1", 84, 0), format("26.2", 88, 0), format("26.3", 97, 1), format("26.4", 104, 0)};

    private static Format format(String since, int major, int minor) {
        return new Format(MinecraftVersion.parse(since), major, minor);
    }

    public static PackTarget of(MinecraftVersion version) {
        Format found = null;
        for (Format format : FORMATS) {
            if (version.isAtLeast(format.since())) found = format;
        }
        if (found == null) throw new IllegalArgumentException("지원하지 않는 버전입니다: " + version);
        return new PackTarget(version, found.major(), found.minor());
    }

    /** 서버 JAR의 version.json에서 정확한 형식 번호를 읽음 */
    public static PackTarget fromVersionJson(MinecraftVersion version, Reader reader) {
        JsonObject pack = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("pack_version");
        if (pack.has("resource_major")) {
            return new PackTarget(version, pack.get("resource_major").getAsInt(), pack.get("resource_minor").getAsInt());
        }
        return new PackTarget(version, pack.get("resource").getAsInt(), 0);
    }

    /** item_model 컴포넌트가 없어 custom model data로 모양을 바꾸는 버전 */
    boolean usesOverrides() { return !version.isAtLeast("1.21.3"); }

    /** assets/.../items/*.json이 필요한 버전 */
    boolean usesDefinitions() { return version.isAtLeast("1.21.4"); }

    boolean freeAngles() { return version.isAtLeast("1.21.6"); }

    boolean multiAxis() { return version.isAtLeast("1.21.11"); }

    boolean usesFormatRange() { return major >= 65; }
}
