package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonObject;
import io.github.lumpq.snowlib.pack.PackResult.Kind;

import java.util.*;

/** 폴더와 API에서 모은 원본. 먼저 들어온 쪽이 우선함 */
public final class PackInput {
    static final String MOB_FOLDER = "mob/";
    static final String BLOCK_FOLDER = "custom_block/";

    private final Map<AssetId, ItemAsset> items = new TreeMap<>();
    private final Map<AssetId, GuiAsset> guis = new TreeMap<>();
    private final Map<AssetId, BlockAsset> blocks = new TreeMap<>();
    private final Map<AssetId, ArmorAsset> armors = new TreeMap<>();
    private final Map<AssetId, MobRig> mobs = new TreeMap<>();
    private final Map<AssetId, CustomBlockAsset> customBlocks = new TreeMap<>();
    private final Map<AssetId, SoundAsset> sounds = new TreeMap<>();
    private final Map<AssetId, IconAsset> icons = new TreeMap<>();
    private final Map<AssetId, FontAsset> fonts = new TreeMap<>();
    private final Map<AssetId, ParticleAsset> particles = new TreeMap<>();
    private final Map<AssetId, Map<String, String>> languages = new TreeMap<>();
    private final Map<AssetId, HudAsset> huds = new TreeMap<>();
    private final List<ShaderAsset> shaders = new ArrayList<>();
    private final Map<String, byte[]> textures = new TreeMap<>();
    private final Map<String, byte[]> raw = new TreeMap<>();
    private final PackReport report;
    private boolean hideFlicker;
    private String bossbarColor = "yellow";
    private int replaced;
    private int hiddenItems; // 몹의 부분 모델처럼 사용자가 직접 만들지 않은 아이템

    public PackInput(PackReport report) {
        this.report = report;
    }

    public boolean add(ItemAsset item) {
        ItemAsset old = items.putIfAbsent(item.id(), item);
        return old == null || duplicate(item.origin(), item.id(), old.origin());
    }

    public boolean add(GuiAsset gui) {
        GuiAsset old = guis.putIfAbsent(gui.id(), gui);
        return old == null || duplicate(gui.origin(), gui.id(), old.origin());
    }

    public boolean add(BlockAsset block) {
        BlockAsset old = blocks.putIfAbsent(block.id(), block);
        return old == null || duplicate(block.origin(), block.id(), old.origin());
    }

    public boolean add(ArmorAsset armor) {
        ArmorAsset old = armors.putIfAbsent(armor.id(), armor);
        return old == null || duplicate(armor.origin(), armor.id(), old.origin());
    }

    public boolean add(SoundAsset sound) {
        SoundAsset old = sounds.putIfAbsent(sound.id(), sound);
        return old == null || duplicate(sound.origin(), sound.id(), old.origin());
    }

    public boolean add(IconAsset icon) {
        IconAsset old = icons.putIfAbsent(icon.id(), icon);
        return old == null || duplicate(icon.origin(), icon.id(), old.origin());
    }

    public boolean add(FontAsset font) {
        FontAsset old = fonts.putIfAbsent(font.id(), font);
        return old == null || duplicate(font.origin(), font.id(), old.origin());
    }

    public boolean add(ParticleAsset particle) {
        ParticleAsset old = particles.putIfAbsent(particle.id(), particle);
        return old == null || duplicate(particle.origin(), particle.id(), old.origin());
    }

    public boolean add(HudAsset hud) {
        HudAsset old = huds.putIfAbsent(hud.id(), hud);
        return old == null || duplicate(hud.origin(), hud.id(), old.origin());
    }

    public void add(ShaderAsset shader) { shaders.add(shader); }

    /** 같은 언어를 여러 곳에서 추가하면 문장끼리 합침 */
    public void addLanguage(AssetId id, Map<String, String> texts) {
        Map<String, String> target = languages.computeIfAbsent(id, key -> new TreeMap<>());
        texts.forEach(target::putIfAbsent);
    }

    /** 몹 모델의 각 부분은 mob/ 아래의 아이템으로 만들고, 조립하는 방법을 따로 기억함 */
    public void addMob(AssetId id, List<ItemAsset> parts, MobRig rig, String origin) {
        if (mobs.containsKey(id)) {
            duplicate(origin, id, "다른 몹 모델");
            return;
        }
        for (ItemAsset part : parts) if (add(part)) hiddenItems++;
        mobs.put(id, rig);
    }

    /** 손에 드는 아이템도 함께 만듦 */
    public void add(CustomBlockAsset block) {
        CustomBlockAsset old = customBlocks.putIfAbsent(block.id(), block);
        if (old != null) {
            duplicate(block.origin(), block.id(), old.origin());
            return;
        }
        JsonObject model = new JsonObject();
        model.addProperty("parent", block.id().namespace() + ":block/" + BLOCK_FOLDER + block.id().path());
        if (add(new ItemAsset(blockItem(block.id()), model, false, List.of("note_block"), false, block.origin()))) hiddenItems++;
    }

    public static AssetId blockItem(AssetId block) {
        return new AssetId(block.namespace(), BLOCK_FOLDER + block.path());
    }

    public static AssetId mobItem(AssetId mob) {
        return new AssetId(mob.namespace(), MOB_FOLDER + mob.path());
    }

    /** @param path textures/ 아래 경로 (확장자 제외) */
    void addTexture(String namespace, String path, byte[] png, byte[] animation) {
        String file = "assets/" + namespace + "/textures/" + path + ".png";
        textures.put(file, png);
        if (animation != null) textures.put(file + ".mcmeta", animation);
    }

    /** 바닐라 텍스처 교체 */
    void replaceVanilla(String path, byte[] png, byte[] animation, String origin) {
        byte[] old = textures.get("assets/minecraft/textures/" + path + ".png");
        if (old != null) {
            if (!Arrays.equals(old, png)) report.warn(origin, "바닐라 텍스처 '" + path + "'를 이미 다른 파일이 바꿔서 건너뜁니다.");
            return;
        }
        addTexture("minecraft", path, png, animation);
        replaced++;
    }

    public void addRaw(String path, byte[] data) { raw.put(path, data); }

    private boolean duplicate(String origin, AssetId id, String first) {
        report.warn(origin, "'" + id + "'가 이미 있어 건너뜁니다 (사용한 파일: " + first + ")");
        return false;
    }

    public Map<AssetId, ItemAsset> items() { return items; }

    public Map<AssetId, GuiAsset> guis() { return guis; }

    public Map<AssetId, BlockAsset> blocks() { return blocks; }

    public Map<AssetId, ArmorAsset> armors() { return armors; }

    public Map<AssetId, MobRig> mobs() { return mobs; }

    public Map<AssetId, CustomBlockAsset> customBlocks() { return customBlocks; }

    public Map<String, byte[]> textures() { return textures; }

    public Map<String, byte[]> raw() { return raw; }

    public Map<AssetId, SoundAsset> sounds() { return sounds; }

    public Map<AssetId, IconAsset> icons() { return icons; }

    public Map<AssetId, FontAsset> fonts() { return fonts; }

    public Map<AssetId, ParticleAsset> particles() { return particles; }

    public Map<AssetId, Map<String, String>> languages() { return languages; }

    public Map<AssetId, HudAsset> huds() { return huds; }

    public List<ShaderAsset> shaders() { return shaders; }

    /** 종류별 개수. 0개인 종류는 넣지 않음 */
    public Map<Kind, Integer> counts() {
        Map<Kind, Integer> counts = new EnumMap<>(Kind.class);
        counts.put(Kind.ITEM, items.size() - hiddenItems);
        counts.put(Kind.CUSTOM_BLOCK, customBlocks.size());
        counts.put(Kind.BLOCK, blocks.size());
        counts.put(Kind.ARMOR, armors.size());
        counts.put(Kind.MOB, mobs.size());
        counts.put(Kind.GUI, guis.size());
        counts.put(Kind.ICON, icons.size());
        counts.put(Kind.FONT, fonts.size());
        counts.put(Kind.HUD, huds.size());
        counts.put(Kind.SOUND, sounds.size());
        counts.put(Kind.LANGUAGE, languages.size());
        counts.put(Kind.PARTICLE, particles.size());
        counts.put(Kind.VANILLA, replaced);
        counts.put(Kind.SHADER, shaders.size());
        counts.values().removeIf(count -> count == 0);
        return counts;
    }

    public PackReport report() { return report; }

    /** 아이템에 적용할 수 있는 착용 모습. 겉날개는 따로 구분함 */
    public Set<AssetId> equipment() {
        Set<AssetId> result = new TreeSet<>();
        for (ArmorAsset armor : armors.values()) {
            if (armor.body() != null || armor.leggings() != null) result.add(armor.id());
            if (armor.wings() != null) result.add(ArmorAsset.wings(armor.id()));
        }
        return result;
    }

    /** 새 블록 25개까지, 클라이언트가 잠깐 바꿔 그리는 상태에도 같은 모양을 연결함 */
    public void hideFlicker(boolean value) { hideFlicker = value; }

    boolean hideFlicker() { return hideFlicker; }

    /** 화면 위쪽 HUD를 그리는 데 쓰고 막대를 숨길 보스바의 색 */
    public void bossbarColor(String value) { bossbarColor = value; }

    String bossbarColor() { return bossbarColor; }

    public boolean isEmpty() {
        return counts().isEmpty() && textures.isEmpty() && raw.isEmpty();
    }
}
