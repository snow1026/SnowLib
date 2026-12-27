package io.github.lumpq.snowlib.pack.engine;

import io.github.lumpq.snowlib.text.Tags;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

/**
 * 팩에 넣을 글자까지 정해진 HUD. 서버가 값을 채워 한 줄의 글로 그림.
 *
 * @param top 화면 위에서 그리는지 여부. 아니면 화면 아래
 * @param settings 표시 조건 등 그리기와 관계없는 설정
 */
public record HudView(AssetId id, boolean top, Map<String, Object> settings, List<Part> parts) {
    static final int QUARTER = 0xF8000; // 0.25픽셀, 다음 번호는 0.5픽셀

    /** 기본 글꼴로 그렸을 때 글자 하나의 폭. 간격 문자도 셈 */
    public static double width(int code) {
        if (code >= Glyph.NEGATIVE && code < Glyph.NEGATIVE + Glyph.STEPS) return -(1 << code - Glyph.NEGATIVE);
        if (code >= Glyph.POSITIVE && code < Glyph.POSITIVE + Glyph.STEPS) return 1 << code - Glyph.POSITIVE;
        if (code < 128) return HudCompiler.asciiWidth(code);
        return code >= 0x3001 && code <= 0x9FFF || code >= 0xF900 && code <= 0xFAFF || code >= 0xFF01 && code <= 0xFF5E ? 9 // 한자, 가나, 전각
                : code >= 0xAC00 && code <= 0xD7AF ? 8 : 6; // 한글은 8
    }

    /** 이미지 하나를 그리는 글자. code가 0이면 그릴 것이 없음 */
    public record Sprite(int code, int advance) {
        static final Sprite NONE = new Sprite(0, 0);
    }

    public enum Align {
        LEFT(0), CENTER(0.5), RIGHT(1);

        final double share;

        Align(double share) {
            this.share = share;
        }
    }

    /**
     * 글자를 그리는 방법.
     *
     * @param font 글꼴 이름. 기본 글꼴이면 null
     * @param codes 글자를 바꿔 쓸 번호. 비어 있으면 그대로 씀
     * @param advances 글자 폭. 그릴 수 없는 글자는 음수
     */
    public record Face(String font, Map<Integer, Integer> codes, IntToDoubleFunction advances) {}

    /** @param when 표시할 조건. 항상 표시하면 null */
    public record Base(String name, int x, String when, String color) {}

    public sealed interface Part {
        Base base();
    }

    /**
     * @param interval 장면을 바꿀 간격(틱)
     * @param value 장면을 고르는 비율. 시간에 따라 바꾸면 null
     * @param choice cases에서 고를 이름. 쓰지 않으면 null
     * @param cases 이름별 장면 번호. default는 맞는 것이 없을 때
     */
    public record Image(Base base, List<Sprite> frames, int interval, String value, String max, String choice, Map<String, Integer> cases) implements Part {}

    /** full과 trail은 1칸부터 가득 찬 모습까지의 순서 */
    public record Bar(Base base, Sprite empty, List<Sprite> full, List<Sprite> trail, int inset, String value, String max, boolean smooth) implements Part {}

    /** half와 empty는 없을 수 있음. rows는 아래 줄부터 */
    public record Icons(Base base, List<IconRow> rows, int count, int spacing, boolean fromRight, double per, String value, String max) implements Part {}

    public record IconRow(Sprite full, Sprite half, Sprite empty) {}

    public record Text(Base base, Face face, String text, Align align, boolean shadow) implements Part {}

    /**
     * 걸려 있는 효과 목록.
     *
     * @param icons 효과 이름별로 줄마다 쓸 이미지
     * @param backgrounds buff, debuff, other 순서로 줄마다 쓸 배경
     * @param blink 남은 시간이 이보다 짧으면 깜빡임(초)
     */
    public record Effects(Base base, int columns, int rows, int spacing, int size, Align align, boolean potions, boolean statuses, String show, List<String> exclude,
                          Map<String, List<Sprite>> icons, List<List<Sprite>> backgrounds, int backgroundWidth, List<Face> time, List<Face> level, int blink, boolean byTime) implements Part {}

    /** 시작한 자리로 돌아오는 한 줄. 가운데 정렬된 액션바나 보스바에서 x 0이 화면 가운데가 됨 */
    public static final class Line {
        private static final String CLEAR = "<shadow:#00000000>";

        private final StringBuilder out = new StringBuilder();
        private final boolean shadows;
        private double cursor;
        private boolean plain; // 그림자를 끈 상태인지

        /** @param shadows 글자 그림자를 끌 수 있는 버전인지 */
        public Line(boolean shadows) {
            this.shadows = shadows;
        }

        public void draw(Sprite sprite, double x, String color) {
            if (sprite == null || sprite.code() == 0) return;
            shadow(false);
            move(x);
            if (color != null) out.append("<color:").append(color).append('>');
            out.appendCodePoint(sprite.code());
            if (color != null) out.append("</color>");
            cursor += sprite.advance();
        }

        /** @param mini 색 태그를 담은 글. 굵게처럼 폭을 바꾸는 태그와 그릴 수 없는 글자는 뺌 */
        public void text(Face face, String mini, double x, Align align, boolean shadow, String color) {
            StringBuilder body = new StringBuilder();
            double width = 0;
            for (int i = 0; i < mini.length(); ) {
                char c = mini.charAt(i);
                if (c == '<') {
                    int end = Tags.findEnd(mini, i);
                    if (end > 0 && isTag(mini.substring(i + 1, end))) {
                        String tag = mini.substring(i + 1, end).toLowerCase(Locale.ROOT);
                        if (!tag.matches("/?(b|bold|font.*|newline|br|reset|i|em|italic)")) body.append(mini, i, end + 1);
                        i = end + 1;
                        continue;
                    }
                }
                if (c == '\\' && i + 1 < mini.length() && (mini.charAt(i + 1) == '<' || mini.charAt(i + 1) == '\\')) c = mini.charAt(++i);
                int code = c == '<' || c == '\\' ? c : mini.codePointAt(i);
                i += Character.charCount(code);
                double advance = face.advances().applyAsDouble(code);
                if (advance < 0) advance = face.advances().applyAsDouble(code = '?');
                if (advance < 0) continue;
                width += advance;
                int shown = face.codes().getOrDefault(code, code);
                if (shown == '<' || shown == '\\') body.append('\\');
                body.appendCodePoint(shown);
            }
            if (width == 0) return;
            shadow(shadow);
            move(x - Math.floor(width * align.share));
            if (color != null) out.append("<color:").append(color).append('>');
            if (face.font() != null) out.append("<font:").append(face.font()).append('>');
            out.append(body);
            if (face.font() != null) out.append("</font>");
            if (color != null) out.append("</color>");
            cursor += width;
        }

        /** 폭을 아는 다른 글을 가운데에 놓음 */
        public void center(String mini, double width) {
            shadow(true);
            move(-Math.floor(width / 2));
            out.append(mini);
            cursor += width;
        }

        public boolean isEmpty() { return out.isEmpty(); }

        public String finish() {
            if (out.isEmpty()) return "";
            move(0);
            shadow(true);
            return "<white>" + out + "</white>";
        }

        private static boolean isTag(String body) { return body.matches("[/!]?[#a-zA-Z][^<>]*"); }

        private void shadow(boolean on) {
            if (!shadows || on != plain) return;
            out.append(on ? "</shadow>" : CLEAR);
            plain = !on;
        }

        private void move(double x) {
            double way = Math.round((x - cursor) * 4) / 4.0;
            int whole = (int) Math.floor(way);
            out.append(Glyph.shift(whole));
            int quarters = (int) ((way - whole) * 4);
            if ((quarters & 1) != 0) out.appendCodePoint(QUARTER);
            if ((quarters & 2) != 0) out.appendCodePoint(QUARTER + 1);
            cursor += way;
        }
    }
}
