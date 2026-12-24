package io.github.lumpq.snowlib.core.version.inventory;

import org.bukkit.entity.Player;

public interface InventoryBridge {
    /** 열려 있는 창의 제목을 다시 열지 않고 바꿈. 지원하지 않거나 열린 창이 없으면 false */
    boolean updateTitle(Player player, String componentJson);
}
