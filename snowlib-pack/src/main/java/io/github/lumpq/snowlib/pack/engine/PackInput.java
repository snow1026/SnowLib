package io.github.lumpq.snowlib.pack.engine;

import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

/** 폴더와 API에서 모은 원본. 먼저 들어온 쪽이 우선함 */
public final class PackInput {
    static final String MOB_FOLDER = "mob/";

    private final Map<AssetId, ItemAsset> items = new TreeMap<>();
    private final Map<AssetId, GuiAsset> guis = new TreeMap<>();
    private final Map<AssetId, BlockAsset> blocks = new TreeMap<>();
    private final Map<AssetId, ArmorAsset> armors = new TreeMap<>();
    private final Map<AssetId, Double> mobs = new TreeMap<>();
    private final Map<String, byte[]> textures = new TreeMap<>();
    private final Map<String, byte[]> raw = new TreeMap<>();
    private final PackReport report;
    private int replaced;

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

    /** 몹 모델은 mob/ 아래의 아이템으로 만들고, 화면에서 되돌릴 배율을 따로 기억함 */
    public void addMob(AssetId id, ItemAsset item, double scale) {
        if (add(item)) mobs.put(id, scale);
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

    /** 몹 ID와 모델을 원래 크기로 되돌릴 배율 */
    public Map<AssetId, Double> mobs() { return mobs; }

    public Map<String, byte[]> textures() { return textures; }

    public Map<String, byte[]> raw() { return raw; }

    /** 교체한 바닐라 텍스처 수 */
    public int replaced() { return replaced; }

    public PackReport report() { return report; }

    public boolean isEmpty() {
        return items.isEmpty() && guis.isEmpty() && blocks.isEmpty() && armors.isEmpty() && textures.isEmpty() && raw.isEmpty();
    }
}
