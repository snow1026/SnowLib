package io.github.lumpq.snowlib.pack.engine;

import io.github.lumpq.snowlib.MinecraftVersion;
import org.jetbrains.annotations.NotNull;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 특정 버전 전용 셰이더 파일. 버전마다 형식이 달라 자동으로 변환하지 않음.
 *
 * @param path assets/minecraft/ 아래 경로
 */
public record ShaderAsset(Versions versions, String path, byte[] data, String origin) {
    /** @param last 마지막 버전(포함); null이면 이후 모든 버전 */
    public record Versions(MinecraftVersion first, MinecraftVersion last) {
        private static final String NUMBER = "\\d+\\.\\d+(?:\\.\\d+)?";
        private static final Pattern FORMAT = Pattern.compile("(" + NUMBER + ")(?:(\\+)|-(" + NUMBER + "))?");

        /** 1.21.6, 1.21.6-1.21.8, 1.21.6+ */
        public static Versions parse(String text) {
            Matcher matcher = FORMAT.matcher(text);
            if (!matcher.matches()) throw new IllegalArgumentException("버전은 1.21.6, 1.21.6-1.21.8, 1.21.6+ 형식이어야 합니다: " + text);
            MinecraftVersion first = MinecraftVersion.parse(matcher.group(1));
            MinecraftVersion last = matcher.group(2) != null ? null : matcher.group(3) == null ? first : MinecraftVersion.parse(matcher.group(3));
            if (last != null && last.compareTo(first) < 0) throw new IllegalArgumentException("버전 범위의 순서가 잘못되었습니다: " + text);
            return new Versions(first, last);
        }

        boolean contains(MinecraftVersion version) {
            return version.isAtLeast(first) && (last == null || last.isAtLeast(version));
        }

        @NotNull
        @Override
        public String toString() {
            return last == null ? first + "+" : first.equals(last) ? first.toString() : first + "-" + last;
        }
    }
}
