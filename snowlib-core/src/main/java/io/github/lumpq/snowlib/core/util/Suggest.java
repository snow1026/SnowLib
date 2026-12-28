package io.github.lumpq.snowlib.core.util;

import java.util.Collection;
import java.util.Locale;

/** 잘못 적은 이름과 가장 비슷한 이름을 찾음 */
public final class Suggest {
    private Suggest() {}

    /** @return 비슷한 이름; 없으면 null */
    public static String closest(String wrong, Collection<String> names) {
        String text = wrong.toLowerCase(Locale.ROOT);
        String best = null;
        int least = Math.max(1, text.length() / 3) + 1;
        for (String name : names) {
            int distance = distance(text, name.toLowerCase(Locale.ROOT), least);
            if (distance < least) {
                least = distance;
                best = name;
            }
        }
        return best;
    }

    /** 오류 글 뒤에 붙이는 말. 비슷한 이름이 없으면 빈 글 */
    public static String hint(String wrong, Collection<String> names) {
        String close = closest(wrong, names);
        return close == null ? "" : " 혹시 '" + close + "'인가요?";
    }

    /** 글자를 넣고 빼고 바꾸고 옆과 바꾼 횟수. limit 이상이면 limit */
    private static int distance(String a, String b, int limit) {
        if (Math.abs(a.length() - b.length()) >= limit) return limit;
        int[][] cost = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) cost[i][0] = i;
        for (int j = 0; j <= b.length(); j++) cost[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                cost[i][j] = Math.min(Math.min(cost[i - 1][j], cost[i][j - 1]) + 1, cost[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) cost[i][j] = Math.min(cost[i][j], cost[i - 2][j - 2] + 1);
            }
        }
        return Math.min(limit, cost[a.length()][b.length()]);
    }
}
