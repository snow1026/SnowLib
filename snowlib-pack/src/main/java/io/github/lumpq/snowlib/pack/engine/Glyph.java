package io.github.lumpq.snowlib.pack.engine;

/** 창 제목 앞에 붙여 배경 이미지를 그리는 문자. 그린 뒤 원래 위치로 돌아오므로 제목은 밀리지 않음 */
public record Glyph(int codePoint, int before, int after) {
    static final int STEPS = 9; // 1, 2, 4 ... 256픽셀
    static final int NEGATIVE = 0xE080;
    static final int POSITIVE = 0xE090;

    public String text() {
        return shift(before) + Character.toString(codePoint) + shift(after);
    }

    /** 커서를 옆으로 옮기는 문자. 음수면 왼쪽 */
    public static String shift(int pixels) {
        StringBuilder out = new StringBuilder();
        int base = pixels < 0 ? NEGATIVE : POSITIVE;
        int left = Math.abs(pixels);
        for (int step = STEPS - 1; step >= 0; step--) {
            for (; left >= 1 << step; left -= 1 << step) out.append((char) (base + step));
        }
        return out.toString();
    }
}
