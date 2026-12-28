package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.system.ItemData;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** 손에 든 아이템을 강화하는 창. 아이템은 손에 둔 채 보여 주기만 하므로 창을 닫아도 잃지 않음 */
final class UpgradeScreen {
    private final Systems systems;
    private final ItemTraits traits;
    private boolean protect;
    private String last = "";

    UpgradeScreen(Systems systems, ItemTraits traits) {
        this.systems = systems;
        this.traits = traits;
    }

    void open(Player player) {
        SnowGui.of(systems.plugin(), "<dark_gray>강화").rows(3).fill(SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" "))
                .dynamic(10, viewer -> {
                    ItemStack item = viewer.getInventory().getItemInMainHand();
                    return item.getType().isAir() ? SnowItem.of(Material.BARRIER).name("<red>강화할 아이템을 손에 드세요") : SnowItem.of(item);
                }, null)
                .dynamic(12, this::cost, null)
                .dynamic(13, this::button, click -> {
                    ItemData.UpgradeResult result = traits.upgrade(click.player(), protect);
                    last = switch (result) {
                        case SUCCESS -> "<green>성공했습니다!";
                        case FAILED -> "<gray>실패했습니다";
                        case PROTECTED -> "<aqua>실패했지만 보호되었습니다";
                        case DOWNGRADED -> "<red>실패해 단계가 내려갔습니다";
                        case DESTROYED -> "<dark_red>실패해 아이템이 부서졌습니다";
                        case COST -> "<red>재화나 재료가 부족합니다";
                        case MAXED -> "<gray>이미 최대 단계입니다";
                        case CANCELLED -> "<red>지금은 강화할 수 없습니다";
                        case UNSUPPORTED -> "<red>강화할 수 있는 아이템을 하나만 드세요";
                    };
                    click.player().playSound(click.player().getLocation(), switch (result) {
                        case SUCCESS -> Sound.BLOCK_ANVIL_USE;
                        case DESTROYED -> Sound.ENTITY_ITEM_BREAK;
                        case FAILED, DOWNGRADED, PROTECTED -> Sound.BLOCK_FIRE_EXTINGUISH;
                        default -> Sound.ENTITY_VILLAGER_NO;
                    }, 0.8f, 1);
                    click.refresh();
                })
                .dynamic(14, this::shield, click -> {
                    protect = !protect;
                    click.refresh();
                })
                .dynamic(16, this::preview, null)
                .open(player);
    }

    private ItemData.UpgradeInfo info(Player player) { return traits.upgradeInfo(player, player.getInventory().getItemInMainHand()); }

    private SnowItem cost(Player player) {
        ItemData.UpgradeInfo info = info(player);
        if (info == null || info.level() >= info.max()) return SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" ");
        List<String> lines = new ArrayList<>();
        info.currencies().forEach((id, amount) -> {
            Currency currency = systems.entry(Currency.class, id);
            lines.add((currency.balance(player) >= amount ? "<green>✔ " : "<red>✘ ") + "<reset>" + currency.displayName() + " <white>" + currency.format(amount));
        });
        ItemStack self = player.getInventory().getItemInMainHand();
        info.items().forEach((id, amount) -> {
            int have = Items.count(player.getInventory(), item -> Items.is(id).test(item) && !item.equals(self));
            lines.add((have >= amount ? "<green>✔ " : "<red>✘ ") + "<white>" + name(id, player) + " " + have + "/" + amount);
        });
        if (lines.isEmpty()) lines.add("<gray>무료");
        return SnowItem.of(Material.GOLD_INGOT).name("<yellow>비용").lore(lines.toArray(String[]::new)).hideAll();
    }

    private static String name(String id, Player player) {
        ItemStack item = Items.of(id, 1, player);
        if (item == null) return id;
        String translated = "<lang:" + item.getType().getTranslationKey() + ">";
        return id.contains(":") && !id.startsWith("minecraft:") ? id.substring(id.indexOf(':') + 1) : translated;
    }

    private SnowItem button(Player player) {
        ItemData.UpgradeInfo info = info(player);
        SnowItem button = SnowItem.of(Material.ANVIL).hideAll();
        if (info == null) return button.name("<red>강화할 수 없는 아이템입니다").lore(last);
        if (info.level() >= info.max()) return button.name("<gold>최대 단계입니다").lore(last);
        List<String> lines = new ArrayList<>(List.of("<gray>성공 확률 <white>" + Stats.number(info.chance(), info.chance() == Math.rint(info.chance()) ? 0 : 1) + "%"));
        if (info.fails() > 0) lines.add("<gray>이어서 실패 <white>" + info.fails() + "번" + (info.guaranteed() > 0 ? " <gray>(" + info.guaranteed() + "번째는 반드시 성공)" : ""));
        lines.add(switch (protect && info.protect() != null ? ItemData.UpgradeResult.FAILED : info.onFail()) {
            case DESTROYED -> "<dark_red>실패하면 부서집니다";
            case DOWNGRADED -> "<red>실패하면 한 단계 내려갑니다";
            default -> "<gray>실패해도 그대로입니다";
        });
        if (!last.isEmpty()) lines.addAll(List.of("", last));
        return button.name("<yellow>+" + info.level() + " → +" + (info.level() + 1) + " 강화하기").lore(lines.toArray(String[]::new));
    }

    private SnowItem shield(Player player) {
        ItemData.UpgradeInfo info = info(player);
        if (info == null || info.protect() == null || info.onFail() == ItemData.UpgradeResult.FAILED) return SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" ");
        int have = Items.count(player.getInventory(), Items.is(info.protect()));
        ItemStack icon = Items.of(info.protect(), 1, player);
        return SnowItem.of(icon == null ? new ItemStack(Material.SHIELD) : icon).lore((protect ? "<green>사용함" : "<gray>사용하지 않음") + " <dark_gray>(클릭해서 바꾸기)", "<gray>실패해도 단계와 아이템을 지킵니다",
                "<gray>가진 수 <white>" + have).glint(protect);
    }

    private SnowItem preview(Player player) {
        ItemData.UpgradeInfo info = info(player);
        if (info == null || info.level() >= info.max()) return SnowItem.of(Material.GRAY_STAINED_GLASS_PANE).name(" ");
        ItemStack item = player.getInventory().getItemInMainHand();
        return SnowItem.of(traits.read(item).level(info.level() + 1).apply(item)).addLore("", "<dark_gray>성공했을 때의 모습");
    }
}
