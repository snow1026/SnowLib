package io.github.lumpq.snowlib.core.version;

import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.Platform;

/** mojangMapped: 서버가 Mojang 매핑 이름으로 실행되는지 (Paper 계열이거나 26.1 이상) */
public record VersionContext(Platform platform, MinecraftVersion server, boolean mojangMapped) {
    public static VersionContext of(Platform platform, MinecraftVersion server) {
        return new VersionContext(platform, server, platform.isPaper() || server.isAtLeast("26.1"));
    }
}
