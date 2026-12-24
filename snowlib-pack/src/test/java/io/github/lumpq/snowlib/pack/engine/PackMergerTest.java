package io.github.lumpq.snowlib.pack.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lumpq.snowlib.MinecraftVersion;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackMergerTest {
    private static final String PAPER = "assets/minecraft/items/paper.json";
    @TempDir Path root;
    private final PackReport report = new PackReport();
    private final PackMerger merger = new PackMerger(report);

    @Test
    void higherLayerWinsAndIsReported() {
        var out = merger.merge(List.of(layer("a", "assets/x/t.png", "1", "assets/x/same.png", "s"),
                layer("b", "assets/x/t.png", "2", "assets/x/same.png", "s", "assets/x/only.png", "3")));
        assertEquals("1", text(out.get("assets/x/t.png")));
        assertEquals("3", text(out.get("assets/x/only.png")));
        assertEquals(List.of("assets/x/t.png → a 사용 (제외: b)"), merger.conflicts());
    }

    @Test
    void listFilesAreCombined() {
        var out = merger.merge(List.of(
                layer("a", "assets/x/lang/ko_kr.json", "{\"k\":\"a\"}", "assets/minecraft/atlases/blocks.json", "{\"sources\":[1]}",
                        "assets/minecraft/font/default.json", "{\"providers\":[{\"type\":\"bitmap\",\"chars\":[\"\uE100\"]}]}"),
                layer("b", "assets/x/lang/ko_kr.json", "{\"k\":\"b\",\"n\":\"b\"}", "assets/minecraft/atlases/blocks.json", "{\"sources\":[1,2]}",
                        "assets/minecraft/font/default.json", "{\"providers\":[{\"type\":\"bitmap\",\"file\":\"z\",\"chars\":[\"\uE100A\"]}]}")));
        assertEquals("{\"k\":\"a\",\"n\":\"b\"}", text(out.get("assets/x/lang/ko_kr.json")));
        assertEquals("{\"sources\":[1,2]}", text(out.get("assets/minecraft/atlases/blocks.json")));
        assertEquals(2, json(out.get("assets/minecraft/font/default.json")).getAsJsonArray("providers").size());
        assertEquals(1, merger.conflicts().size());
        assertTrue(merger.conflicts().getFirst().contains("U+E100"));
    }

    @Test
    void customModelDataListsAreCombined() {
        String path = "assets/minecraft/models/item/paper.json";
        var out = merger.merge(List.of(
                layer("a", path, "{\"parent\":\"p\",\"overrides\":[{\"predicate\":{\"custom_model_data\":5},\"model\":\"a5\"}]}"),
                layer("b", path, "{\"parent\":\"p\",\"overrides\":[{\"predicate\":{\"custom_model_data\":1},\"model\":\"b1\"},"
                        + "{\"predicate\":{\"custom_model_data\":5},\"model\":\"b5\"},{\"predicate\":{\"custom_model_data\":9},\"model\":\"b9\"}]}")));
        JsonArray list = json(out.get(path)).getAsJsonArray("overrides");
        assertEquals(List.of("b1", "a5", "b9"), list.asList().stream().map(e -> e.getAsJsonObject().get("model").getAsString()).toList());
        assertEquals(1, merger.conflicts().size());
    }

    @Test
    void itemDefinitionsAreCombinedOnlyWhenCompatible() {
        String range = "{\"model\":{\"type\":\"%s\",\"property\":\"%s\",\"entries\":[{\"threshold\":%s,\"model\":\"%s\"}]}}";
        var out = merger.merge(List.of(layer("a", PAPER, range.formatted("minecraft:range_dispatch", "custom_model_data", "1.0", "a")),
                layer("b", PAPER, range.formatted("range_dispatch", "minecraft:custom_model_data", "2", "b"))));
        assertEquals(2, json(out.get(PAPER)).getAsJsonObject("model").getAsJsonArray("entries").size());
        assertTrue(merger.conflicts().isEmpty());

        merger.merge(List.of(layer("a", PAPER, range.formatted("range_dispatch", "custom_model_data", "1", "a")),
                layer("b", PAPER, range.formatted("range_dispatch", "custom_model_data", "1.0", "b"))));
        assertEquals(1, merger.conflicts().size());

        var other = merger.merge(List.of(layer("a", PAPER, "{\"model\":{\"type\":\"model\",\"model\":\"a\"}}"),
                layer("b", PAPER, range.formatted("range_dispatch", "damage", "1", "b"))));
        assertEquals("a", json(other.get(PAPER)).getAsJsonObject("model").get("model").getAsString());
        assertEquals(2, merger.conflicts().size());
    }

    @Test
    void brokenJsonFallsBackToTheOtherPack() {
        var out = merger.merge(List.of(layer("a", "assets/x/sounds.json", "{"), layer("b", "assets/x/sounds.json", "{\"s\":{}}")));
        assertEquals("{\"s\":{}}", text(out.get("assets/x/sounds.json")));
        assertEquals(1, report.warnings().size());
    }

    @Test
    void priorityOrder() {
        List<String> names = List.of("snowlib", "folder:b.zip", "folder:A.zip", "plugin:One", "plugin:Two");
        assertEquals(List.of("folder:b.zip", "snowlib", "plugin:Two", "folder:A.zip", "plugin:One"),
                PackMerger.order(names, List.of("folder:B.zip", "snowlib", "plugin:two", "folder:*"), report));
        assertTrue(report.warnings().isEmpty());
        PackMerger.order(names, List.of("folder:typo.zip"), report);
        assertEquals(1, report.warnings().size());
    }

    @Test
    void wrappedZipOverlaysAndUnsafeNames() throws IOException {
        Path zip = root.resolve("p.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (var file : Map.of(
                    "Combat/pack.mcmeta", "{\"pack\":{\"pack_format\":34,\"supported_formats\":[34,46],\"min_format\":34,\"max_format\":[97,0]},"
                            + "\"overlays\":{\"entries\":[{\"formats\":{\"min_inclusive\":46,\"max_inclusive\":60},\"directory\":\"new\"},"
                            + "{\"min_format\":[88,0],\"max_format\":97,\"directory\":\"later\"}]},\"language\":{\"xx\":{\"name\":\"X\"}}}",
                    "Combat/assets/x/a.txt", "base", "Combat/new/assets/x/a.txt", "new", "Combat/later/assets/x/a.txt", "later",
                    "Combat/assets/../../evil.txt", "evil", "Combat/assets/x/Upper.png", "u", "Combat/README.txt", "r").entrySet()) {
                out.putNextEntry(new ZipEntry(file.getKey()));
                out.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        ExternalPack pack = ExternalPack.read("folder:p.zip", zip, report);
        assertEquals(1, report.warnings().size());
        assertEquals("base", text(layer(pack, "1.21.1").files().get("assets/x/a.txt")));
        assertEquals("new", text(layer(pack, "1.21.4").files().get("assets/x/a.txt")));
        assertEquals("later", text(layer(pack, "26.2").files().get("assets/x/a.txt")));
        assertEquals(1, report.warnings().size(), "지원 범위 안에서는 경고 없음");
        assertEquals("later", text(layer(pack, "26.3").files().get("assets/x/a.txt")));
        assertEquals(2, report.warnings().size(), "97.1은 97.0까지인 팩의 범위 밖");
        assertEquals(1, layer(pack, "1.21.1").files().size());
        assertTrue(Objects.requireNonNull(pack.languages()).has("xx"));
    }

    @Test
    void folderPackWithoutMetadataAndBadZip() throws IOException {
        Files.createDirectories(root.resolve("f/assets/x"));
        Files.writeString(root.resolve("f/assets/x/a.txt"), "a");
        ExternalPack pack = ExternalPack.read("folder:f", root.resolve("f"), report);
        assertEquals(1, layer(pack, "26.4").files().size());
        assertFalse(report.warnings().isEmpty());
        Files.writeString(root.resolve("bad.zip"), "nope");
        assertThrows(IOException.class, () -> ExternalPack.read("folder:bad.zip", root.resolve("bad.zip"), report));
    }

    private PackLayer layer(ExternalPack pack, String version) {
        return pack.layer(PackTarget.of(MinecraftVersion.parse(version)), report);
    }

    private static PackLayer layer(String name, String... files) {
        TreeMap<String, byte[]> map = new TreeMap<>();
        for (int i = 0; i < files.length; i += 2) map.put(files[i], files[i + 1].getBytes(StandardCharsets.UTF_8));
        return new PackLayer(name, map);
    }

    private static String text(byte[] data) { return new String(data, StandardCharsets.UTF_8); }

    private static JsonObject json(byte[] data) { return JsonParser.parseString(text(data)).getAsJsonObject(); }
}
