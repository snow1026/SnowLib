package io.github.lumpq.snowlib.core.version.item;

import java.util.function.IntSupplier;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

/** 서버 버전에 따라 있거나 없거나 방식이 다른 ItemMeta 기능 */
public interface ItemBridge {
    void customModelData(ItemMeta meta, float[] values);

    void customModelDataStrings(ItemMeta meta, String[] values);

    void itemModel(ItemMeta meta, NamespacedKey key);

    /** 리소스팩 모델 적용. item_model이 없는 버전은 legacyId를 custom model data로 씀 */
    default void model(ItemMeta meta, NamespacedKey key, IntSupplier legacyId) {
        itemModel(meta, key);
    }

    void tooltipStyle(ItemMeta meta, NamespacedKey key);

    void enchantable(ItemMeta meta, int value);

    void glider(ItemMeta meta, boolean value);
}
