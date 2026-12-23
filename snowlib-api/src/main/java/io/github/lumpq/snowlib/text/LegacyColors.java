package io.github.lumpq.snowlib.text;

/** 기존 Bukkit 색 코드 문자열을 MiniMessage 문자열로 변환하는 유틸리티입니다. */
public final class LegacyColors {
    private static final String[] NAMES = {
            "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
            "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"};

    private LegacyColors() {}

    /**
     * {@code &} 또는 {@code §} 접두사의 legacy 색·서식 코드를 MiniMessage로 변환합니다.
     * 지원 형식에는 {@code &a}, {@code &l}, {@code &r}, {@code &#rrggbb}가 포함됩니다.
     * 일반 {@code <} 및 backslash 문자는 MiniMessage markup으로 해석되지 않도록 escape합니다.
     *
     * @param input legacy 코드와 일반 문자가 포함된 문자열
     * @return 변환된 MiniMessage 문자열
     */
    public static String toMini(String input) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < input.length()) {
                char code = Character.toLowerCase(input.charAt(i + 1));
                int color = Character.digit(code, 16);
                if (color >= 0) {
                    out.append("<reset><").append(NAMES[color]).append('>'); // 레거시는 색을 넣으면 장식이 초기화됨
                    i++;
                    continue;
                }
                String decoration = switch (code) {
                    case 'k' -> "obfuscated";
                    case 'l' -> "bold";
                    case 'm' -> "strikethrough";
                    case 'n' -> "underlined";
                    case 'o' -> "italic";
                    case 'r' -> "reset";
                    default -> null;
                };
                if (decoration != null) {
                    out.append('<').append(decoration).append('>');
                    i++;
                    continue;
                }
                if (code == '#' && i + 8 <= input.length()
                        && input.substring(i + 2, i + 8).matches("[0-9a-fA-F]{6}")) {
                    out.append("<reset><#").append(input, i + 2, i + 8).append('>');
                    i += 7;
                    continue;
                }
            }
            if (c == '<' || c == '\\') out.append('\\');
            out.append(c);
        }
        return out.toString();
    }
}
