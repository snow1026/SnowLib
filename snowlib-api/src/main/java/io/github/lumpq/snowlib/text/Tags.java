package io.github.lumpq.snowlib.text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/** {@code <name:arg1:arg2>} 형식의 SnowLibrary placeholder를 찾고 파싱하는 유틸리티입니다. */
public final class Tags {
    /**
     * 파싱된 placeholder의 이름과 인자입니다.
     *
     * @param name 태그 이름
     * @param args 콜론으로 분리한 태그 인자 목록
     */
    public record Tag(String name, List<String> args) {}

    private static final Pattern NAME = Pattern.compile("[a-zA-Z0-9_\\-]+");

    private Tags() {}

    /**
     * 입력의 인식 가능한 태그를 resolver 결과로 치환합니다.
     *
     * <p>resolver가 {@code null}을 반환하면 원문을 유지합니다. escape된 {@code \<}는 태그 시작으로 처리하지 않습니다.
     *
     * @param input 검색할 문자열
     * @param resolver 각 파싱 태그의 대체 문자열; {@code null}은 원문 유지
     * @return 대체 결과
     */
    public static String replace(String input, Function<Tag, String> resolver) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            if (c == '<' && (i == 0 || input.charAt(i - 1) != '\\')) {
                int end = findEnd(input, i);
                Tag tag = end < 0 ? null : parse(input.substring(i + 1, end));
                String replacement = tag == null ? null : resolver.apply(tag);
                if (replacement != null) {
                    out.append(replacement);
                    i = end + 1;
                    continue;
                }
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    /**
     * 지정한 {@code <} 위치에서 짝이 되는 {@code >}를 찾습니다. 따옴표 안의 {@code >}는 종료로 취급하지 않습니다.
     *
     * @param s 전체 문자열
     * @param start 시작하는 {@code <}의 인덱스
     * @return 짝이 되는 {@code >}의 인덱스; 태그 형태가 없으면 {@code -1}
     */
    public static int findEnd(String s, int start) {
        char quote = 0;
        for (int j = start + 1; j < s.length(); j++) {
            char c = s.charAt(j);
            if (quote != 0) {
                if (c == quote && s.charAt(j - 1) != '\\') quote = 0;
            } else if ((c == '\'' || c == '"') && s.charAt(j - 1) == ':') {
                quote = c;
            } else if (c == '>') {
                return j;
            } else if (c == '<') {
                return -1;
            }
        }
        return -1;
    }

    /**
     * placeholder body를 이름과 콜론 구분 인자로 파싱합니다. 따옴표로 묶은 인자 안의 콜론은 구분자로 보지 않습니다.
     *
     * @param body 바깥 {@code <}와 {@code >}를 제외한 문자열
     * @return 태그 이름과 인자; 이름 문법이 유효하지 않으면 {@code null}
     */
    public static Tag parse(String body) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        char quote = 0;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (quote != 0) {
                if (c == quote && body.charAt(i - 1) != '\\') quote = 0;
                else current.append(c);
            } else if ((c == '\'' || c == '"') && i > 0 && body.charAt(i - 1) == ':') {
                quote = c;
            } else if (c == ':') {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        parts.add(current.toString());
        String name = parts.getFirst();
        if (!NAME.matcher(name).matches()) return null;
        return new Tag(name, List.copyOf(parts.subList(1, parts.size())));
    }
}
