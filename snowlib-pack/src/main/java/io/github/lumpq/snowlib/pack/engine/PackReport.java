package io.github.lumpq.snowlib.pack.engine;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 빌드 중 발견한 문제. 문제가 있는 파일만 건너뛰고 나머지는 계속 빌드함 */
public final class PackReport {
    private final Set<String> warnings = new LinkedHashSet<>();

    public void warn(String origin, String message) {
        warnings.add(origin + ": " + message);
    }

    public List<String> warnings() {
        return List.copyOf(warnings);
    }
}
