package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lumpq.snowlib.pack.engine.HudView.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

/**
 * HUD의 이미지마다 높이를 맞춘 글자를 만듦. 액션바의 기준선은 화면 아래에서 65픽셀 위, 첫 보스바의 기준선은 화면 위에서 10픽셀 아래에 있음.
 * 글자는 기준선에서 얼마든지 내려 그릴 수 있고, 올려 그릴 때는 이미지의 아래쪽을 투명하게 늘림
 */
final class HudCompiler {
    private static final int BOTTOM = -65;
    private static final int TOP = 10;
    private static final int MAX = 256;
    private static final int MAX_STEPS = 200;
    // 바닐라 화면 요소의 왼쪽 위 (가운데, 아래 기준)
    private static final Map<String, int[]> PLACES = Map.of("health", new int[] {-91, -39}, "food", new int[] {10, -39}, "armor", new int[] {-91, -49},
            "air", new int[] {10, -49}, "experience", new int[] {-91, -29}, "hotbar", new int[] {-91, -22}, "offhand", new int[] {-120, -23}, "message", new int[] {0, -72});
    private static final Set<String> VALUES = Set.of("health", "food", "armor", "air", "experience");
    // 기본 글꼴(ascii.png)의 글자와 보이는 폭
    private static final String WIDTHS = "!1\"3#5$5%5&5'1(3)3*3+5,1-5.1/505152535455565758595:1;1<4=5>4?5@6A5B5C5D5E5F5G5H5I3J5K5L5M5N5O5P5Q5R5S5T5U5V5W5X5Y5Z5[3\\5]3^5_5`2"
            + "a5b5c5d5e5f4g5h5i1j5k4l2m5n5o5p5q5r5s5t3u5v5w5x5y5z5{3|1}3~6";
    // 바닐라 효과 이미지(18×18)의 보이는 폭
    private static final Map<String, Integer> EFFECTS = effects("absorption 18 bad_omen 17 blindness 17 breath_of_the_nautilus 18 conduit_power 16 darkness 17 dolphins_grace 18 "
            + "fire_resistance 16 glowing 17 haste 18 health_boost 18 hero_of_the_village 17 hunger 15 infested 18 instant_damage 14 instant_health 14 invisibility 15 jump_boost 15 "
            + "levitation 17 luck 17 mining_fatigue 17 nausea 14 night_vision 17 oozing 17 poison 17 raid_omen 18 regeneration 17 resistance 16 saturation 17 slow_falling 16 "
            + "slowness 17 speed 17 strength 17 trial_omen 17 unluck 17 water_breathing 16 weakness 16 weaving 18 wind_charged 18 wither 17");

    /** @param key 바닐라 이미지면 파일 이름 */
    private record Picture(BufferedImage image, String key, int width, int height, int visible) {}

    private final PackInput input;
    private final PackTarget target;
    private final Map<String, byte[]> files;
    private final JsonArray providers;
    private final Map<String, List<Sprite>> made = new HashMap<>(); // 같은 이미지를 같은 높이에 쓰면 글자도 같이 씀
    private final Map<String, Face> faces = new HashMap<>();
    private final Map<AssetId, TtfMetrics> metrics = new HashMap<>();
    private int next = HudView.QUARTER + 2;
    private int textures;
    private HudAsset hud;
    private boolean top;

    private HudCompiler(PackInput input, PackTarget target, Map<String, byte[]> files, JsonArray providers) {
        this.input = input;
        this.target = target;
        this.files = files;
        this.providers = providers;
    }

    static Map<AssetId, HudView> compile(PackInput input, PackTarget target, Map<String, byte[]> files, JsonArray providers) {
        Map<AssetId, HudView> result = new TreeMap<>();
        if (input.huds().isEmpty()) return result;
        HudCompiler compiler = new HudCompiler(input, target, files, providers);
        JsonObject advances = new JsonObject();
        advances.addProperty(Character.toString(HudView.QUARTER), 0.25);
        advances.addProperty(Character.toString(HudView.QUARTER + 1), 0.5);
        JsonObject space = new JsonObject();
        space.addProperty("type", "space");
        space.add("advances", advances);
        providers.add(space);
        for (HudAsset hud : input.huds().values()) {
            try {
                result.put(hud.id(), compiler.hud(hud));
            } catch (IOException | RuntimeException e) {
                input.report().warn(hud.origin(), e.getMessage());
            }
        }
        return result;
    }

    private HudView hud(HudAsset asset) throws IOException {
        hud = asset;
        Options options = new Options(asset.settings());
        String anchor = options.text("anchor", "bottom");
        if (!anchor.equals("bottom") && !anchor.equals("top")) throw new IOException("anchor에는 bottom, top만 쓸 수 있습니다: " + anchor);
        top = anchor.equals("top");
        for (String name : options.list("hide")) hide(name);
        if (top) bossbar();
        if (!(asset.settings().get("elements") instanceof Map<?, ?> elements) || elements.isEmpty()) throw new IOException("elements에 표시할 것을 하나 이상 적으세요.");
        List<Part> parts = new ArrayList<>();
        elements.forEach((name, value) -> {
            try {
                if (!(value instanceof Map<?, ?> map)) throw new IOException("설정을 적으세요.");
                parts.add(part(String.valueOf(name), new Options(map), options.whole("x", 0), options.whole("y", 0)));
            } catch (IOException | RuntimeException e) {
                input.report().warn(asset.origin(), name + ": " + e.getMessage());
            }
        });
        Map<String, Object> settings = new LinkedHashMap<>();
        asset.settings().forEach((key, value) -> {
            if (!key.equals("elements") && value != null) settings.put(String.valueOf(key), value);
        });
        return new HudView(asset.id(), top, Collections.unmodifiableMap(settings), List.copyOf(parts));
    }

    // ---- 요소 ----
    private Part part(String name, Options o, int hudX, int hudY) throws IOException {
        String at = o.text("at", null);
        int[] place = {0, 0};
        if (at != null) {
            if (top) throw new IOException("at은 anchor: bottom에서만 쓸 수 있습니다.");
            place = PLACES.get(at);
            if (place == null) throw new IOException("at에는 " + String.join(", ", new TreeSet<>(PLACES.keySet())) + "만 쓸 수 있습니다: " + at);
        } else if (!o.has("x") && !o.has("y")) {
            throw new IOException("위치를 at 또는 x, y로 정하세요.");
        }
        int x = place[0] + hudX + o.whole("x", 0);
        int y = place[1] + hudY + o.whole("y", 0);
        String color = o.text("color", null);
        if (color != null && !color.matches("#[0-9a-fA-F]{6}|[a-z_]+")) throw new IOException("color는 #RRGGBB 또는 색 이름입니다: " + color);
        Base base = new Base(name, x, o.text("when", null), color);
        String value = o.text("value", VALUES.contains(String.valueOf(at)) ? at : null);
        String type = o.text("type", o.has("text") ? "text" : o.has("empty") && o.has("count") ? "icons" : o.has("full") ? "bar" : o.has("image") || o.has("images") ? "image" : "");
        return switch (type) {
            case "image" -> image(base, o, y, o.has("value") ? value : null);
            case "bar" -> bar(base, o, y, need(value));
            case "icons" -> icons(base, o, y, need(value));
            case "text" -> text(base, o, y);
            case "effects" -> effects(base, o, y);
            default -> throw new IOException("type에는 image, bar, icons, text, effects 중 하나를 적으세요.");
        };
    }

    private static String need(String value) throws IOException {
        if (value == null) throw new IOException("value에 표시할 값을 적으세요 (예: health, gauge mana, \"<money>/1000\").");
        return value;
    }

    private Part image(Base base, Options o, int y, String value) throws IOException {
        double scale = o.scale();
        List<Picture> pictures = new ArrayList<>();
        Map<String, Integer> cases = new LinkedHashMap<>();
        if (o.map("cases") != null) {
            for (var entry : o.map("cases").entrySet()) {
                cases.put(String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT), pictures.size());
                pictures.add(picture(String.valueOf(entry.getValue()), o));
            }
            need(o.text("choice", null));
        } else if (o.has("images")) {
            for (String name : o.list("images")) pictures.add(picture(name, o));
        } else {
            Picture strip = picture(o.required("image"), o);
            int frames = o.whole("frames", 1);
            if (frames > 1) { // 세로로 이어 붙인 장면
                own(strip);
                if (frames > MAX_STEPS || strip.height() % frames != 0) throw new IOException("frames로 이미지 높이를 나눌 수 없습니다: " + strip.height() + "픽셀, " + frames + "장면");
                int tall = strip.height() / frames;
                for (int i = 0; i < frames; i++) pictures.add(picture(copy(strip.image().getSubimage(0, i * tall, strip.width(), tall))));
            } else {
                pictures.add(strip);
            }
        }
        if (pictures.isEmpty()) throw new IOException("이미지를 하나 이상 적으세요.");
        List<Sprite> frames = new ArrayList<>();
        for (Picture picture : pictures) frames.add(sprite(picture, scale, y));
        return new Image(align(base, o, scaled(pictures.getFirst().width(), scale)), List.copyOf(frames), o.ticks("interval", 4), value, o.text("max", null), o.text("choice", null), cases);
    }

    private Part bar(Base base, Options o, int y, String value) throws IOException {
        double scale = o.scale();
        Picture full = picture(o.required("full"), o);
        own(full);
        Picture empty = o.has("empty") ? picture(o.text("empty", null), o) : null;
        String direction = o.text("direction", "right");
        if (!List.of("right", "left", "up", "down").contains(direction)) throw new IOException("direction에는 right, left, up, down만 쓸 수 있습니다: " + direction);
        int length = direction.equals("up") || direction.equals("down") ? full.height() : full.width();
        int steps = Math.clamp(o.whole("steps", length), 1, Math.min(length, MAX_STEPS));
        // 테두리가 있는 배경에서는 안쪽을 채움
        int insetX = 0;
        int insetY = 0;
        if (o.has("inset")) {
            List<String> inset = o.list("inset");
            if (inset.size() != 2) throw new IOException("inset은 [x, y] 형식이어야 합니다.");
            insetX = Integer.parseInt(inset.get(0));
            insetY = Integer.parseInt(inset.get(1));
        } else if (empty != null && empty.width() >= full.width() && empty.height() >= full.height()) {
            insetX = (empty.width() - full.width()) / 2;
            insetY = (empty.height() - full.height()) / 2;
        }
        int inner = y + scaled(insetY, scale);
        List<Sprite> filled = fill(full, direction, steps, scale, inner);
        List<Sprite> trail = List.of();
        if (o.has("trail")) {
            Picture picture = picture(o.text("trail", null), o);
            own(picture);
            if (picture.width() != full.width() || picture.height() != full.height()) throw new IOException("trail 이미지의 크기는 full과 같아야 합니다.");
            trail = fill(picture, direction, steps, scale, inner);
        }
        Picture outer = empty != null ? empty : full;
        return new Bar(align(base, o, scaled(outer.width(), scale)), empty == null ? null : sprite(empty, scale, y), filled, trail, scaled(insetX, scale), value, o.text("max", null), o.flag("smooth", true));
    }

    private List<Sprite> fill(Picture full, String direction, int steps, double scale, int y) throws IOException {
        List<BufferedImage> cells = new ArrayList<>();
        int width = full.width();
        int height = full.height();
        for (int step = 1; step <= steps; step++) {
            BufferedImage cell = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            int w = (int) Math.ceil((double) width * step / steps);
            int h = (int) Math.ceil((double) height * step / steps);
            for (int px = 0; px < width; px++) {
                for (int py = 0; py < height; py++) {
                    boolean shown = switch (direction) {
                        case "left" -> px >= width - w;
                        case "up" -> py >= height - h;
                        case "down" -> py < h;
                        default -> px < w;
                    };
                    if (shown) cell.setRGB(px, py, full.image().getRGB(px, py));
                }
            }
            cells.add(cell);
        }
        return sheet(cells, scale, y);
    }

    private Part icons(Base base, Options o, int y, String value) throws IOException {
        double scale = o.scale();
        Picture full = picture(o.required("full"), o);
        Picture half = o.has("half") ? picture(o.text("half", null), o) : null;
        Picture empty = o.has("empty") ? picture(o.text("empty", null), o) : null;
        int count = o.whole("count", 10);
        int rows = o.whole("rows", 1);
        if (count < 1 || count > 100 || rows < 1 || rows > 10) throw new IOException("count는 1부터 100, rows는 1부터 10까지입니다.");
        int spacing = o.whole("spacing", scaled(full.width(), scale) - 1);
        int gap = o.whole("row-spacing", scaled(full.height(), scale) + 1);
        List<IconRow> lines = new ArrayList<>();
        for (int row = 0; row < rows; row++) {
            int line = top ? y + row * gap : y - row * gap;
            lines.add(new IconRow(sprite(full, scale, line), half == null ? null : sprite(half, scale, line), empty == null ? null : sprite(empty, scale, line)));
        }
        double per = o.decimal("per", 0);
        if (per < 0) throw new IOException("per는 0보다 커야 합니다.");
        return new Icons(align(base, o, (count - 1) * spacing + scaled(full.width(), scale)), List.copyOf(lines), count, spacing,
                o.text("direction", "food".equals(o.text("at", null)) || "air".equals(o.text("at", null)) ? "left" : "right").equals("left"), per, value, o.text("max", null));
    }

    private Part text(Base base, Options o, int y) throws IOException {
        String text = o.required("text");
        String font = o.text("font", null);
        Face face = face(font, o.scale(), y);
        if (font == null && !"message".equals(o.text("at", null))) {
            String visible = text.replaceAll("<[^<>]*>", "");
            if (visible.codePoints().anyMatch(code -> code > 126)) {
                input.report().warn(hud.origin(), base.name() + ": 기본 글꼴로는 영문, 숫자, 기호만 원하는 자리에 그릴 수 있습니다. 한글은 pack/font에 TTF를 넣고 font: 이름을 적으세요.");
            }
        }
        return new Text(base, face, text, o.align("align", Align.LEFT), o.flag("shadow", true));
    }

    private Part effects(Base base, Options o, int y) throws IOException {
        int size = o.whole("size", 18);
        int columns = o.whole("columns", 8);
        int rows = o.whole("rows", 1);
        if (size < 1 || size > MAX || columns < 1 || columns > 40 || rows < 1 || rows > 10) throw new IOException("size, columns, rows의 값이 너무 작거나 큽니다.");
        String show = o.text("show", "all");
        if (!List.of("all", "buff", "debuff").contains(show)) throw new IOException("show에는 all, buff, debuff만 쓸 수 있습니다: " + show);
        List<String> source = o.has("source") ? o.list("source") : List.of("potions", "statuses");
        if (!Set.of("potions", "statuses").containsAll(source)) throw new IOException("source에는 potions, statuses만 쓸 수 있습니다: " + source);
        boolean time = o.flag("time", true);
        boolean level = o.flag("level", true);
        double textScale = o.decimal("text-scale", 1);
        int gap = o.whole("row-spacing", size + (time ? (int) Math.ceil(8 * textScale) + 3 : 2));

        Map<String, Picture> pictures = new TreeMap<>();
        for (String name : hud.images().effects()) pictures.put(name, picture("effects/" + name, o));
        if (o.map("images") != null) {
            for (var entry : o.map("images").entrySet()) pictures.put(String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT), picture(String.valueOf(entry.getValue()), o));
        }
        EFFECTS.forEach((name, visible) -> pictures.putIfAbsent(name, new Picture(null, "minecraft:mob_effect/" + name + ".png", 18, 18, visible)));

        List<Picture> frames = new ArrayList<>();
        for (String key : List.of("buff-background", "debuff-background", "background")) {
            String name = o.text(key, o.text("background", null));
            frames.add(name == null ? null : picture(name, o));
        }
        Map<String, List<Sprite>> icons = new HashMap<>();
        List<List<Sprite>> backgrounds = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        List<Face> times = new ArrayList<>();
        List<Face> levels = new ArrayList<>();
        int width = size;
        for (int row = 0; row < rows; row++) {
            int line = top ? y + row * gap : y - row * gap;
            for (var entry : pictures.entrySet()) {
                Picture picture = entry.getValue();
                Sprite sprite = sprite(picture, (double) size / picture.height(), line);
                if (!entry.getKey().equals("breath_of_the_nautilus") || picture.image() != null || target.multiAxis()) icons.computeIfAbsent(entry.getKey(), key -> new ArrayList<>()).add(sprite);
            }
            for (int i = 0; i < 3; i++) {
                Picture frame = frames.get(i);
                if (frame == null) continue;
                width = scaled(frame.width(), o.scale());
                backgrounds.get(i).add(sprite(frame, o.scale(), line - (scaled(frame.height(), o.scale()) - size) / 2));
            }
            if (time) times.add(face(null, textScale, line + o.whole("time-y", size + 1)));
            if (level) levels.add(face(null, textScale, line + o.whole("level-y", size - (int) Math.round(7 * textScale))));
        }
        return new Effects(base, columns, rows, o.whole("spacing", size + 4), size, o.align("align", Align.LEFT), source.contains("potions"), source.contains("statuses"), show,
                o.list("exclude").stream().map(name -> name.toLowerCase(Locale.ROOT)).toList(), icons, backgrounds, width, times, levels, o.ticks("blink", 200) / 20, o.text("sort", "time").equals("time"));
    }

    /** align이 있으면 x가 이미지의 가운데나 오른쪽 끝을 뜻함 */
    private static Base align(Base base, Options o, int width) throws IOException {
        return new Base(base.name(), base.x() - (int) (width * o.align("align", Align.LEFT).share), base.when(), base.color());
    }

    // ---- 이미지 ----
    private Picture picture(String name, Options o) throws IOException {
        if (name.startsWith("minecraft:")) { // 바닐라 이미지는 서버에 없으므로 크기를 적어야 함
            String side = name.matches("minecraft:(item|block)/.*") ? "16" : name.startsWith("minecraft:mob_effect/") ? "18" : "9";
            List<String> size = o.map().get("size") instanceof List<?> ? o.list("size") : List.of(side, side);
            if (size.size() != 2) throw new IOException("바닐라 이미지의 size는 [가로, 세로] 형식이어야 합니다.");
            int width = Integer.parseInt(size.get(0));
            int visible = name.startsWith("minecraft:mob_effect/") ? EFFECTS.getOrDefault(name.substring(21).replaceFirst("\\.png$", ""), width) : width;
            return new Picture(null, name.replaceFirst("\\.png$", "") + ".png", width, Integer.parseInt(size.get(1)), visible);
        }
        byte[] data = hud.images().read(name);
        if (data == null) throw new IOException("이미지 '" + name + ".png'를 찾을 수 없습니다.");
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(AssetLoader.png(data)));
        if (image == null) throw new IOException("이미지를 읽을 수 없습니다: " + name);
        return picture(copy(image));
    }

    private static Picture picture(BufferedImage image) { return new Picture(image, null, image.getWidth(), image.getHeight(), PackCompiler.visibleWidth(image)); }

    private static BufferedImage copy(BufferedImage image) {
        BufferedImage copy = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < image.getWidth(); x++) for (int y = 0; y < image.getHeight(); y++) copy.setRGB(x, y, image.getRGB(x, y));
        return copy;
    }

    private static void own(Picture picture) throws IOException {
        if (picture.image() == null) throw new IOException("바닐라 이미지는 잘라 쓸 수 없습니다. PNG를 직접 넣으세요: " + picture.key());
    }

    private Sprite sprite(Picture picture, double scale, int y) throws IOException {
        if (picture.image() != null) return sheet(List.of(picture.image()), scale, y).getFirst();
        int height = Math.max(1, scaled(picture.height(), scale));
        int ascent = ascent(y);
        if (ascent > height) throw new IOException("바닐라 이미지는 " + (top ? "화면 맨 위에" : "화면 아래에서 " + (height - BOTTOM) + "픽셀보다 위에") + " 그릴 수 없습니다. PNG를 직접 넣으세요.");
        List<Sprite> known = made.get(picture.key() + "|" + height + "|" + ascent);
        if (known != null) return known.getFirst();
        Sprite sprite = new Sprite(next++, advance(picture.visible(), (double) height / picture.height()));
        if (!picture.key().contains("breath_of_the_nautilus") || target.multiAxis()) provider(picture.key(), height, ascent, List.of(Character.toString(sprite.code())));
        made.put(picture.key() + "|" + height + "|" + ascent, List.of(sprite));
        return sprite;
    }

    /** 크기가 같은 이미지들을 한 장에 모아 글자 하나씩 배정함. 완전히 투명한 것은 그리지 않음 */
    private List<Sprite> sheet(List<BufferedImage> cells, double scale, int y) throws IOException {
        int width = cells.getFirst().getWidth();
        int ascent = ascent(y);
        int tall = Math.max(cells.getFirst().getHeight(), (int) Math.ceil(ascent / scale));
        int height = Math.max(Math.max(1, scaled(tall, scale)), ascent);
        if (width > MAX || tall > MAX) {
            throw new IOException("HUD 이미지는 가로 256픽셀, 위치를 포함해 세로 256픽셀을 넘을 수 없습니다 (" + width + "×" + cells.getFirst().getHeight() + (tall > cells.getFirst().getHeight() ? ", 위치 포함 " + tall : "") + ").");
        }
        int columns = Math.clamp(1024 / width, 1, cells.size());
        int rows = (cells.size() + columns - 1) / columns;
        BufferedImage sheet = new BufferedImage(columns * width, rows * tall, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < cells.size(); i++) {
            BufferedImage cell = cells.get(i);
            for (int px = 0; px < width; px++) for (int py = 0; py < cell.getHeight(); py++) sheet.setRGB(i % columns * width + px, i / columns * tall + py, cell.getRGB(px, py));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(sheet, "png", out);
        String key = PackZip.sha1(out.toByteArray()) + "|" + columns + "|" + rows + "|" + height + "|" + ascent;
        List<Sprite> known = made.get(key);
        if (known != null) return known;

        List<Sprite> sprites = new ArrayList<>();
        StringBuilder[] chars = new StringBuilder[rows];
        for (int row = 0; row < rows; row++) chars[row] = new StringBuilder();
        for (int i = 0; i < rows * columns; i++) {
            int visible = i < cells.size() ? PackCompiler.visibleWidth(cells.get(i)) : 0;
            Sprite sprite = visible == 0 ? Sprite.NONE : new Sprite(next++, advance(visible, (double) height / tall));
            if (i < cells.size()) sprites.add(sprite);
            chars[i / columns].appendCodePoint(sprite.code());
        }
        if (sprites.stream().anyMatch(sprite -> sprite.code() != 0)) {
            String texture = "font/hud/" + hud.id().path() + "/" + textures++ + ".png";
            files.put("assets/" + hud.id().namespace() + "/textures/" + texture, out.toByteArray());
            provider(hud.id().namespace() + ":" + texture, height, ascent, Arrays.stream(chars).map(StringBuilder::toString).toList());
        }
        made.put(key, List.copyOf(sprites));
        return sprites;
    }

    private void provider(String file, int height, int ascent, List<String> chars) {
        JsonObject provider = new JsonObject();
        provider.addProperty("type", "bitmap");
        provider.addProperty("file", file);
        provider.addProperty("height", height);
        provider.addProperty("ascent", ascent);
        JsonArray rows = new JsonArray();
        chars.forEach(rows::add);
        provider.add("chars", rows);
        providers.add(provider);
    }

    private int ascent(int y) { return (top ? TOP : BOTTOM) - y; }

    private static int scaled(int pixels, double scale) { return (int) Math.round(pixels * scale); }

    /** 클라이언트의 계산과 같아야 함 */
    static int advance(int visible, double scale) { return (int) (0.5 + visible * (float) scale) + 1; }

    /** 서버에 없는 바닐라 이미지의 폭. 효과 이미지가 아니면 정사각형으로 봄 */
    static int vanillaAdvance(String file, int height) {
        Integer visible = file.startsWith("minecraft:mob_effect/") ? EFFECTS.get(file.substring(21).replace(".png", "")) : null;
        return visible == null ? height + 1 : advance(visible, height / 18.0);
    }

    static int asciiWidth(int code) {
        int at = 0;
        while (at < WIDTHS.length() && WIDTHS.charAt(at) != code) at += 2; // 글자와 폭이 번갈아 있음
        return at < WIDTHS.length() ? WIDTHS.charAt(at + 1) - '0' + 1 : code == ' ' ? 4 : 6;
    }

    // ---- 글꼴 ----
    private Face face(String font, double scale, int y) throws IOException {
        String key = font + "|" + scale + "|" + y + "|" + top + "|" + hud.id().namespace();
        Face known = faces.get(key);
        if (known == null) faces.put(key, known = font == null ? vanillaFace(scale, y) : ttfFace(font, scale, y));
        return known;
    }

    /** 클라이언트의 기본 글꼴 이미지를 다른 높이에 그리는 글자들 */
    private Face vanillaFace(double scale, int y) throws IOException {
        int height = Math.max(1, scaled(8, scale));
        int ascent = ascent(y);
        if (ascent > height) {
            throw new IOException("기본 글꼴은 " + (top ? "화면 위에서 " + (TOP - height) + "픽셀 아래부터" : "화면 아래에서 " + (height - BOTTOM) + "픽셀까지만") + " 쓸 수 있습니다. font에 TTF를 지정하거나 위치를 바꾸세요.");
        }
        Map<Integer, Integer> codes = new HashMap<>();
        Map<Integer, Integer> advances = new HashMap<>();
        for (int i = 0; i < WIDTHS.length(); i += 2) {
            codes.put((int) WIDTHS.charAt(i), next++);
            advances.put((int) WIDTHS.charAt(i), advance(WIDTHS.charAt(i + 1) - '0', height / 8.0));
        }
        List<String> rows = new ArrayList<>(); // ascii.png는 16×16칸
        for (int row = 0; row < 16; row++) {
            StringBuilder line = new StringBuilder();
            for (int column = 0; column < 16; column++) line.appendCodePoint(codes.getOrDefault(row * 16 + column, 0));
            rows.add(line.toString());
        }
        provider("minecraft:font/ascii.png", height, ascent, rows);
        int space = Math.max(1, (int) Math.round(4 * scale));
        advances.put((int) ' ', 4);
        codes.put((int) ' ', (int) ' ');
        if (space != 4) { // 줄인 글꼴에 맞는 빈칸
            int code = next++;
            codes.put((int) ' ', code);
            advances.put((int) ' ', space);
            JsonObject width = new JsonObject();
            width.addProperty(Character.toString(code), space);
            JsonObject provider = new JsonObject();
            provider.addProperty("type", "space");
            provider.add("advances", width);
            providers.add(provider);
        }
        return new Face(null, Map.copyOf(codes), code -> advances.getOrDefault(code, -1));
    }

    private Face ttfFace(String name, double scale, int y) throws IOException {
        AssetId id = AssetId.parse(name, hud.id().namespace());
        FontAsset font = input.fonts().get(id);
        if (font == null) throw new IOException("글꼴 '" + id + "'가 없습니다. pack/font에 TTF를 넣으세요.");
        TtfMetrics widths = metrics.get(id);
        if (widths == null) metrics.put(id, widths = TtfMetrics.read(font.data()));
        double size = font.size() * scale;
        double down = y + 7 * scale - (top ? TOP : BOTTOM); // 글자의 밑줄을 기본 글꼴과 같은 자리에 둠
        String path = "hud/" + id.path() + "_" + faces.size();
        JsonObject ttf = new JsonObject();
        ttf.addProperty("type", "ttf");
        ttf.addProperty("file", id.namespace() + ":" + id.path() + ".ttf");
        ttf.addProperty("size", size);
        ttf.addProperty("oversample", font.oversample());
        JsonArray shift = new JsonArray();
        shift.add(font.shiftX());
        shift.add(font.shiftY() + down);
        ttf.add("shift", shift);
        JsonArray list = new JsonArray();
        list.add(ttf);
        JsonObject root = new JsonObject();
        root.add("providers", list);
        files.put("assets/" + id.namespace() + "/font/" + path + ".json", PackCompiler.json(root));
        TtfMetrics found = widths;
        return new Face(id.namespace() + ":" + path, Map.of(), code -> found.advance(code, size, font.oversample()));
    }

    // ---- 바닐라 화면 요소 ----
    private void hide(String name) throws IOException {
        List<String> icons = new ArrayList<>();
        int[] size = {9, 9};
        switch (name) {
            case "health" -> {
                for (String blink : List.of("", "_blinking")) {
                    for (String hard : List.of("", "hardcore_")) {
                        for (String kind : List.of("", "absorbing_", "frozen_", "poisoned_", "withered_")) {
                            for (String part : List.of("full", "half")) icons.add("heart/" + kind + hard + part + blink);
                        }
                    }
                    icons.add("heart/container" + blink);
                    icons.add("heart/container_hardcore" + blink);
                }
            }
            case "mount-health" -> icons.addAll(List.of("heart/vehicle_container", "heart/vehicle_full", "heart/vehicle_half"));
            case "food" -> List.of("empty", "half", "full").forEach(part -> icons.addAll(List.of("food_" + part, "food_" + part + "_hunger")));
            case "armor" -> icons.addAll(List.of("armor_empty", "armor_half", "armor_full"));
            case "air" -> icons.addAll(List.of("air", "air_bursting", "air_empty"));
            case "experience" -> {
                size = new int[] {182, 5};
                icons.addAll(List.of("experience_bar_background", "experience_bar_progress"));
            }
            case "jump-bar" -> {
                size = new int[] {182, 5};
                icons.addAll(List.of("jump_bar_background", "jump_bar_cooldown", "jump_bar_progress"));
            }
            case "locator-bar" -> icons.addAll(List.of("locator_bar_background", "locator_bar_arrow_up", "locator_bar_arrow_down"));
            case "hotbar" -> {
                size = new int[] {182, 22};
                icons.addAll(List.of("hotbar", "hotbar_selection", "hotbar_offhand_left", "hotbar_offhand_right"));
            }
            case "crosshair" -> {
                size = new int[] {15, 15};
                icons.add("crosshair");
            }
            case "effects" -> { } // 효과 아이콘은 서버가 효과의 표시 설정을 바꿔 숨김
            default -> throw new IOException("hide에는 health, food, armor, air, experience, hotbar, crosshair, mount-health, jump-bar, locator-bar, effects만 쓸 수 있습니다: " + name);
        }
        for (String icon : icons) blank("gui/sprites/hud/" + icon, size[0], size[1]);
    }

    /** 위쪽 HUD를 그리는 보스바의 막대를 투명하게 함 */
    private void bossbar() throws IOException {
        for (String part : List.of("background", "progress")) blank("gui/sprites/boss_bar/" + input.bossbarColor() + "_" + part, 182, 5);
    }

    /** 사용자가 직접 넣은 이미지가 있으면 그대로 둠 */
    private void blank(String path, int width, int height) throws IOException {
        String file = "assets/minecraft/textures/" + path + ".png";
        if (files.containsKey(file)) return;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", out);
        files.put(file, out.toByteArray());
    }

    private static Map<String, Integer> effects(String text) {
        Map<String, Integer> result = new TreeMap<>();
        String[] part = text.split(" ");
        for (int i = 0; i < part.length; i += 2) result.put(part[i], Integer.parseInt(part[i + 1]));
        return result;
    }

    // ---- 설정 읽기 ----
    private record Options(Map<?, ?> map) {
        boolean has(String key) { return map.get(key) != null; }

        String text(String key, String def) { return has(key) ? String.valueOf(map.get(key)) : def; }

        String required(String key) throws IOException {
            if (!has(key)) throw new IOException(key + "을(를) 적으세요.");
            return text(key, null);
        }

        double decimal(String key, double def) throws IOException {
            if (!has(key)) return def;
            if (map.get(key) instanceof Number number) return number.doubleValue();
            throw new IOException(key + "은(는) 숫자여야 합니다: " + map.get(key));
        }

        int whole(String key, int def) throws IOException { return (int) Math.round(decimal(key, def)); }

        double scale() throws IOException {
            double scale = decimal("scale", 1);
            if (scale <= 0 || scale > 16) throw new IOException("scale은 0보다 크고 16 이하여야 합니다: " + scale);
            return scale;
        }

        boolean flag(String key, boolean def) { return has(key) ? Boolean.TRUE.equals(map.get(key)) : def; }

        Map<?, ?> map(String key) { return map.get(key) instanceof Map<?, ?> value ? value : null; }

        List<String> list(String key) {
            return map.get(key) instanceof List<?> list ? list.stream().map(String::valueOf).toList() : has(key) ? List.of(text(key, "")) : List.of();
        }

        Align align(String key, Align def) throws IOException {
            String value = text(key, def.name());
            try {
                return Align.valueOf(value.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IOException(key + "에는 left, center, right만 쓸 수 있습니다: " + value);
            }
        }

        /** 1s, 0.5s, 10t 또는 초 */
        int ticks(String key, int def) throws IOException {
            if (!has(key)) return def;
            String value = text(key, "").trim();
            try {
                return Math.max(1, value.endsWith("t") ? Integer.parseInt(value.substring(0, value.length() - 1)) : (int) Math.round(Double.parseDouble(value.replaceFirst("s$", "")) * 20));
            } catch (NumberFormatException e) {
                throw new IOException(key + "은(는) 1s, 0.5s, 10t 형식이어야 합니다: " + value);
            }
        }
    }
}
