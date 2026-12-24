package io.github.lumpq.snowlib.core.version;

import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.Platform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 각 모듈의 META-INF/snowlib/nms-versions (한 줄: 제공자클래스 시작버전 Java버전)를 읽어
 * 서버 버전 이하 중 가장 높은 모듈 하나를 고름. 서버 Java보다 높은 Java가 필요한 모듈은 클래스를 로드하지 않음.
 */
public final class VersionLoader {
    private static final String INDEX = "META-INF/snowlib/nms-versions";

    private record Entry(String provider, MinecraftVersion since, int java) {}

    private VersionLoader() {}

    public static VersionBridge load(MinecraftVersion server, Platform platform, Logger logger) {
        List<Entry> entries = readIndex(logger);
        int runtimeJava = Runtime.version().feature();
        Entry chosen = entries.stream()
                .filter(e -> e.since().compareTo(server) <= 0 && e.java() <= runtimeJava)
                .max(Comparator.comparing(Entry::since))
                .orElse(null);
        if (chosen == null) {
            logger.warning("Minecraft " + server + "에 맞는 버전 모듈이 없어 기본 구현을 사용합니다.");
            return VersionBridge.baseline();
        }
        try {
            Class<?> type = Class.forName(chosen.provider(), true, VersionLoader.class.getClassLoader());
            VersionProvider provider = (VersionProvider) type.getDeclaredConstructor().newInstance();
            VersionBridge bridge = provider.create(VersionContext.of(platform, server));
            logger.info("Version module: " + bridge.id() + " (Minecraft " + server + ")");
            return bridge;
        } catch (Throwable e) { // NoClassDefFoundError 등 NMS 불일치도 포함
            logger.log(Level.WARNING, chosen.provider() + " 로드 실패, 기본 구현을 사용합니다.", e);
            return VersionBridge.baseline();
        }
    }

    private static List<Entry> readIndex(Logger logger) {
        List<Entry> entries = new ArrayList<>();
        try {
            Enumeration<URL> urls = VersionLoader.class.getClassLoader().getResources(INDEX);
            while (urls.hasMoreElements()) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(urls.nextElement().openStream(), StandardCharsets.UTF_8))) {
                    for (String line : reader.lines().map(String::trim).toList()) {
                        if (line.isEmpty() || line.startsWith("#")) continue;
                        String[] part = line.split("\\s+");
                        if (part.length != 3) continue;
                        entries.add(new Entry(part[0], MinecraftVersion.parse(part[1]), Integer.parseInt(part[2])));
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            logger.log(Level.WARNING, "버전 모듈 목록을 읽지 못했습니다.", e);
        }
        return entries;
    }
}
