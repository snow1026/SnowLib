package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Predicate;

/** 공통 정의를 한 버전의 리소스팩 파일로 바꿈 */
public final class PackCompiler {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String DEFAULT_FONT = "assets/minecraft/font/default.json";
    private static final int MAX_GLYPH = 256;
    // 제목 글자는 창 모서리에서 (8, 6) 위치에 그려지고 기준선은 그 7픽셀 아래
    private static final int TITLE_X = 8;
    private static final int TITLE_BASELINE = 13;
    // 상태에 따라 모델이 바뀌어 단순한 바닐라 모델로 다시 쓸 수 없는 재료
    private static final Set<String> COMPLEX = Set.of("bow", "crossbow", "shield", "trident", "clock", "compass",
            "recovery_compass", "fishing_rod", "elytra", "brush", "goat_horn", "bundle", "spyglass", "mace", "light",
            "potion", "splash_potion", "lingering_potion", "tipped_arrow", "firework_star", "filled_map", "wolf_armor",
            "carrot_on_a_stick", "warped_fungus_on_a_stick", "enchanted_golden_apple", "debug_stick");

    private final PackInput input;
    private final IdLock ids;
    private final String description;
    private final Predicate<String> plainItem;

    /**
     * 결과 파일과 GUI 글리프.
     *
     * @param files zip 안의 경로와 내용
     * @param glyphs GUI ID별 제목 문자
     * @param icons 글리프 ID별 문자
     * @param widths 글리프 문자별로 커서가 움직이는 폭
     * @param huds HUD ID별로 화면에 그리는 방법
     */
    public record Output(SortedMap<String, byte[]> files, Map<AssetId, Glyph> glyphs, Map<AssetId, Integer> icons, Map<Integer, Integer> widths, Map<AssetId, HudView> huds) {}

    /** @param plainItem 블록이 아닌 일반 아이템 재료인지 확인하는 함수 (1.21.3 미만에서만 사용) */
    public PackCompiler(PackInput input, IdLock ids, String description, Predicate<String> plainItem) {
        this.input = input;
        this.ids = ids;
        this.description = description;
        this.plainItem = plainItem;
    }

    public Output compile(PackTarget target) {
        TreeMap<String, byte[]> files = new TreeMap<>();
        Map<AssetId, Glyph> glyphs = new TreeMap<>();
        files.put("pack.mcmeta", json(metadata(target)));
        files.putAll(input.textures());
        items(target, files);
        BlockCompiler.compile(input, target, ids, files);
        ArmorCompiler.compile(input, target, files);
        MediaCompiler.compile(input, target, files);
        JsonArray providers = new JsonArray();
        Map<AssetId, Integer> icons = new TreeMap<>();
        guis(files, glyphs, providers);
        Map<Integer, Integer> widths = new TreeMap<>();
        icons(files, icons, widths, providers);
        Map<AssetId, HudView> huds = HudCompiler.compile(input, target, files, providers);
        defaultFont(files, providers);
        raw(files);
        return new Output(files, glyphs, icons, widths, huds);
    }

    private JsonObject metadata(PackTarget target) {
        JsonObject pack = new JsonObject();
        pack.addProperty("description", description);
        if (target.usesFormatRange()) {
            JsonArray min = new JsonArray();
            min.add(target.major());
            min.add(target.minor());
            pack.add("min_format", min);
            pack.addProperty("max_format", target.major()); // 숫자 하나는 모든 minor를 포함
        } else {
            pack.addProperty("pack_format", target.major());
        }
        return object("pack", pack);
    }

    // ---- 아이템 ----
    private void items(PackTarget target, Map<String, byte[]> files) {
        Map<String, TreeMap<Integer, String>> overrides = new TreeMap<>();
        for (ItemAsset item : input.items().values()) {
            AssetId id = item.id();
            String assets = "assets/" + id.namespace() + "/";
            String reference = id.namespace() + ":item/" + id.path();
            files.put(assets + "models/item/" + id.path() + ".json", json(model(item, target, reference)));
            if (target.usesDefinitions()) {
                JsonObject model = new JsonObject();
                model.addProperty("type", "minecraft:model");
                model.addProperty("model", reference);
                if (item.tinted()) model.add("tints", dye());
                JsonObject definition = object("model", model);
                if (item.steady()) definition.addProperty("hand_animation_on_swap", false);
                files.put(assets + "items/" + id.path() + ".json", json(definition));
            } else if (target.usesOverrides()) {
                int number = ids.item(id);
                for (String material : item.materials()) {
                    if (material.equals("note_block")) { // 새 블록을 설치하는 아이템
                        overrides.computeIfAbsent(material, key -> new TreeMap<>()).put(number, reference);
                        continue;
                    }
                    if (isComplex(material) || !plainItem.test(material)) {
                        input.report().warn(item.origin(), target.version() + "에서는 '" + material + "'의 모양을 바꿀 수 없습니다. paper 같은 일반 아이템을 사용하세요.");
                    } else {
                        overrides.computeIfAbsent(material, key -> new TreeMap<>()).put(number, reference);
                    }
                }
            }
        }
        overrides.forEach((material, models) -> files.put("assets/minecraft/models/item/" + material + ".json", json(baseModel(material, models))));
    }

    private JsonObject model(ItemAsset item, PackTarget target, String reference) {
        if (item.model() != null) return ModelFixer.fix(item.model(), target, item.origin(), input.report());
        return flat(item.handheld(), reference);
    }

    private static JsonObject flat(boolean handheld, String texture) {
        JsonObject textures = new JsonObject();
        textures.addProperty("layer0", texture);
        JsonObject model = new JsonObject();
        model.addProperty("parent", handheld ? "minecraft:item/handheld" : "minecraft:item/generated");
        model.add("textures", textures);
        return model;
    }

    /** 번호 순서대로 적어야 함: 클라이언트는 조건에 맞는 마지막 항목을 사용 */
    private static JsonObject baseModel(String material, TreeMap<Integer, String> models) {
        boolean handheld = material.matches(".*_(sword|axe|pickaxe|shovel|hoe)|stick|bone|blaze_rod|breeze_rod|bamboo");
        JsonObject model = flat(handheld, "minecraft:item/" + material);
        if (material.equals("note_block")) {
            model = new JsonObject();
            model.addProperty("parent", "minecraft:block/note_block");
        }
        JsonArray list = new JsonArray();
        models.forEach((number, reference) -> {
            JsonObject predicate = new JsonObject();
            predicate.addProperty("custom_model_data", number);
            JsonObject override = object("predicate", predicate);
            override.addProperty("model", reference);
            list.add(override);
        });
        model.add("overrides", list);
        return model;
    }

    /** 염색한 색을 tintindex 0에 적용. 염색하지 않았으면 원래 색 */
    private static JsonArray dye() {
        JsonObject tint = new JsonObject();
        tint.addProperty("type", "minecraft:dye");
        tint.addProperty("default", 0xFFFFFF);
        JsonArray tints = new JsonArray();
        tints.add(tint);
        return tints;
    }

    private static boolean isComplex(String material) {
        if (material.equals("leather_horse_armor")) return false; // 바닐라 모델이 평범한 한 장짜리
        return COMPLEX.contains(material) || material.startsWith("leather_")
                || material.matches(".*_(helmet|chestplate|leggings|boots|spawn_egg|head|skull|banner)");
    }

    // ---- GUI ----
    private void guis(Map<String, byte[]> files, Map<AssetId, Glyph> glyphs, JsonArray providers) {
        for (GuiAsset gui : input.guis().values()) {
            try {
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(gui.texture()));
                if (image == null) throw new IOException("이미지를 읽을 수 없습니다.");
                int width = visibleWidth(image);
                if (width == 0) throw new IOException("완전히 투명한 이미지입니다.");
                int ascent = TITLE_BASELINE - gui.y();
                int height = Math.max(image.getHeight(), ascent); // ascent는 height보다 클 수 없음
                if (image.getWidth() > MAX_GLYPH || height > MAX_GLYPH) {
                    throw new IOException("GUI 이미지는 위치를 포함해 256×256을 넘을 수 없습니다.");
                }
                AssetId id = gui.id();
                Glyph glyph = new Glyph(ids.glyph(id), gui.x() - TITLE_X, TITLE_X - gui.x() - width - 1);
                String texture = "font/gui/" + id.path() + ".png";
                files.put("assets/" + id.namespace() + "/textures/" + texture,
                        height == image.getHeight() ? gui.texture() : pad(image, height));

                providers.add(bitmap(id.namespace() + ":" + texture, height, ascent, glyph.codePoint()));
                glyphs.put(id, glyph);
            } catch (IOException | RuntimeException e) {
                input.report().warn(gui.origin(), e.getMessage());
            }
        }
    }

    /** 글자처럼 쓰는 이미지. 높이에 맞춰 줄이거나 늘려 그림 */
    private void icons(Map<String, byte[]> files, Map<AssetId, Integer> icons, Map<Integer, Integer> widths, JsonArray providers) {
        for (IconAsset icon : input.icons().values()) {
            try {
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(icon.texture()));
                if (image == null) throw new IOException("이미지를 읽을 수 없습니다.");
                if (image.getWidth() > MAX_GLYPH || image.getHeight() > MAX_GLYPH) throw new IOException("글리프 이미지는 256×256을 넘을 수 없습니다.");
                if (icon.height() < 1 || icon.ascent() > icon.height()) throw new IOException("height는 1 이상이고 ascent보다 크거나 같아야 합니다.");
                AssetId id = icon.id();
                int character = ids.icon(id);
                String texture = "font/icon/" + id.path() + ".png";
                files.put("assets/" + id.namespace() + "/textures/" + texture, icon.texture());
                providers.add(bitmap(id.namespace() + ":" + texture, icon.height(), icon.ascent(), character));
                icons.put(id, character);
                widths.put(character, (int) (0.5 + visibleWidth(image) * ((float) icon.height() / image.getHeight())) + 1);
            } catch (IOException | RuntimeException e) {
                input.report().warn(icon.origin(), e.getMessage());
            }
        }
    }

    private static JsonObject bitmap(String file, int height, int ascent, int character) {
        JsonArray chars = new JsonArray();
        chars.add(Character.toString(character));
        JsonObject provider = new JsonObject();
        provider.addProperty("type", "bitmap");
        provider.addProperty("file", file);
        provider.addProperty("height", height);
        provider.addProperty("ascent", ascent);
        provider.add("chars", chars);
        return provider;
    }

    private static void defaultFont(Map<String, byte[]> files, JsonArray providers) {
        if (providers.isEmpty()) return;
        JsonObject advances = new JsonObject();
        for (int step = 0; step < Glyph.STEPS; step++) {
            advances.addProperty(String.valueOf((char) (Glyph.NEGATIVE + step)), -(1 << step));
            advances.addProperty(String.valueOf((char) (Glyph.POSITIVE + step)), 1 << step);
        }
        JsonObject space = new JsonObject();
        space.addProperty("type", "space");
        space.add("advances", advances);
        providers.add(space);
        // 클라이언트가 바닐라 폰트의 provider와 합치므로 추가할 것만 적음
        files.put(DEFAULT_FONT, json(object("providers", providers)));
    }

    /** 클라이언트는 오른쪽 끝의 투명한 열을 글자 폭에서 제외함 */
    static int visibleWidth(BufferedImage image) {
        for (int x = image.getWidth() - 1; x >= 0; x--) {
            for (int y = 0; y < image.getHeight(); y++) {
                if (image.getRGB(x, y) >>> 24 != 0) return x + 1;
            }
        }
        return 0;
    }

    private static byte[] pad(BufferedImage image, int height) throws IOException {
        BufferedImage padded = new BufferedImage(image.getWidth(), height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) padded.setRGB(x, y, image.getRGB(x, y));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(padded, "png", out);
        return out.toByteArray();
    }

    // ---- 그대로 넣는 파일 ----
    private void raw(Map<String, byte[]> files) {
        input.raw().forEach((path, data) -> {
            byte[] generated = files.get(path);
            if (generated != null && path.equals(DEFAULT_FONT)) {
                try {
                    JsonObject font = parse(data);
                    font.getAsJsonArray("providers").addAll(parse(generated).getAsJsonArray("providers"));
                    files.put(path, json(font));
                } catch (RuntimeException e) {
                    input.report().warn(path, "폰트 JSON을 읽을 수 없어 건너뜁니다: " + e.getMessage());
                }
                return;
            }
            if (generated != null) input.report().warn(path, "자동 생성된 파일 대신 raw 폴더의 파일을 사용합니다.");
            files.put(path, data);
        });
    }

    private static JsonObject parse(byte[] data) {
        return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static JsonObject object(String key, com.google.gson.JsonElement value) {
        JsonObject object = new JsonObject();
        object.add(key, value);
        return object;
    }

    static byte[] json(JsonObject object) {
        return GSON.toJson(object).getBytes(StandardCharsets.UTF_8);
    }
}
