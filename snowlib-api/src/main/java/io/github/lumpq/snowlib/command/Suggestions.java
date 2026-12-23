package io.github.lumpq.snowlib.command;

import java.util.*;

/** 명령어 자동완성 후보에 공통 필터 규칙을 적용하는 유틸리티입니다. */
public final class Suggestions {
    private Suggestions() {}

    /**
     * 입력 문자열과 후보를 대소문자 구분 없이 비교해 일치하는 항목을 우선순위대로 반환합니다.
     *
     * <p>전체 문자열 또는 namespace를 제외한 경로의 시작 부분 일치를 먼저 반환하고,
     * 그 다음 경로의 밑줄 뒤 단어 일치를 반환합니다. 중복 후보는 처음 위치만 유지합니다.
     *
     * @param candidates 후보 문자열
     * @param typed 사용자가 현재 입력 중인 문자열
     * @return 입력에 일치하는 후보 목록
     */
    public static List<String> filter(Collection<String> candidates, String typed) {
        String input = typed.toLowerCase(Locale.ROOT);
        List<String> first = new ArrayList<>();
        List<String> second = new ArrayList<>();
        for (String candidate : new LinkedHashSet<>(candidates)) {
            String value = candidate.toLowerCase(Locale.ROOT);
            String path = value.substring(value.indexOf(':') + 1);
            if (value.startsWith(input) || path.startsWith(input)) {
                first.add(candidate);
            } else if (path.contains("_" + input)) {
                second.add(candidate);
            }
        }
        first.addAll(second);
        return first;
    }
}
