package io.github.lumpq.snowlib.core.version.item;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 모든 버전에서 되는 것만 쓰는 기본 구현. 지원하지 않는 기능은 한 번 경고하고 무시 */
public class BaselineItemBridge implements ItemBridge {
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    protected void unsupported(String feature) {
        if (warned.add(feature)) {
            Bukkit.getLogger().warning("[SnowLibrary] 이 서버 버전은 " + feature + "을(를) 지원하지 않아 무시합니다.");
        }
    }

    @Override public void customModelData(ItemMeta meta, float[] values) { unsupported("custom_model_data"); }

    @Override public void customModelDataStrings(ItemMeta meta, String[] values) { unsupported("custom_model_data(strings)"); }

    @Override public void itemModel(ItemMeta meta, NamespacedKey key) { unsupported("item_model"); }

    @Override public void armor(ItemMeta meta, EquipmentSlot slot, NamespacedKey asset) { unsupported("equippable"); }

    @Override public void tooltipStyle(ItemMeta meta, NamespacedKey key) { unsupported("tooltip_style"); }

    @Override public void enchantable(ItemMeta meta, int value) { unsupported("enchantable"); }

    @Override public void glider(ItemMeta meta, boolean value) { unsupported("glider"); }
}
