package io.github.lumpq.snowlib.pack.engine;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 셰이더 파일의 위치를 정하고 ${이름} 상수를 채움 */
final class ShaderSource {
    private static final Pattern CONSTANT = Pattern.compile("\\$\\{([A-Za-z0-9_]+)}");
    private static final Pattern SHORT = Pattern.compile("(?:core|post|program|include)/.+");
    private static final Pattern PATH = Pattern.compile("(?:shaders|post_effect)/[a-z0-9_./-]+\\.(?:fsh|vsh|glsl|json)");

    private ShaderSource() {}

    /** core/x.fsh처럼 줄여 쓴 경로를 shaders/core/x.fsh로 바꿈 */
    static String path(String path) {
        String full = SHORT.matcher(path).matches() ? "shaders/" + path : path;
        if (!PATH.matcher(full).matches() || full.contains("..")) {
            throw new IllegalArgumentException("셰이더는 core, include, post, program, post_effect 폴더의 .fsh, .vsh, .glsl, .json 파일이어야 합니다: " + path);
        }
        return full;
    }

    static byte[] fill(byte[] data, Map<String, String> constants) {
        return CONSTANT.matcher(new String(data, StandardCharsets.UTF_8)).replaceAll(match -> {
            String value = constants.get(match.group(1));
            if (value == null) throw new IllegalArgumentException("상수 ${" + match.group(1) + "}의 값이 없습니다.");
            return Matcher.quoteReplacement(value);
        }).getBytes(StandardCharsets.UTF_8);
    }
}
