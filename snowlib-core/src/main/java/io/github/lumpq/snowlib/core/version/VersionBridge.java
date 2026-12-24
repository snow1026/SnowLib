package io.github.lumpq.snowlib.core.version;

import io.github.lumpq.snowlib.core.version.inventory.InventoryBridge;
import io.github.lumpq.snowlib.core.version.inventory.NoopInventoryBridge;
import io.github.lumpq.snowlib.core.version.item.BaselineItemBridge;
import io.github.lumpq.snowlib.core.version.item.ItemBridge;
import io.github.lumpq.snowlib.core.version.registry.BaselineRegistryBridge;
import io.github.lumpq.snowlib.core.version.registry.RegistryBridge;

/** 버전별로 달라지는 기능 묶음. 모듈이 지정하지 않은 기능은 기본 구현이 채워짐 */
public record VersionBridge(String id, InventoryBridge inventory, ItemBridge items, RegistryBridge registries) {
    public static Builder builder(String id) {
        return new Builder(id);
    }

    public static VersionBridge baseline() {
        return builder("baseline").build();
    }

    public static final class Builder {
        private final String id;
        private InventoryBridge inventory = new NoopInventoryBridge();
        private ItemBridge items = new BaselineItemBridge();
        private RegistryBridge registries = new BaselineRegistryBridge();

        private Builder(String id) {
            this.id = id;
        }

        public Builder inventory(InventoryBridge value) { inventory = value; return this; }

        public Builder items(ItemBridge value) { items = value; return this; }

        public Builder registries(RegistryBridge value) { registries = value; return this; }

        public VersionBridge build() {
            return new VersionBridge(id, inventory, items, registries);
        }
    }
}
