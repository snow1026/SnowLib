package io.github.lumpq.snowlib.core.reload;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** YAML 오류를 줄 번호와 고치는 방법으로 바꿈 */
public final class YamlDoctor {
    private static final Pattern LINE = Pattern.compile("line (\\d+), column (\\d+)");
    private static final Pattern QUOTED = Pattern.compile("'([^']+)'");
    private static final Pattern TOP = Pattern.compile("^(?:'([^']+)'|\"([^\"]+)\"|([^\\s#'\"-][^:]*?))\\s*:(?:\\s|$)");

    private YamlDoctor() {}

    /**
     * 문법 오류를 설명함.
     *
     * @param text 파일 내용
     * @param error 파서가 알려 준 글
     */
    public static String explain(String text, String error) {
        String[] lines = text.split("\r?\n", -1);
        String message = error == null ? "" : error;
        List<Integer> marks = new ArrayList<>();
        Matcher matcher = LINE.matcher(message);
        while (matcher.find()) marks.add(Integer.parseInt(matcher.group(1)));
        if (marks.isEmpty()) return message.lines().findFirst().orElse("알 수 없는 오류");
        int first = marks.getFirst();
        int at = marks.getLast();
        for (int i = Math.min(first, at); i <= Math.min(at + 1, lines.length); i++) {
            if (line(lines, i).matches("^ *\\t.*")) return say(lines, i, "들여쓰기에 탭이 있습니다. 띄어쓰기 2칸으로 바꾸세요.");
        }
        if (message.contains("quoted scalar")) return say(lines, first, "따옴표가 닫히지 않았습니다. 값의 끝에 같은 따옴표를 붙이세요. 글 안의 '는 ''로 적습니다.");
        if (message.contains("mapping values are not allowed")) {
            String bad = line(lines, at);
            int colon = bad.indexOf(": ");
            if (colon >= 0 && bad.indexOf(": ", colon + 1) >= 0) {
                return say(lines, at, "값 안에 ': '가 있습니다. 값을 따옴표로 감싸세요. 예: " + bad.substring(0, colon).trim() + ": \"" + bad.substring(colon + 2).trim().replace("\"", "'") + "\"");
            }
            int above = at - 1;
            while (above > 1 && line(lines, above).isBlank()) above--;
            if (!line(lines, above).isBlank() && !line(lines, above).contains(":")) return say(lines, above, "키 뒤에 ':'가 없습니다. '키: 값'처럼 ':'와 띄어쓰기를 넣으세요.");
            return say(lines, at, "윗줄과 들여쓰기가 맞지 않습니다. 같은 단계의 키는 같은 칸에서 시작해야 합니다.");
        }
        if (message.contains("could not find expected ':'")) {
            int bad = at;
            while (bad > 1 && (line(lines, bad).isBlank() || line(lines, bad).contains(":"))) bad--;
            return say(lines, line(lines, bad).contains(":") ? at : bad, "키 뒤에 ':'가 없습니다. '키: 값'처럼 ':'와 띄어쓰기를 넣으세요.");
        }
        if (message.contains("cannot start any token")) return say(lines, at, "값이 " + special(line(lines, at)) + "로 시작할 수 없습니다. 값을 따옴표로 감싸세요.");
        if (message.contains("scanning an alias") || message.contains("scanning an anchor") || message.contains("undefined alias")) {
            return say(lines, at, "값이 * 또는 &로 시작하면 따옴표로 감싸야 합니다.");
        }
        if (message.contains("flow sequence") || message.contains("expected ',' or ']'")) return say(lines, first, "[ ] 목록이 닫히지 않았거나 쉼표가 빠졌습니다.");
        if (message.contains("flow mapping") || message.contains("expected ',' or '}'")) return say(lines, first, "{ } 묶음이 닫히지 않았거나 쉼표가 빠졌습니다.");
        if (message.contains("expected <block end>")) {
            String above = line(lines, at - 1);
            if (!above.isBlank() && !above.contains(":") && !above.trim().startsWith("-")) return say(lines, at - 1, "키 뒤에 ':'가 없습니다. '키: 값'처럼 ':'와 띄어쓰기를 넣으세요.");
            return say(lines, at, "들여쓰기가 윗줄과 맞지 않습니다. 같은 단계의 키는 같은 칸에서 시작해야 합니다.");
        }
        String reason = message.lines().map(String::trim).filter(each -> !each.isEmpty() && !each.startsWith("in '") && !each.startsWith("^")).reduce((a, b) -> each(a, b)).orElse("");
        return say(lines, at, reason);
    }

    /** 문제를 말하는 문장은 보통 마지막 쪽에 있음 */
    private static String each(String a, String b) { return b.startsWith("found") || b.startsWith("expected") || b.contains("not allowed") ? b : a; }

    private static String special(String line) {
        String value = line.replaceFirst("^[^:]*:\\s*", "").replaceFirst("^\\s*-\\s*", "");
        return value.isEmpty() ? "이 글자" : value.substring(0, 1);
    }

    private static String line(String[] lines, int number) { return number >= 1 && number <= lines.length ? lines[number - 1] : ""; }

    private static String say(String[] lines, int number, String reason) {
        String content = line(lines, number).trim();
        if (content.length() > 60) content = content.substring(0, 60) + "...";
        return number + "번째 줄" + (content.isEmpty() ? "" : " [" + content + "]") + ": " + reason;
    }

    /** 항목 안에서 오류 글이 말하는 줄. 찾지 못하면 항목이 시작하는 줄, 항목도 없으면 0 */
    public static int locate(String text, String entry, String message) {
        String[] lines = text.split("\r?\n", -1);
        int start = 0;
        for (int i = 0; i < lines.length && start == 0; i++) if (entry.equals(top(lines[i]))) start = i + 1;
        if (start == 0) return 0;
        int end = start;
        while (end < lines.length && top(lines[end]) == null) end++;
        Set<String> words = new LinkedHashSet<>();
        Matcher quoted = QUOTED.matcher(message);
        while (quoted.find()) words.add(quoted.group(1));
        int colon = message.lastIndexOf(": ");
        if (colon >= 0) words.add(message.substring(colon + 2).trim());
        Matcher key = Pattern.compile("^([a-z][a-z0-9_-]*)(?=은|을|의|에|에는|:)").matcher(message);
        if (key.find()) words.add(key.group(1));
        for (String word : words) {
            if (word.isBlank() || word.equals(entry)) continue;
            for (int i = start - 1; i < end; i++) {
                int hash = lines[i].indexOf(" #");
                String code = hash < 0 ? lines[i] : lines[i].substring(0, hash);
                if (Pattern.compile("(?<![\\w-])" + Pattern.quote(word) + "(?![\\w-])").matcher(code).find()) return i + 1;
            }
        }
        return start;
    }

    /** 두 번 적어 앞의 내용이 버려진 항목 */
    public static List<String> duplicates(String text) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> result = new ArrayList<>();
        String[] lines = text.split("\r?\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String name = top(lines[i]);
            if (name != null && !seen.add(name)) result.add((i + 1) + "번째 줄: '" + name + "'을(를) 두 번 적어 앞의 내용은 쓰이지 않습니다.");
        }
        return result;
    }

    private static String top(String line) {
        Matcher matcher = TOP.matcher(line);
        if (!matcher.find()) return null;
        for (int i = 1; i <= 3; i++) if (matcher.group(i) != null) return matcher.group(i);
        return null;
    }
}
