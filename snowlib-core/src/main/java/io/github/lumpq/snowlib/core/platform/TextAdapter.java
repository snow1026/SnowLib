package io.github.lumpq.snowlib.core.platform;

import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Team;

import java.util.List;

/** 모든 입력은 치환이 끝난 MiniMessage 문자열 */
public interface TextAdapter {
    void send(CommandSender sender, String mini);

    void actionBar(Player player, String mini);

    void title(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut);

    String legacy(String mini);

    String plain(String mini);

    void displayName(ItemMeta meta, String mini);

    void itemName(ItemMeta meta, String mini);

    void lore(ItemMeta meta, List<String> mini);

    /** 있던 설명 끝에 더함. 원래 줄은 그대로 둠 */
    void addLore(ItemMeta meta, List<String> mini);

    /** 설명의 앞 count줄을 지우고 그 자리에 넣음. 나머지 줄은 원래 형식 그대로 둠 */
    void replaceLore(ItemMeta meta, int count, List<String> mini);

    Inventory inventory(InventoryHolder holder, int size, String mini);

    Inventory inventory(InventoryHolder holder, InventoryType type, String mini);

    String json(String mini);

    void customName(Entity entity, String mini);

    void display(TextDisplay display, String mini);

    Bar bossBar(Player player);

    /** 사이드바용 objective. 스코어보드를 지원하지 않는 서버에서는 null */
    Objective sidebar(String mini);

    void sidebarTitle(Objective objective, String mini);

    void prefix(Team team, String mini);

    InventoryView anvil(Player player, String mini);

    /** 플레이어 한 명에게 보이는 보스바 */
    interface Bar {
        void update(String mini, float progress, BarColor color, BarStyle style);

        void remove();
    }
}
