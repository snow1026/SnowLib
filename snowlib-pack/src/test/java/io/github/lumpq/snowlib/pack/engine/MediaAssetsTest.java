package io.github.lumpq.snowlib.pack.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.pack.PackResult.Kind;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@SuppressWarnings("SameParameterValue")
class MediaAssetsTest {
    @TempDir Path root;
    private PackReport report;
    private PackInput input;
    private AssetLoader loader;

    @BeforeEach
    void setUp() {
        report = new PackReport();
        input = new PackInput(report);
        loader = new AssetLoader(input);
    }

    @Test
    void sounds() throws IOException {
        write("sounds/boss/roar.ogg", ogg(1));
        write("sounds/boss/roar.yml", "subtitle: 포효\nvolume: 0.5\nalternatives: [boss/roar2, none]\nreplaces: minecraft:entity.zombie.ambient");
        write("sounds/boss/roar2.ogg", ogg(2));
        write("sounds/music.ogg", ogg(2));
        write("sounds/music.yml", "stream: true");
        write("sounds/fake.ogg", "OggS OpusHead");
        write("sounds/a.mp3", "x");
        load("sounds");
        JsonObject own = json("26.4", "assets/snowlib/sounds.json");
        JsonObject roar = own.getAsJsonObject("boss.roar");
        assertEquals("snowlib:boss/roar", roar.getAsJsonArray("sounds").get(0).getAsJsonObject().get("name").getAsString());
        assertEquals(2, roar.getAsJsonArray("sounds").size());
        assertEquals("포효", roar.get("subtitle").getAsString());
        assertTrue(own.getAsJsonObject("music").getAsJsonArray("sounds").get(0).getAsJsonObject().get("stream").getAsBoolean());
        assertTrue(json("26.4", "assets/minecraft/sounds.json").getAsJsonObject("entity.zombie.ambient").get("replace").getAsBoolean());
        assertTrue(compile("26.4").files().containsKey("assets/snowlib/sounds/boss/roar.ogg"));
        assertEquals(4, report.warnings().size(), report.warnings().toString()); // fake, mp3, 스테레오, none
    }

    @Test
    void languagesAreFlattenedAndCombined() throws IOException {
        write("lang/ko_kr.yml", "item:\n  ruby: 루비\nmenu.title: 메뉴");
        write("lang/en_us.json", "{\"item.ruby\":\"Ruby\"}");
        write("lang/korean.yml", "a: b");
        load("lang");
        loader.language("snowlib", "KO_KR", Map.of("item.ruby", "x", "extra", "추가"));
        JsonObject korean = json("26.4", "assets/snowlib/lang/ko_kr.json");
        assertEquals("루비", korean.get("item.ruby").getAsString());
        assertEquals("추가", korean.get("extra").getAsString());
        assertEquals(3, korean.size());
        assertEquals(1, report.warnings().size());
        assertEquals(2, input.counts().get(Kind.LANGUAGE));
    }

    @Test
    void iconsAndFonts() throws IOException {
        write("gui/coin.png", png());
        write("font/coin.png", png());
        write("font/big.png", png());
        write("font/big.yml", "height: 20\nascent: 14");
        write("font/bad.png", png());
        write("font/bad.yml", "height: 5\nascent: 9");
        write("font/title.ttf", new byte[] {0, 1, 0, 0, 9});
        write("font/title.yml", "size: 14");
        write("font/fake.otf", "nope");
        load("gui");
        load("font");
        PackCompiler.Output out = compile("26.4");
        AssetId coin = AssetId.of("snowlib", "coin");
        assertNotEquals(out.glyphs().get(coin).codePoint(), out.icons().get(coin), "같은 이름의 GUI와 번호가 달라야 함");
        assertEquals(2, out.icons().size());
        JsonArray providers = json("26.4", "assets/minecraft/font/default.json").getAsJsonArray("providers");
        assertEquals(4, providers.size()); // GUI, 글리프 2개, 간격
        assertEquals(20, providers.get(1).getAsJsonObject().get("height").getAsInt());
        assertEquals(8, providers.get(2).getAsJsonObject().get("ascent").getAsInt());
        JsonArray title = json("26.4", "assets/snowlib/font/title.json").getAsJsonArray("providers");
        assertEquals("snowlib:title.ttf", title.get(0).getAsJsonObject().get("file").getAsString());
        assertEquals(14, title.get(0).getAsJsonObject().get("size").getAsInt());
        assertEquals("reference", title.get(1).getAsJsonObject().get("type").getAsString());
        assertEquals(2, report.warnings().size(), report.warnings().toString());
    }

    @Test
    void iconsAloneStillGetSpacing() throws IOException {
        write("font/coin.png", png());
        load("font");
        assertEquals(2, json("26.4", "assets/minecraft/font/default.json").getAsJsonArray("providers").size());
    }

    @Test
    void particlesAndVanilla() throws IOException {
        for (int i : new int[] {0, 2, 10}) write("particles/flame/" + i + ".png", png());
        write("particles/lava.png", png());
        write("vanilla/environment/sun.png", png());
        write("vanilla/colormap/grass.png", png());
        load("particles");
        load("vanilla");
        var files = compile("26.4").files();
        assertEquals("[\"snowlib:flame/0\",\"snowlib:flame/1\",\"snowlib:flame/2\"]",
                json("26.4", "assets/minecraft/particles/flame.json").get("textures").toString());
        assertTrue(files.containsKey("assets/snowlib/textures/particle/flame/2.png"));
        assertTrue(files.containsKey("assets/minecraft/textures/particle/lava.png"));
        assertTrue(files.containsKey("assets/minecraft/textures/environment/sun.png"));
        assertEquals(3, input.counts().get(Kind.VANILLA));
        assertEquals(List.of(), report.warnings());
    }

    @Test
    void shadersAreChosenByVersion() throws IOException {
        write("shaders/constants.yml", "RED: 0.5");
        write("shaders/1.21.6-1.21.8/core/text.fsh", "color = ${RED}; // ${RED}");
        write("shaders/26.1+/post_effect/creeper.json", "{}");
        write("shaders/26.1+/core/bad.fsh", "${MISSING}");
        write("shaders/latest/core/x.fsh", "x");
        write("shaders/26.1+/core/x.exe", "x");
        load("shaders");
        assertEquals(3, report.warnings().size(), report.warnings().toString());
        assertEquals("color = 0.5; // 0.5", new String(compile("1.21.7").files().get("assets/minecraft/shaders/core/text.fsh"), StandardCharsets.UTF_8));
        assertFalse(compile("1.21.7").files().containsKey("assets/minecraft/post_effect/creeper.json"));
        assertTrue(compile("26.4").files().containsKey("assets/minecraft/post_effect/creeper.json"));
        assertEquals(3, report.warnings().size());
        compile("1.21.9");
        assertEquals(4, report.warnings().size());
        assertTrue(report.warnings().getLast().contains("1.21.6-1.21.8"));
        assertThrows(IllegalArgumentException.class, () -> ShaderAsset.Versions.parse("1.21.8-1.21.6"));
        assertThrows(IllegalArgumentException.class, () -> ShaderSource.path("core/../../x.fsh"));
    }

    // ---- 도우미 ----
    private void load(String kind) throws IOException { loader.folder(kind, root.resolve(kind), "snowlib"); }

    private PackCompiler.Output compile(String version) throws IOException {
        return new PackCompiler(input, IdLock.load(root.resolve("ids.yml")), "test", name -> true).compile(PackTarget.of(MinecraftVersion.parse(version)));
    }

    private JsonObject json(String version, String path) throws IOException {
        return JsonParser.parseString(new String(compile(version).files().get(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private void write(String path, String text) throws IOException { write(path, text.getBytes(StandardCharsets.UTF_8)); }

    private void write(String path, byte[] data) throws IOException {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, data);
    }

    private static byte[] ogg(int channels) {
        byte[] data = new byte[64];
        System.arraycopy("OggS".getBytes(StandardCharsets.US_ASCII), 0, data, 0, 4);
        data[28] = 1;
        System.arraycopy("vorbis".getBytes(StandardCharsets.US_ASCII), 0, data, 29, 6);
        data[39] = (byte) channels;
        return data;
    }

    private static byte[] png() throws IOException {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(15, 15, -1);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
