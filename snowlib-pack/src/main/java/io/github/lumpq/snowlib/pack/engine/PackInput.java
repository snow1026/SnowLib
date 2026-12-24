package io.github.lumpq.snowlib.pack.engine;

import java.util.Map;
import java.util.TreeMap;

/** 폴더와 API에서 모은 원본. 먼저 들어온 쪽이 우선함 */
public final class PackInput {
    private final Map<AssetId, ItemAsset> items = new TreeMap<>();
    private final Map<AssetId, GuiAsset> guis = new TreeMap<>();
    private final Map<String, byte[]> raw = new TreeMap<>();
    private final PackReport report;

    public PackInput(PackReport report) {
        this.report = report;
    }

    public void add(ItemAsset item) {
        ItemAsset old = items.get(item.id());
        if (old != null && !(old.textureOnly() && !item.textureOnly())) {
            if (!item.textureOnly()) duplicate(item.origin(), item.id(), old.origin());
            return;
        }
        items.put(item.id(), item);
    }

    public void add(GuiAsset gui) {
        GuiAsset old = guis.putIfAbsent(gui.id(), gui);
        if (old != null) duplicate(gui.origin(), gui.id(), old.origin());
    }

    public void addRaw(String path, byte[] data) { raw.put(path, data); }

    private void duplicate(String origin, AssetId id, String first) {
        report.warn(origin, "'" + id + "'가 이미 있어 건너뜁니다 (사용한 파일: " + first + ")");
    }

    public Map<AssetId, ItemAsset> items() { return items; }

    public Map<AssetId, GuiAsset> guis() { return guis; }

    public Map<String, byte[]> raw() { return raw; }

    public PackReport report() { return report; }

    public boolean isEmpty() { return items.isEmpty() && guis.isEmpty() && raw.isEmpty(); }
}
