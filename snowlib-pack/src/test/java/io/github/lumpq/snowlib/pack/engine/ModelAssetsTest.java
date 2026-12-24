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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class ModelAssetsTest {
    private static final String FACE = "\"faces\":{\"north\":{\"uv\":[0,0,32,16],\"texture\":0},\"south\":{\"uv\":[0,0,1,1],\"texture\":null}}";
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

    // ---- bbmodel ----
    @Test
    void javaBbmodelKeepsCoordinatesAndScalesUv() throws IOException {
        write("items/a.bbmodel", bb("java_block", "{\"uuid\":\"c\",\"from\":[1,2,3],\"to\":[4,5,6],\"origin\":[8,8,8],\"rotation\":[0,22.5,0],\"inflate\":0.5," + FACE + "}",
                "[\"c\"]", 64, 32, 64, 32));
        loader.items(root.resolve("items"), "snowlib");
        assertEquals(java.util.List.of(), report.warnings());
        JsonObject model = json("26.4", "assets/snowlib/models/item/a.json");
        JsonObject cube = model.getAsJsonArray("elements").get(0).getAsJsonObject();
        assertEquals("[0.5,1.5,2.5]", cube.get("from").toString());
        assertEquals("y", cube.getAsJsonObject("rotation").get("axis").getAsString());
        assertEquals(22.5, cube.getAsJsonObject("rotation").get("angle").getAsDouble());
        assertEquals("[0.0,0.0,8.0,8.0]", cube.getAsJsonObject("faces").getAsJsonObject("north").get("uv").toString());
        assertFalse(cube.getAsJsonObject("faces").has("south"), "텍스처가 없는 면은 제외");
        assertEquals("snowlib:item/a_bb0", model.getAsJsonObject("textures").get("0").getAsString());
        assertTrue(compile("26.4").files().containsKey("assets/snowlib/textures/item/a_bb0.png"));
        assertTrue(compile("26.4").files().containsKey("assets/snowlib/items/a.json"));
    }

    @Test
    void groupRotationMovesCubes() throws IOException {
        // 원점 기준 z축 90도: (4,0,0) 주변의 큐브가 (0,4,0) 주변으로 감
        String cube = "{\"uuid\":\"c\",\"from\":[3,-1,-1],\"to\":[5,1,1],\"origin\":[4,0,0]," + FACE + "}";
        String inline = "[{\"uuid\":\"g\",\"origin\":[0,0,0],\"rotation\":[0,0,90],\"children\":[\"c\"]}]";
        write("items/old.bbmodel", bb("free", cube, inline, 16, 16, 16, 16));
        write("items/new.bbmodel", bb("free", cube, "[{\"uuid\":\"g\",\"children\":[\"c\"]}]", 16, 16, 16, 16)
                .replaceFirst("\\{", "{\"groups\":[{\"uuid\":\"g\",\"origin\":[0,0,0],\"rotation\":[0,0,90]}],"));
        loader.items(root.resolve("items"), "snowlib");
        for (String name : new String[] {"old", "new"}) {
            JsonObject result = json("26.4", "assets/snowlib/models/item/" + name + ".json").getAsJsonArray("elements").get(0).getAsJsonObject();
            assertEquals("[7.0,3.0,7.0]", result.get("from").toString());
            assertEquals("[9.0,5.0,9.0]", result.get("to").toString());
            assertEquals("[8.0,4.0,8.0]", result.getAsJsonObject("rotation").get("origin").toString());
            assertEquals(90, result.getAsJsonObject("rotation").get("angle").getAsDouble());
        }
    }

    @Test
    void combinedRotationsSurviveTheRoundTrip() throws IOException {
        String cube = "{\"uuid\":\"c\",\"from\":[0,0,0],\"to\":[2,2,2],\"origin\":[1,1,1],\"rotation\":[10,20,30]," + FACE + "}";
        write("items/m.bbmodel", bb("java_block", cube, "[\"c\"]", 16, 16, 16, 16));
        loader.items(root.resolve("items"), "snowlib");
        JsonObject rotation = json("1.21.11", "assets/snowlib/models/item/m.json").getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("rotation");
        assertEquals(10, rotation.get("x").getAsDouble());
        assertEquals(20, rotation.get("y").getAsDouble());
        assertEquals(30, rotation.get("z").getAsDouble());
        JsonObject old = json("1.21.4", "assets/snowlib/models/item/m.json").getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("rotation");
        assertEquals("z", old.get("axis").getAsString());
        assertFalse(report.warnings().isEmpty());
    }

    @Test
    void animatedTextureAndHiddenParts() throws IOException {
        String cubes = "{\"uuid\":\"c\",\"from\":[0,0,0],\"to\":[2,2,2]," + FACE + "},{\"uuid\":\"h\",\"from\":[0,0,0],\"to\":[2,2,2]," + FACE + "},"
                + "{\"uuid\":\"l\",\"type\":\"locator\"}";
        write("items/a.bbmodel", bb("java_block", cubes, "[\"c\",{\"uuid\":\"g\",\"export\":false,\"children\":[\"h\"]}]", 16, 64, 16, 16));
        loader.items(root.resolve("items"), "snowlib");
        assertEquals(1, json("26.4", "assets/snowlib/models/item/a.json").getAsJsonArray("elements").size());
        assertEquals(16, json("26.4", "assets/snowlib/textures/item/a_bb0.png.mcmeta").getAsJsonObject("animation").get("height").getAsInt());
    }

    @Test
    void meshAndMissingTextureAreReported() throws IOException {
        write("items/mesh.bbmodel", bb("free", "{\"uuid\":\"c\",\"type\":\"mesh\",\"name\":\"ball\"}", "[]", 16, 16, 16, 16));
        write("items/lost.bbmodel", "{\"textures\":[{\"name\":\"gone.png\"}],\"elements\":[{\"from\":[0,0,0],\"to\":[1,1,1]," + FACE + "}]}");
        write("items/near.bbmodel", "{\"textures\":[{\"name\":\"near_tex.png\"}],\"elements\":[{\"from\":[0,0,0],\"to\":[1,1,1]," + FACE + "}]}");
        write("items/near_tex.png", png(16, 16));
        loader.items(root.resolve("items"), "snowlib");
        assertEquals(2, report.warnings().size(), report.warnings().toString());
        assertTrue(report.warnings().get(1).contains("ball"));
        assertTrue(input.items().containsKey(AssetId.of("snowlib", "near")));
    }

    // ---- 블록 ----
    @Test
    void blocks() throws IOException {
        write("blocks/stone.png", png(16, 16));
        write("blocks/ruby.png", png(16, 16));
        write("blocks/ruby.yml", "blocks: [dirt, minecraft:sand]\nalternatives: [chair, none]\nrandom-rotation: true");
        write("blocks/chair.json", "{\"textures\":{\"0\":\"block/wood\",\"1\":\"block/oak_planks\"}}");
        write("blocks/wood.png", png(16, 16));
        write("blocks/chair.yml", "blocks: furnace\nstates: {\"facing=north\": 0, \"facing=east\": 90, \"facing=up\": [270, 0]}");
        loader.blocks(root.resolve("blocks"), "snowlib");
        var files = compile("26.4").files();
        assertTrue(files.containsKey("assets/minecraft/textures/block/stone.png"));
        assertFalse(files.containsKey("assets/minecraft/blockstates/stone.json"));
        assertEquals(1, input.counts().get(io.github.lumpq.snowlib.pack.PackResult.Kind.VANILLA));
        JsonArray dirt = json("26.4", "assets/minecraft/blockstates/dirt.json").getAsJsonObject("variants").getAsJsonArray("");
        assertEquals(8, dirt.size());
        assertArrayEquals(files.get("assets/minecraft/blockstates/dirt.json"), files.get("assets/minecraft/blockstates/sand.json"));
        assertEquals("minecraft:block/cube_all", json("26.4", "assets/snowlib/models/block/ruby.json").get("parent").getAsString());
        JsonObject states = json("26.4", "assets/minecraft/blockstates/furnace.json").getAsJsonObject("variants");
        assertEquals(90, states.getAsJsonArray("facing=east").get(0).getAsJsonObject().get("y").getAsInt());
        assertEquals(270, states.getAsJsonArray("facing=up").get(0).getAsJsonObject().get("x").getAsInt());
        JsonObject textures = json("26.4", "assets/snowlib/models/block/chair.json").getAsJsonObject("textures");
        assertEquals("snowlib:block/wood", textures.get("0").getAsString());
        assertEquals("block/oak_planks", textures.get("1").getAsString());
        assertEquals(1, report.warnings().size(), report.warnings().toString());
    }

    // ---- 갑옷 ----
    @Test
    void armorPerVersion() throws IOException {
        write("armor/ruby_layer_1.png", png(64, 32));
        write("armor/ruby_layer_2.png", png(64, 32));
        write("armor/ruby_wings.png", png(64, 32));
        write("armor/wrong.png", png(64, 32));
        loader.armor(root.resolve("armor"), "snowlib");
        assertEquals(1, report.warnings().size());
        JsonObject layers = json("26.4", "assets/snowlib/equipment/ruby.json").getAsJsonObject("layers");
        assertEquals("snowlib:ruby", layers.getAsJsonArray("humanoid").get(0).getAsJsonObject().get("texture").getAsString());
        assertFalse(layers.has("wings"), "흉갑에 날개가 그려지지 않아야 함");
        JsonObject wings = json("26.4", "assets/snowlib/equipment/ruby_wings.json").getAsJsonObject("layers");
        assertEquals(1, wings.size());
        assertEquals("snowlib:ruby", wings.getAsJsonArray("wings").get(0).getAsJsonObject().get("texture").getAsString());
        assertTrue(compile("26.4").files().containsKey("assets/snowlib/textures/entity/equipment/humanoid_leggings/ruby.png"));
        assertTrue(compile("1.21.3").files().containsKey("assets/snowlib/models/equipment/ruby.json"));
        assertFalse(compile("1.21.1").files().keySet().stream().anyMatch(path -> path.contains("equipment")));
        assertEquals(2, report.warnings().size());
    }

    // ---- 몹 ----
    @Test
    void mobsAreShrunkAndVanillaIsReplaced() throws IOException {
        write("mobs/golem.bbmodel", bb("free", "{\"uuid\":\"c\",\"from\":[-8,0,-8],\"to\":[8,56,8]," + FACE + "}", "[\"c\"]", 16, 16, 16, 16));
        write("mobs/small.json", "{\"textures\":{\"0\":\"skin\"},\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16]}]}");
        write("mobs/skin.png", png(16, 16));
        write("mobs/zombie/zombie.png", png(64, 64));
        loader.mobs(root.resolve("mobs"), "snowlib");
        assertEquals(java.util.List.of(), report.warnings());
        assertEquals(2.0, input.mobs().get(AssetId.of("snowlib", "golem")).bones().getFirst().scale());
        assertEquals(1.0, input.mobs().get(AssetId.of("snowlib", "small")).bones().getFirst().scale());
        JsonObject cube = json("26.4", "assets/snowlib/models/item/mob/golem.json").getAsJsonArray("elements").get(0).getAsJsonObject();
        assertEquals("[4.0,4.0,4.0]", cube.get("from").toString());
        assertEquals("[12.0,32.0,12.0]", cube.get("to").toString());
        var files = compile("26.4").files();
        assertTrue(files.containsKey("assets/snowlib/items/mob/golem.json"));
        assertTrue(files.containsKey("assets/snowlib/textures/item/mob/skin.png"));
        assertTrue(files.containsKey("assets/minecraft/textures/entity/zombie/zombie.png"));
        assertFalse(files.containsKey("assets/minecraft/textures/entity/skin.png"));
    }

    // ---- 도우미 ----
    private PackCompiler.Output compile(String version) throws IOException {
        return new PackCompiler(input, IdLock.load(root.resolve("ids.yml")), "test", name -> true).compile(PackTarget.of(MinecraftVersion.parse(version)));
    }

    private JsonObject json(String version, String path) throws IOException {
        return JsonParser.parseString(new String(compile(version).files().get(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static String bb(String format, String elements, String outliner, int width, int height, int uvWidth, int uvHeight) throws IOException {
        return "{\"meta\":{\"model_format\":\"" + format + "\"},\"resolution\":{\"width\":" + uvWidth + ",\"height\":" + uvHeight + "},"
                + "\"elements\":[" + elements + "],\"outliner\":" + outliner + ",\"textures\":[{\"name\":\"t\",\"source\":\"data:image/png;base64,"
                + Base64.getEncoder().encodeToString(png(width, height)) + "\"}]}";
    }

    private void write(String path, String text) throws IOException { write(path, text.getBytes(StandardCharsets.UTF_8)); }

    private void write(String path, byte[] data) throws IOException {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, data);
    }

    private static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", out);
        return out.toByteArray();
    }
}
