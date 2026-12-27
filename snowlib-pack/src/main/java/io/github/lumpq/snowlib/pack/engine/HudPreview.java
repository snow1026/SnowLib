package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 게임을 켜지 않고 위치를 볼 수 있게, 완성된 팩의 글자를 클라이언트와 같은 규칙으로 그림. 바닐라 이미지와 글꼴은 서버에 없으므로 회색 칸으로 표시함
 */
public final class HudPreview {
    private static final int WIDTH = 427; // 854×480 창에서 GUI 크기 2
    private static final int HEIGHT = 240;
    private static final int ZOOM = 3;

    /** @param image null이면 이미지 대신 회색 칸을 그림 */
    private record Drawn(BufferedImage image, int width, int height, int ascent, double advance) {}

    private final Map<Integer, Drawn> glyphs = new HashMap<>();
    private final BufferedImage screen = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);

    private HudPreview(Map<String, byte[]> files) throws IOException {
        JsonObject font = JsonParser.parseString(new String(files.get("assets/minecraft/font/default.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        Map<String, BufferedImage> images = new HashMap<>();
        for (JsonElement element : font.getAsJsonArray("providers")) {
            JsonObject provider = element.getAsJsonObject();
            if (provider.get("type").getAsString().equals("space")) {
                provider.getAsJsonObject("advances").entrySet().forEach(entry -> glyphs.put(entry.getKey().codePointAt(0), new Drawn(null, 0, 0, 0, entry.getValue().getAsDouble())));
                continue;
            }
            if (!provider.get("type").getAsString().equals("bitmap")) continue;
            String file = provider.get("file").getAsString();
            byte[] data = files.get("assets/" + file.replace(":", "/textures/"));
            if (data != null && !images.containsKey(file)) images.put(file, ImageIO.read(new ByteArrayInputStream(data)));
            if (provider.has("height") && provider.has("ascent")) bitmap(provider, file, images.get(file));
        }
    }

    private void bitmap(JsonObject provider, String file, BufferedImage image) {
        JsonArray rows = provider.getAsJsonArray("chars");
        int height = provider.get("height").getAsInt();
        int ascent = provider.get("ascent").getAsInt();
        for (int row = 0; row < rows.size(); row++) {
            int[] codes = rows.get(row).getAsString().codePoints().toArray();
            for (int column = 0; column < codes.length; column++) {
                if (codes[column] == 0) continue;
                if (image == null) {
                    boolean text = file.equals("minecraft:font/ascii.png");
                    int width = text ? HudCompiler.advance(HudCompiler.asciiWidth(row * 16 + column) - 1, height / 8.0) : HudCompiler.vanillaAdvance(file, height);
                    glyphs.put(codes[column], new Drawn(null, width - 1, text ? height - 1 : height, ascent, width));
                    continue;
                }
                int cellWidth = image.getWidth() / codes.length;
                int cellHeight = image.getHeight() / rows.size();
                BufferedImage cell = image.getSubimage(column * cellWidth, row * cellHeight, cellWidth, cellHeight);
                double scale = (double) height / cellHeight;
                glyphs.put(codes[column], new Drawn(cell, (int) Math.round(cellWidth * scale), height, ascent, (int) (0.5 + PackCompiler.visibleWidth(cell) * scale) + 1));
            }
        }
    }

    /** 모든 값이 65%일 때의 모습. 조건이 있는 요소는 그리지 않음 */
    public static byte[] render(HudView view, Map<String, byte[]> files) throws IOException {
        HudView.Line line = new HudView.Line(true);
        // 값에 따라 고르는 이미지는 첫 번째 것을 보여 줌
        List<HudView.Part> parts = view.parts().stream().map(part -> part instanceof HudView.Image image && image.choice() != null
                ? new HudView.Image(image.base(), image.frames(), image.interval(), null, null, null, Map.of()) : part).toList();
        new HudPainter().paint(new HudView(view.id(), view.top(), view.settings(), parts), new HudPainter.Values() {
            @Override
            public boolean test(String condition) { return false; }

            @Override
            public double[] value(String value, String max) { return new double[] {13, 20}; }

            @Override
            public String text(String template) { return template.replaceAll("<(?!/?(#|color|c:|[a-z_]*(red|gold|gray|white|blue|green|aqua|yellow|black|purple)>))[^<>]*>", "13"); }

            @Override
            public List<HudPainter.Active> effects(boolean potions, boolean statuses) {
                return List.of(new HudPainter.Active(List.of("speed"), 0, 2, 95), new HudPainter.Active(List.of("strength"), 0, 1, 42), new HudPainter.Active(List.of("poison"), 1, 1, 12));
            }
        }, 0, line);
        HudPreview preview = new HudPreview(files);
        preview.background();
        preview.draw(line.finish(), view.top() ? 10 : HEIGHT - 65);
        BufferedImage large = new BufferedImage(WIDTH * ZOOM, HEIGHT * ZOOM, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < large.getWidth(); x++) for (int y = 0; y < large.getHeight(); y++) large.setRGB(x, y, preview.screen.getRGB(x / ZOOM, y / ZOOM));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(large, "png", out);
        return out.toByteArray();
    }

    private void background() {
        fill(0, 0, WIDTH, HEIGHT, 0xFF5F7F4F);
        int center = WIDTH / 2;
        for (int i = 0; i < 9; i++) outline(center - 90 + i * 20, HEIGHT - 21, 20, 20); // 핫바
        outline(center - 91, HEIGHT - 29, 182, 5); // 경험치
        for (int i = 0; i < 10; i++) {
            outline(center - 91 + i * 8, HEIGHT - 39, 9, 9); // 체력
            outline(center + 82 - i * 8, HEIGHT - 39, 9, 9); // 배고픔
        }
    }

    private void outline(int x, int y, int width, int height) {
        fill(x, y, width, 1, 0x60000000);
        fill(x, y + height - 1, width, 1, 0x60000000);
        fill(x, y, 1, height, 0x60000000);
        fill(x + width - 1, y, 1, height, 0x60000000);
    }

    /** 클라이언트처럼 전체 폭의 절반만큼 왼쪽에서 시작함 */
    private void draw(String mini, int baseline) {
        String text = mini.replaceAll("<[^<>]*>", "");
        double total = text.codePoints().mapToDouble(code -> glyphs.containsKey(code) ? glyphs.get(code).advance() : HudView.width(code)).sum();
        double x = WIDTH / 2 - (int) Math.ceil(total) / 2;
        for (int code : text.codePoints().toArray()) {
            Drawn glyph = glyphs.get(code);
            if (glyph == null) {
                if (code != ' ') fill((int) x, baseline - 7, (int) HudView.width(code) - 1, 7, 0xFFCCCCCC);
                x += HudView.width(code);
                continue;
            }
            for (int px = 0; px < glyph.width(); px++) {
                for (int py = 0; py < glyph.height(); py++) {
                    int color = glyph.image() == null ? 0xFFCCCCCC : glyph.image().getRGB(px * glyph.image().getWidth() / glyph.width(), py * glyph.image().getHeight() / glyph.height());
                    fill((int) Math.round(x) + px, baseline - glyph.ascent() + py, 1, 1, color);
                }
            }
            x += glyph.advance();
        }
    }

    private void fill(int x, int y, int width, int height, int argb) {
        double alpha = (argb >>> 24) / 255.0;
        if (alpha == 0) return;
        Color top = new Color(argb);
        for (int px = Math.max(0, x); px < Math.min(WIDTH, x + width); px++) {
            for (int py = Math.max(0, y); py < Math.min(HEIGHT, y + height); py++) {
                Color under = new Color(screen.getRGB(px, py));
                screen.setRGB(px, py, new Color((int) (top.getRed() * alpha + under.getRed() * (1 - alpha)), (int) (top.getGreen() * alpha + under.getGreen() * (1 - alpha)),
                        (int) (top.getBlue() * alpha + under.getBlue() * (1 - alpha))).getRGB());
            }
        }
    }
}
