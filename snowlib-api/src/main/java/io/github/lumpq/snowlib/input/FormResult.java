package io.github.lumpq.snowlib.input;

import java.util.Map;

/**
 * 플레이어가 {@link SnowForm}에 입력한 값입니다.
 *
 * @param values 항목 이름과 값; 켜고 끄는 항목은 {@code true}나 {@code false}
 */
public record FormResult(Map<String, String> values) {
    /** 변경할 수 없는 복사본으로 만듭니다. */
    public FormResult {
        values = Map.copyOf(values);
    }

    /**
     * 글이나 고른 항목의 값을 읽습니다.
     *
     * @param key 항목 이름
     * @return 입력한 값; 없는 항목이면 빈 문자열
     */
    public String text(String key) { return values.getOrDefault(key, ""); }

    /**
     * 숫자를 읽습니다.
     *
     * @param key 항목 이름
     * @return 입력한 숫자
     * @throws NumberFormatException 숫자 항목이 아닌 경우
     */
    public double number(String key) { return Double.parseDouble(text(key)); }

    /**
     * 켜고 끄는 항목을 읽습니다.
     *
     * @param key 항목 이름
     * @return 켜져 있으면 {@code true}
     */
    public boolean enabled(String key) { return Boolean.parseBoolean(text(key)); }
}
