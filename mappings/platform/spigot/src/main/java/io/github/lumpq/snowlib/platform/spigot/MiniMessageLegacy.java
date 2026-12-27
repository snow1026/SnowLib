package io.github.lumpq.snowlib.platform.spigot;

import io.github.lumpq.snowlib.text.Tags;
import net.md_5.bungee.api.ChatColor;

import java.util.*;

/**
 * MiniMessage를 § 코드로 변환. 지원: 색 이름, #hex, color:, 장식, reset, newline.
 * click, hover, gradient 등은 제거되고 첫 색이나 텍스트만 남음.
 */
final class MiniMessageLegacy {
    private record Open(String name, String style, boolean color) {}

    private static final Map<String, Character> COLORS = Map.ofEntries(
            Map.entry("black", '0'), Map.entry("dark_blue", '1'), Map.entry("dark_green", '2'),
            Map.entry("dark_aqua", '3'), Map.entry("dark_red", '4'), Map.entry("dark_purple", '5'),
            Map.entry("gold", '6'), Map.entry("gray", '7'), Map.entry("grey", '7'),
            Map.entry("dark_gray", '8'), Map.entry("dark_grey", '8'), Map.entry("blue", '9'),
            Map.entry("green", 'a'), Map.entry("aqua", 'b'), Map.entry("red", 'c'),
            Map.entry("light_purple", 'd'), Map.entry("yellow", 'e'), Map.entry("white", 'f'));
    private static final Map<String, Character> DECORATIONS = Map.ofEntries(
            Map.entry("bold", 'l'), Map.entry("b", 'l'), Map.entry("italic", 'o'), Map.entry("em", 'o'),
            Map.entry("i", 'o'), Map.entry("underlined", 'n'), Map.entry("u", 'n'),
            Map.entry("strikethrough", 'm'), Map.entry("st", 'm'), Map.entry("obfuscated", 'k'),
            Map.entry("obf", 'k'));
    private static final Set<String> STRIPPED = Set.of(
            "click", "hover", "insertion", "font", "key", "lang", "tr", "translatable", "selector",
            "sel", "nbt", "transition", "rainbow", "gradient", "shadow");

    private MiniMessageLegacy() {}

    static String convert(String input) {
        StringBuilder out = new StringBuilder();
        List<Open> open = new ArrayList<>();
        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            if (c == '\\' && i + 1 < input.length() && (input.charAt(i + 1) == '<' || input.charAt(i + 1) == '\\')) {
                out.append(input.charAt(i + 1));
                i += 2;
                continue;
            }
            int end = c == '<' ? Tags.findEnd(input, i) : -1;
            if (end > 0 && handle(input.substring(i + 1, end), open, out)) {
                i = end + 1;
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    /** 태그를 처리했으면 true, 모르는 태그면 false(그대로 출력) */
    private static boolean handle(String body, List<Open> open, StringBuilder out) {
        if (body.startsWith("/")) {
            String name = body.substring(1).split(":")[0].toLowerCase(Locale.ROOT);
            for (int i = open.size() - 1; i >= 0; i--) {
                if (open.get(i).name().equals(name)) {
                    open.remove(i);
                    emit(open, out);
                    return true;
                }
            }
            return STRIPPED.contains(name);
        }
        if (body.startsWith("!")) return true; // <!italic> 같은 부정은 무시
        if (body.matches("#[0-9a-fA-F]{6}")) {
            push(open, out, new Open("#", hex(body), true));
            return true;
        }
        Tags.Tag tag = Tags.parse(body);
        if (tag == null) return false;
        String name = tag.name().toLowerCase(Locale.ROOT);
        if (name.equals("reset")) {
            open.clear();
            out.append("§r");
        } else if (name.equals("newline") || name.equals("br")) {
            out.append('\n');
        } else if (COLORS.containsKey(name)) {
            push(open, out, new Open(name, "§" + COLORS.get(name), true));
        } else if ((name.equals("color") || name.equals("colour") || name.equals("c")) && !tag.args().isEmpty()) {
            String value = tag.args().getFirst().toLowerCase(Locale.ROOT);
            String style = value.startsWith("#") ? hex(value) : COLORS.containsKey(value) ? "§" + COLORS.get(value) : null;
            if (style == null) return false;
            push(open, out, new Open("color", style, true));
        } else if (DECORATIONS.containsKey(name)) {
            push(open, out, new Open(name, "§" + DECORATIONS.get(name), false));
        } else {
            return STRIPPED.contains(name);
        }
        return true;
    }

    private static String hex(String value) {
        try {
            return ChatColor.of(value).toString();
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private static void push(List<Open> open, StringBuilder out, Open tag) {
        open.add(tag);
        emit(open, out);
    }

    // 레거시는 일부만 끌 수 없으므로 초기화 후 열린 스타일을 다시 적용
    private static void emit(List<Open> open, StringBuilder out) {
        out.append("§r");
        for (int i = open.size() - 1; i >= 0; i--) {
            if (open.get(i).color()) {
                out.append(open.get(i).style());
                break;
            }
        }
        open.stream().filter(o -> !o.color()).forEach(o -> out.append(o.style()));
    }
}
