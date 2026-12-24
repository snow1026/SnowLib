package io.github.lumpq.snowlib.pack.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lumpq.snowlib.MinecraftVersion;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackCompilerTest {
    @TempDir Path root;
    private PackReport report;
    private PackInput input;
    private AssetLoader loader;
    private IdLock ids;

    @BeforeEach
    void setUp() throws IOException {
        report = new PackReport();
        input = new PackInput(report);
        loader = new AssetLoader(input);
        ids = IdLock.load(root.resolve("ids.yml"));
    }

    // ---- 아이템 ----
    @Test
    void pngOnlyItemPerVersion() throws IOException {
        write("items/weapon/ruby.png", png(16, 16, 16));
        write("items/weapon/ruby.yml", "handheld: true\nmaterials: [diamond_sword, bow]");
        loader.items(root.resolve("items"), "snowlib");

        PackCompiler.Output latest = compile("26.4");
        assertEquals("minecraft:item/handheld", json(latest, "assets/snowlib/models/item/weapon/ruby.json").get("parent").getAsString());
        assertEquals("snowlib:item/weapon/ruby", json(latest, "assets/snowlib/items/weapon/ruby.json")
                .getAsJsonObject("model").get("model").getAsString());
        assertTrue(latest.files().containsKey("assets/snowlib/textures/item/weapon/ruby.png"));
        assertFalse(latest.files().containsKey("assets/minecraft/models/item/diamond_sword.json"));

        assertFalse(compile("1.21.3").files().containsKey("assets/snowlib/items/weapon/ruby.json"));
        assertTrue(report.warnings().isEmpty());

        PackCompiler.Output old = compile("1.21.1");
        JsonObject base = json(old, "assets/minecraft/models/item/diamond_sword.json");
        JsonObject override = base.getAsJsonArray("overrides").get(0).getAsJsonObject();
        assertEquals(IdLock.FIRST_ITEM, override.getAsJsonObject("predicate").get("custom_model_data").getAsInt());
        assertEquals("snowlib:item/weapon/ruby", override.get("model").getAsString());
        assertFalse(old.files().containsKey("assets/minecraft/models/item/bow.json"));
        assertEquals(1, report.warnings().size());
    }

    @Test
    void modelTexturesAreLinkedToFiles() throws IOException {
        write("items/hammer.json", "{\"textures\":{\"0\":\"item/hammer\",\"1\":\"parts/gem\",\"2\":\"item/stick\",\"particle\":\"#0\",\"3\":\"missing\"}}");
        write("items/hammer.png", png(16, 16, 16));
        write("items/parts/gem.png", png(16, 16, 16));
        loader.items(root.resolve("items"), "snowlib");
        PackCompiler.Output out = compile("26.4");
        JsonObject textures = json(out, "assets/snowlib/models/item/hammer.json").getAsJsonObject("textures");
        assertEquals("snowlib:item/hammer", textures.get("0").getAsString());
        assertEquals("snowlib:item/parts/gem", textures.get("1").getAsString());
        assertEquals("item/stick", textures.get("2").getAsString());
        assertEquals("#0", textures.get("particle").getAsString());
        assertTrue(out.files().containsKey("assets/snowlib/textures/item/parts/gem.png"));
        assertFalse(out.files().containsKey("assets/snowlib/items/parts/gem.json"), "모델 전용 이미지는 아이템이 아님");
        assertEquals(1, report.warnings().size());
    }

    @Test
    void apiModelReadsNeighbourTextures() throws IOException {
        Map<String, byte[]> files = Map.of("items/a/axe.json", bytes("{\"textures\":{\"0\":\"blade\"}}"), "items/a/blade.png", png(16, 16, 16));
        loader.item(files::get, "items/a/axe.json", "myplugin", "a/axe", null, null);
        PackCompiler.Output out = compile("26.4");
        assertEquals("myplugin:item/a/blade", json(out, "assets/myplugin/models/item/a/axe.json").getAsJsonObject("textures").get("0").getAsString());
        assertTrue(out.files().containsKey("assets/myplugin/textures/item/a/blade.png"));
    }

    @Test
    void rotationsFitTheVersion() throws IOException {
        write("items/r.json", "{\"elements\":[{\"from\":[0,0,0],\"to\":[1,1,1],\"rotation\":{\"x\":0,\"y\":30,\"z\":0,\"origin\":[8,8,8]}},"
                + "{\"from\":[0,0,0],\"to\":[1,1,1],\"rotation\":{\"axis\":\"x\",\"angle\":60,\"origin\":[8,8,8]}}]}");
        loader.items(root.resolve("items"), "snowlib");
        assertEquals(22.5, rotation("1.21.4", 0).get("angle").getAsDouble());
        assertEquals("y", rotation("1.21.4", 0).get("axis").getAsString());
        assertEquals(30, rotation("1.21.6", 0).get("angle").getAsDouble());
        assertEquals(45, rotation("1.21.6", 1).get("angle").getAsDouble());
        assertEquals(60, rotation("1.21.11", 1).get("angle").getAsDouble());
        assertEquals(30, rotation("1.21.11", 0).get("y").getAsDouble());
    }

    @Test
    void badFilesAreSkipped() throws IOException {
        write("items/good.png", png(16, 16, 16));
        write("items/fake.png", bytes("text"));
        write("items/broken.json", "{");
        write("items/한글.png", png(16, 16, 16));
        write("items/m.bbmodel", "{}");
        loader.items(root.resolve("items"), "snowlib");
        assertEquals(Set.of(AssetId.of("snowlib", "good")), input.items().keySet());
        assertEquals(4, report.warnings().size(), report.warnings().toString());
    }

    // ---- GUI ----
    @Test
    void guiGlyphReturnsToTitlePosition() throws IOException {
        write("gui/shop.png", png(176, 222, 170));
        loader.guis(root.resolve("gui"), "snowlib");
        PackCompiler.Output out = compile("26.4");
        Glyph glyph = out.glyphs().get(AssetId.of("snowlib", "shop"));
        assertEquals(-8, glyph.before());
        assertEquals(0, glyph.before() + (170 + 1) + glyph.after());
        JsonArray providers = json(out, "assets/minecraft/font/default.json").getAsJsonArray("providers");
        assertEquals(13, providers.get(0).getAsJsonObject().get("ascent").getAsInt());
        JsonObject advances = providers.get(1).getAsJsonObject().getAsJsonObject("advances");
        assertEquals(glyph.after(), Glyph.shift(glyph.after()).chars()
                .map(c -> advances.get(Character.toString(c)).getAsInt()).sum());
        assertEquals("", Glyph.shift(0));
        assertFalse(glyph.text().contains("\uE000") || glyph.text().contains("\uE001"));
    }

    @Test
    void smallGuiIsPaddedAndLargeIsRejected() throws IOException {
        write("gui/icon.png", png(8, 4, 8));
        write("gui/icon.yml", "x: 20\ny: 3");
        write("gui/huge.png", png(300, 10, 300));
        write("gui/empty.png", png(10, 10, 0));
        loader.guis(root.resolve("gui"), "snowlib");
        PackCompiler.Output out = compile("26.4");
        assertEquals(1, out.glyphs().size());
        assertEquals(12, out.glyphs().values().iterator().next().before());
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(out.files().get("assets/snowlib/textures/font/gui/icon.png")));
        assertEquals(10, image.getHeight());
        assertEquals(2, report.warnings().size());
    }

    // ---- 팩 전체 ----
    @Test
    void metadataMatchesFormat() throws IOException {
        input.addRaw("assets/a/x.txt", bytes("x"));
        assertEquals(34, json(compile("1.21.1"), "pack.mcmeta").getAsJsonObject("pack").get("pack_format").getAsInt());
        assertEquals(64, PackTarget.of(MinecraftVersion.parse("1.21.8")).major());
        JsonObject pack = json(compile("26.3"), "pack.mcmeta").getAsJsonObject("pack");
        assertNull(pack.get("pack_format"));
        assertEquals("[97,1]", pack.get("min_format").toString());
        assertThrows(IllegalArgumentException.class, () -> PackTarget.of(MinecraftVersion.parse("1.20.6")));
        MinecraftVersion next = MinecraftVersion.parse("27.1");
        assertEquals(new PackTarget(next, 120, 2), PackTarget.fromVersionJson(next, new StringReader("{\"pack_version\":{\"resource_major\":120,\"resource_minor\":2}}")));
        assertEquals(46, PackTarget.fromVersionJson(next, new StringReader("{\"pack_version\":{\"resource\":46}}")).major());
    }

    @Test
    void rawFontIsMergedAndOtherFilesWin() throws IOException {
        write("items/a.png", png(16, 16, 16));
        write("gui/g.png", png(16, 16, 16));
        write("raw/assets/minecraft/font/default.json", "{\"providers\":[{\"type\":\"reference\",\"id\":\"my:font\"}]}");
        write("raw/assets/snowlib/models/item/a.json", "{\"mine\":true}");
        write("raw/pack.mcmeta", "{}");
        loader.items(root.resolve("items"), "snowlib");
        loader.guis(root.resolve("gui"), "snowlib");
        loader.raw(root.resolve("raw"));
        PackCompiler.Output out = compile("26.4");
        assertEquals(3, json(out, "assets/minecraft/font/default.json").getAsJsonArray("providers").size());
        assertTrue(json(out, "assets/snowlib/models/item/a.json").has("mine"));
        assertTrue(json(out, "pack.mcmeta").has("pack"));
    }

    @Test
    void numbersStayFixedAndZipIsStable() throws IOException {
        AssetId b = AssetId.of("snowlib", "b");
        int number = ids.item(b);
        int glyph = ids.glyph(b);
        ids.save();
        IdLock again = IdLock.load(root.resolve("ids.yml"));
        assertTrue(again.item(AssetId.of("snowlib", "a")) > number);
        assertEquals(number, again.item(b));
        assertEquals(glyph, again.glyph(b));
        Files.writeString(root.resolve("ids.yml"), "items: [");
        assertThrows(IOException.class, () -> IdLock.load(root.resolve("ids.yml")));

        write("items/a.png", png(16, 16, 16));
        loader.items(root.resolve("items"), "snowlib");
        assertArrayEquals(PackZip.zip(compile("26.4").files()), PackZip.zip(compile("26.4").files()));
    }

    @Test
    void idsCannotEscapeTheirFolder() {
        assertEquals("my_plugin:sword/big_one", AssetId.of("My Plugin", "Sword\\Big One").toString());
        for (String bad : List.of("../x", "a/../b", "/a", "a//b", "a/", "", ".")) {
            assertThrows(IllegalArgumentException.class, () -> AssetId.of("a", bad), bad);
        }
    }

    // ---- 도우미 ----
    private PackCompiler.Output compile(String version) {
        return new PackCompiler(input, ids, "test", name -> true).compile(PackTarget.of(MinecraftVersion.parse(version)));
    }

    private JsonObject rotation(String version, int index) {
        return json(compile(version), "assets/snowlib/models/item/r.json").getAsJsonArray("elements")
                .get(index).getAsJsonObject().getAsJsonObject("rotation");
    }

    private static JsonObject json(PackCompiler.Output out, String path) {
        return JsonParser.parseString(new String(out.files().get(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private void write(String path, String text) throws IOException { write(path, bytes(text)); }

    private void write(String path, byte[] data) throws IOException {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, data);
    }

    private static byte[] bytes(String text) { return text.getBytes(StandardCharsets.UTF_8); }

    /** 왼쪽 visible개 열만 불투명한 이미지 */
    private static byte[] png(int width, int height, int visible) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < visible; x++) {
            for (int y = 0; y < height; y++) image.setRGB(x, y, 0xFFFF0000);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
