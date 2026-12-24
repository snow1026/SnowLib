package io.github.lumpq.snowlib.nms.v1_21_r2;

import io.github.lumpq.snowlib.core.version.VersionBridge;
import io.github.lumpq.snowlib.core.version.VersionContext;
import io.github.lumpq.snowlib.core.version.VersionProvider;
import io.github.lumpq.snowlib.nms.v1_21_r2.inventory.InventoryTitle;
import io.github.lumpq.snowlib.nms.v1_21_r2.item.ItemComponents;
import io.github.lumpq.snowlib.nms.v1_21_r2.registry.GameRegistries;

public final class NmsProvider implements VersionProvider {
    @Override
    public VersionBridge create(VersionContext context) {
        VersionBridge.Builder builder = VersionBridge.builder("v1_21_R2").items(new ItemComponents()).registries(new GameRegistries());
        if (context.mojangMapped()) {
            builder.inventory(new InventoryTitle());
        }
        return builder.build();
    }
}
