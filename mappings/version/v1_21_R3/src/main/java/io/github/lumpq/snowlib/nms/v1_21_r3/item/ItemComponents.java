package io.github.lumpq.snowlib.nms.v1_21_r3.item;

import io.github.lumpq.snowlib.core.version.item.BaselineItemBridge;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.inventory.meta.components.EquippableComponent;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("UnstableApiUsage")
public final class ItemComponents extends BaselineItemBridge {
    @Override
    public void customModelData(ItemMeta meta, float[] values) {
        CustomModelDataComponent component = meta.getCustomModelDataComponent();
        List<Float> list = new ArrayList<>();
        for (float value : values) list.add(value);
        component.setFloats(list);
        meta.setCustomModelDataComponent(component);
    }

    @Override
    public void customModelDataStrings(ItemMeta meta, String[] values) {
        CustomModelDataComponent component = meta.getCustomModelDataComponent();
        component.setStrings(List.of(values));
        meta.setCustomModelDataComponent(component);
    }

    @Override public void itemModel(ItemMeta meta, NamespacedKey key) { meta.setItemModel(key); }

    @Override
    public void armor(ItemMeta meta, EquipmentSlot slot, NamespacedKey asset) {
        EquippableComponent component = meta.getEquippable();
        component.setSlot(slot);
        component.setModel(asset);
        meta.setEquippable(component);
    }

    @Override public void tooltipStyle(ItemMeta meta, NamespacedKey key) { meta.setTooltipStyle(key); }

    @Override public void enchantable(ItemMeta meta, int value) { meta.setEnchantable(value); }

    @Override public void glider(ItemMeta meta, boolean value) { meta.setGlider(value); }
}
