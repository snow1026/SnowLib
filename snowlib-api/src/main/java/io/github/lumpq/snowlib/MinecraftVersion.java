package io.github.lumpq.snowlib;

import org.bukkit.Bukkit;
import org.jspecify.annotations.NonNull;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 비교할 수 있는 Minecraft 서버 버전입니다. {@code 1.21.4}와 {@code 26.1.2} 형식을 모두 표현합니다.
 *
 * <pre>{@code
 * if (Snow.get().version().isAtLeast("1.21.4")) {
 *     // 1.21.4 이상에서만 실행
 * }
 * }</pre>
 *
 * <p>비교 순서는 major, minor, patch입니다. 따라서 {@code 26.1}은 모든 {@code 1.x} 버전보다 높습니다.
 *
 * @param major 첫 번째 숫자
 * @param minor 두 번째 숫자
 * @param patch 세 번째 숫자; 생략된 버전은 {@code 0}
 */
public record MinecraftVersion(int major, int minor, int patch) implements Comparable<MinecraftVersion> {
    private static final Pattern PATTERN = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?");

    /**
     * 문자열에서 처음 나오는 버전 번호를 읽습니다.
     * {@code 26.1}, {@code 26.1.2}, {@code 26.1.2-R0.1-SNAPSHOT} 형식을 모두 받습니다.
     *
     * @param text 버전이 포함된 문자열
     * @return 파싱된 버전
     * @throws IllegalArgumentException {@code 숫자.숫자} 형식을 찾을 수 없는 경우
     */
    public static MinecraftVersion parse(String text) {
        Matcher matcher = PATTERN.matcher(text);
        if (!matcher.find()) throw new IllegalArgumentException("버전을 읽을 수 없습니다: " + text);
        return new MinecraftVersion(
                Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2)),
                matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3)));
    }

    /**
     * 실행 중인 서버의 버전을 {@link Bukkit#getBukkitVersion()}에서 읽습니다.
     *
     * @return 현재 서버 버전
     */
    public static MinecraftVersion current() {
        return parse(Bukkit.getBukkitVersion());
    }

    /**
     * 이 버전이 지정 버전 이상인지 확인합니다.
     *
     * @param version 비교할 버전 문자열(예: {@code "1.21.4"})
     * @return 이 버전이 같거나 높으면 {@code true}
     * @throws IllegalArgumentException 버전 문자열을 읽을 수 없는 경우
     */
    public boolean isAtLeast(String version) {
        return compareTo(parse(version)) >= 0;
    }

    /**
     * 이 버전이 지정 버전 이상인지 확인합니다.
     *
     * @param other 비교할 버전
     * @return 이 버전이 같거나 높으면 {@code true}
     */
    public boolean isAtLeast(MinecraftVersion other) {
        return compareTo(other) >= 0;
    }

    /**
     * major, minor, patch 순서로 비교합니다.
     *
     * @param other 비교할 버전
     * @return 이 버전이 낮으면 음수, 같으면 0, 높으면 양수
     */
    @Override
    public int compareTo(MinecraftVersion other) {
        int result = Integer.compare(major, other.major);
        if (result != 0) return result;
        result = Integer.compare(minor, other.minor);
        return result != 0 ? result : Integer.compare(patch, other.patch);
    }

    /**
     * 버전 문자열을 반환합니다. patch가 0이면 생략합니다(예: {@code 1.21}, {@code 1.21.4}).
     *
     * @return 버전 문자열
     */
    @Override
    public @NonNull String toString() {
        return major + "." + minor + (patch > 0 ? "." + patch : "");
    }
}
