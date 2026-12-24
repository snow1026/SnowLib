package io.github.lumpq.snowlib.nms.v1_21_r2.item;

import io.github.lumpq.snowlib.core.version.item.BaselineItemBridge;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

public final class ItemComponents extends BaselineItemBridge {
    @Override
    public void customModelData(ItemMeta meta, float[] values) {
        meta.setCustomModelData(values.length == 0 ? null : (int) values[0]);
    }

    @Override public void itemModel(ItemMeta meta, NamespacedKey key) { meta.setItemModel(key); }

    @Override public void tooltipStyle(ItemMeta meta, NamespacedKey key) { meta.setTooltipStyle(key); }

    @Override public void enchantable(ItemMeta meta, int value) { meta.setEnchantable(value); }

    @Override public void glider(ItemMeta meta, boolean value) { meta.setGlider(value); }
}
