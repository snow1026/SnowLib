package io.github.lumpq.snowlib.nms.v1_21_r1.item;

import io.github.lumpq.snowlib.core.version.item.BaselineItemBridge;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.function.IntSupplier;

public final class ItemComponents extends BaselineItemBridge {
    @Override
    public void customModelData(ItemMeta meta, float[] values) {
        meta.setCustomModelData(values.length == 0 ? null : (int) values[0]);
    }

    @Override
    public void model(ItemMeta meta, NamespacedKey key, IntSupplier legacyId) {
        meta.setCustomModelData(legacyId.getAsInt());
    }
}
