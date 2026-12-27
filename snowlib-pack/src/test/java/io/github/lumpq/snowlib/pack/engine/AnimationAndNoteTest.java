package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.pack.PackResult.Kind;
import org.joml.Vector3f;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AnimationAndNoteTest {
    private static final AssetId GOLEM = AssetId.of("snowlib", "golem");
    private static final String FACE = "\"faces\":{\"north\":{\"uv\":[0,0,16,16],\"texture\":0}}";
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

    // ---- 뼈대 ----
    @Test
    void restingBonesLandWhereTheStillModelWould() throws IOException {
        MobRig rig = golem("4.10", "[]");
        assertEquals(List.of("root", "body", "arm"), rig.bones().stream().map(MobRig.Bone::name).toList());
        assertEquals(List.of(-1, 0, 1), rig.bones().stream().map(MobRig.Bone::parent).toList());
        assertNull(rig.bones().getFirst().item(), "큐브가 없는 뼈대는 엔티티를 만들지 않음");
        assertEquals("snowlib:mob/golem/2", rig.bones().get(2).item().toString());
        // 팔 끝 (10, 20, 0)픽셀 → 발 기준 블록 좌표. Display가 180도 돌려 그리므로 x 부호는 그대로 보임
        assertPoint(rig, null, 0, 2, new double[] {10, 20, 0}, 10 / 16f, 20 / 16f, 0);
        assertPoint(rig, null, 0, 1, new double[] {0, 5, 3}, 0, 5 / 16f, 3 / 16f);
        assertEquals(1, input.counts().get(Kind.MOB));
        assertNull(input.counts().get(Kind.ITEM));
    }

    @Test
    void rotationFollowsParentsAndOldFilesAreFlipped() throws IOException {
        String keys = "[{\"channel\":\"rotation\",\"time\":0,\"data_points\":[{\"x\":0,\"y\":\"90\",\"z\":0}]}]";
        MobRig old = golem("4.10", keys);
        // y축 -90도: +x(10)가 +z(10)로
        assertPoint(old, "walk", 0, 2, new double[] {10, 20, 0}, 0, 20 / 16f, 10 / 16f);
        setUp();
        MobRig fresh = golem("5.0", keys);
        assertPoint(fresh, "walk", 0, 2, new double[] {10, 20, 0}, 0, 20 / 16f, -10 / 16f);
    }

    @Test
    void interpolationAndLoops() throws IOException {
        MobRig rig = golem("5.0", "[{\"channel\":\"position\",\"time\":1,\"data_points\":[{\"x\":16,\"y\":0,\"z\":0}]},"
                + "{\"channel\":\"position\",\"time\":0,\"data_points\":[{\"x\":0,\"y\":0,\"z\":0}]},"
                + "{\"channel\":\"position\",\"time\":1.5,\"interpolation\":\"step\",\"data_points\":[{\"x\":0,\"y\":\"math.sin(1)\",\"z\":0}]}]");
        MobAnimation walk = rig.animations().get("walk");
        assertPoint(rig, "walk", 0.5, 1, new double[] {0, 0, 0}, 0.5f, 0, 0);
        assertPoint(rig, "walk", 2.5, 1, new double[] {0, 0, 0}, 0.5f, 0, 0); // 길이 2초, 반복
        assertPoint(rig, "walk", 1.9, 1, new double[] {0, 0, 0}, 0, 0, 0);
        assertFalse(walk.finished(100));
        assertTrue(new MobAnimation("a", 1, MobAnimation.Loop.ONCE, walk.tracks()).finished(1));
        assertEquals(0.5, new MobAnimation("a", 0.5, MobAnimation.Loop.HOLD, walk.tracks()).clip(9));
        assertEquals(1, report.warnings().size(), report.warnings().toString());
        double[] middle = MobAnimation.sample(List.of(key(0, 0, "catmullrom"), key(1, 1, "catmullrom"), key(2, 0, "catmullrom")), 0.5, 0);
        assertEquals(0.5625, middle[0], 1e-9);
    }

    @Test
    void scaleReachesChildrenAndLargePartsAreRestored() throws IOException {
        MobRig rig = golem("5.0", "[{\"channel\":\"scale\",\"time\":0,\"data_points\":[{\"x\":2,\"y\":2,\"z\":2}]}]");
        assertPoint(rig, "walk", 0, 2, new double[] {10, 20, 0}, 20 / 16f, 40 / 16f, 0);
        assertTrue(rig.bones().get(1).scale() > 1, "56픽셀 몸통은 줄여서 저장됨");
    }

    // ---- 노트블록 ----
    @Test
    void noteStatesAreUniqueAndCoverEverything() {
        Set<NoteState> all = new HashSet<>();
        for (int i = 0; i < NoteState.COUNT; i++) all.add(NoteState.of(i));
        assertEquals(350, all.size());
        assertThrows(IllegalArgumentException.class, () -> NoteState.of(350));
        assertEquals("minecraft:note_block[instrument=skeleton,note=23,powered=true]", NoteState.of(26).blockData());
    }

    @Test
    void customBlocksShareTheNoteBlock() throws IOException {
        write("custom-blocks/ruby.png", png());
        write("custom-blocks/ore/deep.json", "{\"textures\":{\"0\":\"skin\"}}");
        write("custom-blocks/ore/skin.png", png());
        write("custom-blocks/ore/deep.yml", "name: <red>깊은 루비\ndrop: DIAMOND\namount: 2\nrandom-rotation: true");
        loader.folder("custom-blocks", root.resolve("custom-blocks"), "snowlib");
        assertEquals(List.of(), report.warnings());
        CustomBlockAsset deep = input.customBlocks().get(AssetId.of("snowlib", "ore/deep"));
        assertEquals("diamond", deep.settings().drop());
        assertEquals(2, deep.settings().amount());
        assertNull(input.customBlocks().get(AssetId.of("snowlib", "ruby")).settings().drop());

        JsonArray parts = json("26.4", "assets/minecraft/blockstates/note_block.json").getAsJsonArray("multipart");
        assertEquals(3, parts.size());
        assertEquals(4, parts.get(0).getAsJsonObject().getAsJsonArray("apply").size());
        for (int i = 0; i < NoteState.COUNT; i++) assertEquals(1, matches(parts, NoteState.of(i)), "상태마다 모델이 정확히 하나");
        assertEquals(1, matches(parts, new NoteState("harp", 3, false)));
        assertEquals(1, matches(parts, new NoteState("future_instrument", 3, true)));

        // 클라이언트가 악기만 바꿔 그려도 같은 모양이어야 하고, 어떤 상태든 모델은 정확히 하나여야 함
        input.hideFlicker(true);
        parts = json("26.4", "assets/minecraft/blockstates/note_block.json").getAsJsonArray("multipart");
        for (int i = 0; i < NoteState.COUNT; i++) assertEquals(1, matches(parts, NoteState.of(i)));
        for (int note = 0; note < 25; note++) {
            for (boolean powered : new boolean[] {true, false}) {
                NoteState natural = new NoteState("bass", note, powered);
                assertEquals(1, matches(parts, natural));
                boolean custom = powered && note >= 23; // 새 블록 두 개가 24, 23을 사용
                assertEquals(custom ? 0 : 1, matches(lastOnly(parts), natural));
            }
        }
        assertEquals("snowlib:block/custom_block/ore/skin", json("26.4", "assets/snowlib/models/block/custom_block/ore/deep.json")
                .getAsJsonObject("textures").get("0").getAsString());
        assertTrue(compile("26.4").files().containsKey("assets/snowlib/items/custom_block/ruby.json"));
        JsonObject held = json("1.21.1", "assets/minecraft/models/item/note_block.json");
        assertEquals("minecraft:block/note_block", held.get("parent").getAsString());
        assertEquals(2, held.getAsJsonArray("overrides").size());
        assertEquals(2, input.counts().get(Kind.CUSTOM_BLOCK));
        assertNull(input.counts().get(Kind.ITEM));
    }

    /** 마지막 항목은 바닐라 노트블록 */
    private static JsonArray lastOnly(JsonArray parts) {
        JsonArray last = new JsonArray();
        last.add(parts.get(parts.size() - 1));
        return last;
    }

    /** 클라이언트가 multipart 조건을 평가하는 방식 */
    private static int matches(JsonArray parts, NoteState state) {
        int count = 0;
        for (var part : parts) {
            JsonObject when = part.getAsJsonObject().getAsJsonObject("when");
            JsonArray any = when.has("OR") ? when.getAsJsonArray("OR") : new JsonArray();
            if (!when.has("OR")) any.add(when);
            for (var condition : any) {
                boolean all = true;
                for (var entry : condition.getAsJsonObject().entrySet()) {
                    String value = switch (entry.getKey()) {
                        case "instrument" -> state.instrument();
                        case "note" -> String.valueOf(state.note());
                        default -> String.valueOf(state.powered());
                    };
                    String text = entry.getValue().getAsString();
                    boolean not = text.startsWith("!");
                    all &= List.of(text.substring(not ? 1 : 0).split("\\|")).contains(value) != not;
                }
                if (all) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }

    // ---- 히트박스 ----
    @Test
    void hitboxGroupsAreInvisibleAndFollowTheirBone() throws IOException {
        String cube = "{\"uuid\":\"%s\",\"from\":[%s],\"to\":[%s]," + FACE + "}";
        String model = "{\"meta\":{\"format_version\":\"5.0\",\"model_format\":\"free\"},\"resolution\":{\"width\":16,\"height\":16},"
                + "\"textures\":[{\"name\":\"t\",\"source\":\"data:image/png;base64," + Base64.getEncoder().encodeToString(png()) + "\"}],\"elements\":["
                + cube.formatted("a", "-4,0,-4", "4,16,4") + "," + cube.formatted("b", "-3,16,-3", "3,24,3") + "],\"outliner\":[{\"uuid\":\"g1\",\"name\":\"body\","
                + "\"origin\":[0,0,0],\"rotation\":[0,0,90],\"children\":[\"a\",{\"uuid\":\"g2\",\"name\":\"hitbox_Head\",\"origin\":[0,16,0],\"children\":[\"b\"]}]}]}";
        Files.writeString(root.resolve("golem.bbmodel"), model);
        Files.writeString(root.resolve("golem.yml"), "parts: {head: 2.5, tail: 3}");
        loader.mobs(root, "snowlib");
        MobRig rig = input.mobs().get(GOLEM); // 애니메이션이 없어도 뼈대를 나눔
        assertEquals(1, rig.bones().stream().filter(bone -> bone.item() != null).count(), "히트박스는 표시하지 않음");
        MobRig.Hitbox head = rig.hitboxes().getFirst();
        assertEquals("head", head.name());
        assertEquals(2.5, head.multiplier());
        assertEquals(6 / 16f, head.width(), 1e-4);
        assertEquals(8 / 16f, head.height(), 1e-4);
        // 몸이 z축으로 90도 누우면 위(20픽셀)에 있던 머리가 옆으로 감. Display 기준이라 x 부호가 반대
        Vector3f at = head.offset(rig.pose(null, 0));
        assertEquals(20 / 16f, Math.abs(at.x), 1e-4);
        assertEquals(0, at.y, 1e-4);
        assertEquals(1, report.warnings().size(), "없는 부위 tail만 경고: " + report.warnings());
    }

    // ---- 새 블록 설정 ----
    @Test
    void customBlockBehaviourSettings() throws IOException {
        Files.write(root.resolve("ore.png"), png());
        Files.writeString(root.resolve("ore.yml"), "drop: SnowLib:Ruby\nhardness: 3\ntool: [pickaxe, minecraft:shears]\ntool-tier: iron\nlight: 7\n"
                + "actions:\n  right-click: message hi\n  break: [a, b]");
        Files.write(root.resolve("plain.png"), png());
        Files.writeString(root.resolve("plain.yml"), "drop: minecraft:diamond");
        Files.write(root.resolve("bad.png"), png());
        Files.writeString(root.resolve("bad.yml"), "light: 16");
        Files.write(root.resolve("typo.png"), png());
        Files.writeString(root.resolve("typo.yml"), "actions: {rightclick: [a]}");
        loader.customBlocks(root, "snowlib");
        CustomBlockAsset.Settings ore = input.customBlocks().get(AssetId.of("snowlib", "ore")).settings();
        assertEquals("snowlib:ruby", ore.drop());
        assertEquals(3, ore.hardness());
        assertEquals(List.of("pickaxe", "shears"), ore.tools());
        assertTrue(ore.requireTool(), "등급을 적으면 도구가 필요함");
        assertEquals(List.of("message hi"), ore.actions().get("right-click"));
        assertEquals(List.of("a", "b"), ore.actions().get("break"));
        CustomBlockAsset.Settings plain = input.customBlocks().get(AssetId.of("snowlib", "plain")).settings();
        assertEquals("diamond", plain.drop());
        assertNull(plain.hardness());
        assertFalse(plain.requireTool());
        assertEquals(2, input.customBlocks().size());
        assertEquals(2, report.warnings().size(), report.warnings().toString());
    }

    // ---- 도우미 ----
    /** body(원점) 아래에 arm(0, 20, 0)이 달린 모델. walk는 body를 움직임 */
    private MobRig golem(String version, String keyframes) throws IOException {
        String text = "{\"meta\":{\"model_format\":\"free\",\"format_version\":\"" + version + "\"},\"resolution\":{\"width\":16,\"height\":16},"
                + "\"textures\":[{\"name\":\"t\",\"source\":\"data:image/png;base64," + Base64.getEncoder().encodeToString(png()) + "\"}],"
                + "\"elements\":[{\"uuid\":\"b\",\"from\":[-4,0,-4],\"to\":[4,56,4]," + FACE + "},{\"uuid\":\"a\",\"from\":[4,18,-1],\"to\":[10,22,1]," + FACE + "}],"
                + "\"outliner\":[{\"uuid\":\"body\",\"name\":\"body\",\"origin\":[0,0,0],\"children\":[\"b\",{\"uuid\":\"arm\",\"name\":\"arm\",\"origin\":[0,20,0],\"children\":[\"a\"]}]}],"
                + "\"animations\":[{\"name\":\"animation.golem.Walk\",\"loop\":\"loop\",\"length\":2,\"animators\":{\"body\":{\"keyframes\":" + keyframes + "},\"gone\":{}}}]}";
        write("mobs/golem.bbmodel", text);
        loader.folder("mobs", root.resolve("mobs"), "snowlib");
        return input.mobs().get(GOLEM);
    }

    /**
     * 원본 좌표의 한 점이 화면에서 어디에 그려지는지 계산함: 모델 좌표 → 180도 회전 → Pose.
     * 기대값은 몹이 남쪽(+z)을 볼 때 모델의 북쪽 면이 앞이 되도록 180도 돌린 좌표에서 부호를 되돌린 것.
     */
    private static void assertPoint(MobRig rig, String animation, double time, int bone, double[] source, float x, float y, float z) {
        MobRig.Bone part = rig.bones().get(bone);
        MobRig.Pose pose = rig.pose(animation == null ? null : rig.animations().get(animation), time).get(bone);
        float scale = (float) (1 / part.scale() / 16);
        Vector3f point = new Vector3f((float) (source[0] + 8 - part.pivot()[0]) * scale, (float) (source[1] - part.pivot()[1]) * scale,
                (float) (source[2] + 8 - part.pivot()[2]) * scale);
        point.set(-point.x, point.y, -point.z).mul(pose.scale()).rotate(pose.rotation()).add(pose.translation());
        assertEquals(x, -point.x, 1e-4, "x");
        assertEquals(y, point.y, 1e-4, "y");
        assertEquals(z, -point.z, 1e-4, "z");
    }

    private static MobAnimation.Key key(double time, double value, String interpolation) {
        return new MobAnimation.Key(time, new double[] {value, 0, 0}, new double[] {value, 0, 0}, interpolation);
    }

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

    private static byte[] png() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "png", out);
        return out.toByteArray();
    }
}
