package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lumpq.snowlib.MinecraftVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class HudTest {
    @TempDir Path root;
    private PackReport report;
    private PackInput input;
    private double[] value = {10, 20};
    private boolean condition = true;
    private List<HudPainter.Active> active = List.of();

    @BeforeEach
    void setUp() {
        report = new PackReport();
        input = new PackInput(report);
    }

    private final HudPainter.Values values = new HudPainter.Values() {
        @Override public boolean test(String text) { return condition; }

        @Override public double[] value(String name, String max) { return value; }

        @Override public String text(String template) { return template; }

        @Override public List<HudPainter.Active> effects(boolean potions, boolean statuses) { return active; }
    };

    /** 클라이언트가 글자를 그리는 자리. x는 화면 가운데, y는 화면 아래(top이면 위) 기준 */
    private record Drawn(int code, double x, int y, String file) {}

    @Test
    void barsAreDrawnAtTheExactPlaceAndReturn() throws IOException {
        png("status/empty.png", 81, 9);
        png("status/full.png", 77, 5);
        write("status.yml", "elements:\n  hp: {type: bar, at: health, x: 3, empty: empty, full: full, smooth: false}\n  high: {type: image, x: 0, y: -200, image: full, align: center}");
        PackCompiler.Output output = compile("26.3");
        List<Drawn> drawn = draw(output, "snowlib:status");
        assertEquals(List.of(), report.warnings());
        assertEquals(3, drawn.size());
        assertPlace(-88, -39, drawn.get(0)); // 바닐라 체력 자리 + 3
        assertPlace(-86, -37, drawn.get(1)); // 테두리 안쪽
        assertPlace(-38, -200, drawn.get(2)); // 액션바보다 위
        value = new double[] {0, 20};
        assertEquals(2, draw(output, "snowlib:status").size());
        value = new double[] {0.01, 20};
        assertEquals(3, draw(output, "snowlib:status").size());
    }

    @Test
    void directionsFillFromTheRightSide() throws IOException {
        png("full.png", 10, 4);
        write("a.yml", "elements:\n  l: {type: bar, x: 0, y: 0, full: full, value: health, direction: left, steps: 2, smooth: false}\n  u: {type: bar, x: 0, y: 0, full: full, value: health, direction: up, steps: 2, smooth: false}");
        PackCompiler.Output output = compile("26.3");
        List<Drawn> drawn = draw(output, "snowlib:a");
        BufferedImage left = cell(output, drawn.get(0));
        assertEquals(0, left.getRGB(4, 0) >>> 24);
        assertEquals(255, left.getRGB(5, 0) >>> 24);
        BufferedImage up = cell(output, drawn.get(1));
        assertEquals(0, up.getRGB(0, 1) >>> 24);
        assertEquals(255, up.getRGB(0, 2) >>> 24);
    }

    @Test
    void iconsFollowValueMaximumAndDirection() throws IOException {
        for (String name : List.of("f", "h", "e")) png(name + ".png", 9, 9, name.charAt(0));
        write("a.yml", "elements:\n  i: {type: icons, at: food, full: f, half: h, empty: e, per: 2, rows: 2}");
        PackCompiler.Output output = compile("26.3");
        value = new double[] {5, 24};
        List<Drawn> drawn = draw(output, "snowlib:a");
        assertEquals(12 + 3, drawn.size()); // 칸 12개 + 채운 2개 + 반쪽 1개
        assertPlace(10 + 72, -39, drawn.getFirst());
        assertPlace(10 + 64, -39, drawn.get(2));
        assertPlace(10 + 72, -49, drawn.get(13)); // 둘째 줄은 위로
    }

    @Test
    void imagesAnimateAndChoose() throws IOException {
        png("strip.png", 4, 12);
        png("b.png", 5, 4, 2);
        write("a.yml", "anchor: top\nelements:\n  s: {type: image, x: 2, y: 0, image: strip, frames: 3, interval: 2t}\n  c: {type: image, x: 0, y: 30, choice: Night, cases: {night: b, default: strip}}");
        PackCompiler.Output output = compile("26.3");
        assertEquals(List.of(), report.warnings());
        List<Drawn> drawn = draw(output, "snowlib:a");
        assertPlace(2, 0, drawn.get(0));
        assertPlace(0, 30, drawn.get(1));
        assertTrue(output.files().containsKey("assets/minecraft/textures/gui/sprites/boss_bar/yellow_background.png"));
    }

    @Test
    void textIsMeasuredAndSanitized() throws IOException {
        write("a.yml", "elements:\n  t: {type: text, x: 10, y: -60, align: center, text: \"<red><bold>Hi.\\\\<한\"}");
        PackCompiler.Output output = compile("26.3");
        assertTrue(report.warnings().getFirst().contains("TTF"));
        List<Drawn> drawn = draw(output, "snowlib:a");
        assertEquals(5, drawn.size()); // H i . < ?
        assertPlace(10 - (6 + 2 + 2 + 5 + 6) / 2, -60, drawn.getFirst());
        String line = line(output, "snowlib:a");
        assertTrue(line.contains("<red>"));
        assertFalse(line.contains("bold"));
        write("b.yml", "elements:\n  t: {type: text, x: 0, y: -80, text: hi}");
        compile("26.3");
        assertTrue(report.warnings().stream().anyMatch(text -> text.contains("73픽셀")), report.warnings().toString());
    }

    @Test
    void effectsShowOwnedImagesTimeAndLevel() throws IOException {
        png("a/effects/burning.png", 16, 16);
        png("a/back.png", 24, 24);
        write("a.yml", "elements:\n  e: {type: effects, x: 0, y: -60, columns: 2, size: 18, spacing: 24, buff-background: back, exclude: [wither]}");
        PackCompiler.Output output = compile("26.3");
        active = List.of(new HudPainter.Active(List.of("speed"), 0, 3, 75), new HudPainter.Active(List.of("snowexample:burning", "burning"), 1, 1, 4.2),
                new HudPainter.Active(List.of("wither"), 1, 1, 50), new HudPainter.Active(List.of("unknown"), 1, 1, 50));
        List<Drawn> drawn = draw(output, "snowlib:a");
        assertEquals(1 + 1 + 1 + 4 + 1 + 1, drawn.size()); // 배경, 아이콘, 3, 1:15 / 아이콘, 5
        assertPlace(-3, -63, drawn.getFirst());
        assertPlace(0, -60, drawn.get(1));
        assertEquals("minecraft:mob_effect/speed.png", drawn.get(1).file());
        assertPlace(24, -60, drawn.get(7));
        assertFalse(new String(compile("1.21.4").files().get("assets/minecraft/font/default.json"), StandardCharsets.UTF_8).contains("nautilus"));
        assertTrue(new String(output.files().get("assets/minecraft/font/default.json"), StandardCharsets.UTF_8).contains("nautilus"));
    }

    @Test
    void ttfTextUsesItsOwnWidths() throws IOException {
        Path fonts = Files.createDirectories(root.resolve("font"));
        Files.copy(Path.of("../snowlib-plugin/src/main/resources/example-pack/font/example/pixel.ttf"), fonts.resolve("pixel.ttf"));
        new AssetLoader(input).fonts(fonts, "snowlib");
        write("a.yml", "elements:\n  t: {type: text, x: 0, y: -100, font: pixel, text: HP}");
        PackCompiler.Output output = compile("26.3");
        assertEquals(List.of(), report.warnings());
        String font = output.files().keySet().stream().filter(path -> path.contains("font/hud/pixel")).findFirst().orElseThrow();
        JsonObject ttf = JsonParser.parseString(new String(output.files().get(font), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers").get(0).getAsJsonObject();
        assertEquals(-28, ttf.getAsJsonArray("shift").get(1).getAsDouble()); // 액션바의 글자는 -72에 있음
        assertTrue(line(output, "snowlib:a").contains("<font:snowlib:hud/pixel_0>HP</font>"));
    }

    @Test
    void hidesVanillaPartsAndReportsMistakes() throws IOException {
        png("x.png", 4, 4);
        write("a.yml", "hide: [health, experience, effects]\nelements:\n  a: {type: image, x: 0, y: 0, image: x}\n  b: {type: image, x: 0, y: 0, image: none}\n  c: {type: image, image: x}\n  d: {type: bar, at: hotbar, full: x}");
        PackCompiler.Output output = compile("26.3");
        assertEquals(1, output.huds().get(AssetId.parse("a", "snowlib")).parts().size());
        assertEquals(3, report.warnings().size(), report.warnings().toString());
        for (String part : List.of("heart/full", "heart/withered_hardcore_half_blinking", "heart/container_hardcore", "experience_bar_progress")) {
            assertTrue(output.files().containsKey("assets/minecraft/textures/gui/sprites/hud/" + part + ".png"), part);
        }
        write("b.yml", "hide: [everything]\nelements: {a: {type: image, x: 0, y: 0, image: x}}");
        assertFalse(compile("26.3").huds().containsKey(AssetId.parse("b", "snowlib")));
    }

    @Test
    void exampleHudsBuildWithoutWarnings() throws IOException {
        new AssetLoader(input).huds(Path.of("../snowlib-plugin/src/main/resources/example-pack/hud"), "snowlib");
        PackCompiler.Output output = new PackCompiler(input, IdLock.load(root.resolve("ids.yml")), "", name -> true).compile(PackTarget.of(MinecraftVersion.parse("26.3")));
        assertEquals(List.of(), report.warnings());
        Path preview = Files.createDirectories(Path.of("build/hud-preview"));
        for (HudView view : output.huds().values()) Files.write(preview.resolve(view.id().path().replace('/', '_') + ".png"), HudPreview.render(view, output.files()));
        assertEquals(2, output.huds().size());
    }

    // ---- 도구 ----
    private PackCompiler.Output compile(String version) throws IOException {
        PackInput fresh = new PackInput(report);
        fresh.fonts().putAll(input.fonts());
        new AssetLoader(fresh).huds(root, "snowlib");
        return new PackCompiler(fresh, IdLock.load(root.resolve("ids.lock.yml")), "", name -> true).compile(PackTarget.of(MinecraftVersion.parse(version)));
    }

    private String line(PackCompiler.Output output, String id) {
        HudView.Line line = new HudView.Line(true);
        new HudPainter().paint(output.huds().get(AssetId.parse(id, "snowlib")), values, 0, line);
        return line.finish();
    }

    private List<Drawn> draw(PackCompiler.Output output, String id) throws IOException {
        Map<Integer, Double> advances = new HashMap<>();
        Map<Integer, int[]> places = new HashMap<>();
        Map<Integer, String> names = new HashMap<>();
        for (var element : JsonParser.parseString(new String(output.files().get("assets/minecraft/font/default.json"), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("providers")) {
            JsonObject provider = element.getAsJsonObject();
            if (provider.get("type").getAsString().equals("space")) {
                provider.getAsJsonObject("advances").entrySet().forEach(entry -> advances.put(entry.getKey().codePointAt(0), entry.getValue().getAsDouble()));
                continue;
            }
            String file = provider.get("file").getAsString();
            int height = provider.get("height").getAsInt();
            int ascent = provider.get("ascent").getAsInt();
            assertTrue(ascent <= height, "클라이언트가 거부하는 높이");
            JsonArray rows = provider.getAsJsonArray("chars");
            byte[] data = output.files().get("assets/" + file.replace(":", "/textures/"));
            for (int row = 0; row < rows.size(); row++) {
                int[] codes = rows.get(row).getAsString().codePoints().toArray();
                for (int column = 0; column < codes.length; column++) {
                    if (codes[column] == 0) continue;
                    names.put(codes[column], file);
                    places.put(codes[column], new int[] {ascent, row, column, rows.size(), codes.length});
                    if (data == null) continue;
                    BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
                    int width = image.getWidth() / codes.length;
                    int tall = image.getHeight() / rows.size();
                    assertTrue(width <= 256 && tall <= 256);
                    advances.put(codes[column], (double) (int) (0.5 + PackCompiler.visibleWidth(image.getSubimage(column * width, row * tall, width, tall)) * ((float) height / tall)) + 1);
                }
            }
        }
        cells = places;
        // 바닐라 글자의 폭은 서버가 셈한 값을 씀
        double x = 0;
        List<Drawn> drawn = new ArrayList<>();
        for (int code : line(output, id).replaceAll("<[^<>]*>", "").codePoints().toArray()) {
            boolean top = output.huds().get(AssetId.parse(id, "snowlib")).top();
            if (places.containsKey(code)) drawn.add(new Drawn(code, x, (top ? 10 : -65) - places.get(code)[0], names.get(code)));
            Double advance = advances.get(code);
            if (advance == null) {
                String file = names.get(code);
                advance = file == null ? null : file.contains("ascii") ? HudCompiler.asciiWidth(places.get(code)[1] * 16 + places.get(code)[2]) : 18.0; // speed의 보이는 폭 17 + 1
            }
            x += Objects.requireNonNull(advance, () -> "폭을 모르는 글자 " + Integer.toHexString(code));
        }
        assertEquals(0, x, 0.01, "시작한 자리로 돌아와야 함");
        return drawn;
    }

    private Map<Integer, int[]> cells;

    private BufferedImage cell(PackCompiler.Output output, Drawn drawn) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(output.files().get("assets/" + drawn.file().replace(":", "/textures/"))));
        int[] at = cells.get(drawn.code());
        int width = image.getWidth() / at[4];
        int height = image.getHeight() / at[3];
        return image.getSubimage(at[2] * width, at[1] * height, width, height);
    }

    private static void assertPlace(double x, int y, Drawn drawn) {
        assertEquals(x, drawn.x(), 0.01, "x");
        assertEquals(y, drawn.y(), "y");
    }

    private void png(String path, int width, int height) throws IOException { png(path, width, height, 1); }

    private void png(String path, int width, int height, int seed) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) image.setRGB(x, y, 0xFF000000 | seed * 7919 + x * 31 + y * 1031);
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    private void write(String path, String text) throws IOException {
        Files.createDirectories(root.resolve(path).getParent());
        Files.writeString(root.resolve(path), text);
    }
}
