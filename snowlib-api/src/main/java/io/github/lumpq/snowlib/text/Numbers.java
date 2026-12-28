package io.github.lumpq.snowlib.text;

import java.time.Duration;
import java.util.Locale;

/**
 * 숫자와 시간을 읽기 쉬운 글로 바꿉니다.
 *
 * <pre>{@code
 * Numbers.commas(1234567);                  // 1,234,567
 * Numbers.korean(12_345_678);               // 1,234.5만
 * Numbers.time(Duration.ofSeconds(3725));   // 1시간 2분 5초
 * Numbers.josa("검", "을/를");              // 검을
 * }</pre>
 */
public final class Numbers {
    private static final String[] ROMAN = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
    private static final int[] ROMAN_VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};

    private Numbers() {}

    /**
     * 세 자리마다 쉼표를 넣습니다. 소수는 필요한 만큼만, 최대 두 자리까지 표시합니다.
     *
     * @param value 숫자
     * @return 표시할 글
     */
    public static String commas(double value) { return trim(String.format(Locale.ROOT, "%,.2f", value)); }

    /**
     * 만, 억, 조 단위로 줄입니다.
     *
     * @param value 숫자
     * @return {@code 1.2만}처럼 줄인 글
     */
    public static String korean(double value) { return unit(value, new double[] {1e12, 1e8, 1e4}, "조", "억", "만"); }

    /**
     * K, M, B, T 단위로 줄입니다.
     *
     * @param value 숫자
     * @return {@code 1.2K}처럼 줄인 글
     */
    public static String compact(double value) { return unit(value, new double[] {1e12, 1e9, 1e6, 1e3}, "T", "B", "M", "K"); }

    private static String unit(double value, double[] sizes, String... names) {
        for (int i = 0; i < sizes.length; i++) {
            // 반올림으로 넘치지 않게 내림: 9999만이 1억으로 보이지 않음
            if (Math.abs(value) >= sizes[i]) return trim(String.format(Locale.ROOT, "%,.1f", (double) (long) (value / sizes[i] * 10) / 10)) + names[i];
        }
        return commas(value);
    }

    private static String trim(String text) { return text.indexOf('.') < 0 ? text : text.replaceAll("\\.?0+$", ""); }

    /**
     * 부호를 붙입니다.
     *
     * @param value 숫자
     * @return {@code +5}, {@code -3}, {@code 0}
     */
    public static String signed(double value) { return (value > 0 ? "+" : "") + commas(value); }

    /**
     * 로마 숫자로 바꿉니다.
     *
     * @param value 1~3999. 벗어나면 보통 숫자
     * @return 로마 숫자
     */
    public static String roman(int value) {
        if (value < 1 || value > 3999) return String.valueOf(value);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < ROMAN.length; i++) {
            while (value >= ROMAN_VALUES[i]) {
                text.append(ROMAN[i]);
                value -= ROMAN_VALUES[i];
            }
        }
        return text.toString();
    }

    /**
     * 시간을 일, 시간, 분, 초로 적습니다. 0인 단위는 생략합니다.
     *
     * @param time 시간
     * @return {@code 1시간 2분 5초}. 1초보다 짧으면 {@code 0초}
     */
    public static String time(Duration time) {
        long seconds = Math.max(0, time.toSeconds());
        StringBuilder text = new StringBuilder();
        long[] sizes = {86400, 3600, 60, 1};
        String[] names = {"일", "시간", "분", "초"};
        for (int i = 0; i < sizes.length; i++) {
            long count = seconds / sizes[i];
            seconds %= sizes[i];
            if (count > 0) text.append(text.isEmpty() ? "" : " ").append(count).append(names[i]);
        }
        return text.isEmpty() ? "0초" : text.toString();
    }

    /**
     * 시계처럼 적습니다.
     *
     * @param time 시간
     * @return {@code 02:05}, 한 시간이 넘으면 {@code 1:02:05}
     */
    public static String clock(Duration time) {
        long seconds = Math.max(0, time.toSeconds());
        return seconds >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60) : String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    /**
     * 단어 끝의 받침에 맞는 조사를 붙입니다.
     *
     * @param word 단어. 한글이나 숫자로 끝나지 않으면 받침이 없는 것으로 봄
     * @param pair 받침이 있을 때와 없을 때의 조사. {@code 을/를}, {@code 이/가}, {@code 은/는}, {@code 과/와}, {@code 으로/로}
     * @return 조사를 붙인 단어
     */
    public static String josa(String word, String pair) {
        int slash = pair.indexOf('/');
        if (slash < 0) throw new IllegalArgumentException("조사는 을/를 형식으로 적으세요: " + pair);
        int last = word.isEmpty() ? 0 : jong(word.charAt(word.length() - 1));
        boolean closed = last > 0 && !(last == 8 && pair.startsWith("으로")); // ㄹ 받침은 '로'를 씀
        return word + (closed ? pair.substring(0, slash) : pair.substring(slash + 1));
    }

    /** 받침 번호. 없으면 0, ㄹ은 8 */
    private static int jong(char c) {
        if (c >= '가' && c <= '힣') return (c - '가') % 28;
        return switch (c) {
            case '0', '3', '6' -> 1;
            case '1', '7', '8' -> 8;
            default -> 0;
        };
    }
}
