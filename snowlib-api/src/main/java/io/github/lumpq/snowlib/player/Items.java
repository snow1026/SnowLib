package io.github.lumpq.snowlib.player;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * 인벤토리의 아이템을 세고, 빼고, 넣습니다. 바닐라 재료와 커스텀 ID를 같은 방법으로 다룹니다.
 *
 * <pre>{@code
 * if (Items.take(player.getInventory(), Items.is("myplugin:ruby"), 3)) giveReward(player);
 * Items.give(player, "diamond", 5);      // 자리가 없으면 발밑에 떨어짐
 * }</pre>
 */
public final class Items {
    private Items() {}

    /**
     * ID로 같은 아이템인지 확인하는 조건을 만듭니다. 바닐라 이름은 커스텀 아이템과 구분하므로 이름을 바꾼 재료로 속일 수 없습니다.
     *
     * @param id {@code diamond}, {@code minecraft:diamond}, {@code myplugin:ruby}
     * @return 조건
     */
    public static Predicate<ItemStack> is(String id) {
        String wanted = id.toLowerCase(Locale.ROOT);
        NamespacedKey key = NamespacedKey.fromString(wanted);
        Material material = key != null && key.getNamespace().equals(NamespacedKey.MINECRAFT) ? Material.matchMaterial(wanted) : null;
        return item -> {
            if (item == null || item.getType().isAir()) return false;
            String custom = SnowItem.idOf(item);
            return custom != null ? custom.equals(wanted) || wanted.indexOf(':') < 0 && custom.equals("snowlib:" + wanted) : material != null && item.getType() == material;
        };
    }

    /**
     * 개수가 달라도 같은 아이템인지 확인하는 조건을 만듭니다.
     *
     * @param sample 비교할 아이템
     * @return 조건
     */
    public static Predicate<ItemStack> like(ItemStack sample) {
        ItemStack copy = sample.clone();
        return item -> item != null && item.isSimilar(copy);
    }

    /**
     * ID로 아이템을 만듭니다.
     *
     * @param id 바닐라 이름이나 커스텀 ID
     * @param amount 개수
     * @param viewer 이름과 설명의 치환자에 쓸 플레이어; {@code null} 가능
     * @return 새 아이템
     * @throws IllegalArgumentException 없는 아이템인 경우
     */
    public static ItemStack of(String id, int amount, Player viewer) {
        return SnowProvider.get().content().item(id, amount, viewer).orElseThrow(() -> new IllegalArgumentException("없는 아이템: " + id));
    }

    /**
     * 조건에 맞는 아이템을 셉니다. 플레이어 인벤토리면 갑옷과 왼손은 세지 않습니다.
     *
     * @param inventory 인벤토리
     * @param match 조건
     * @return 모두 더한 개수
     */
    public static int count(Inventory inventory, Predicate<ItemStack> match) {
        int count = 0;
        for (ItemStack item : inventory.getStorageContents()) if (item != null && match.test(item)) count += item.getAmount();
        return count;
    }

    /**
     * 조건에 맞는 아이템을 정한 개수만큼 뺍니다. 모자라면 하나도 빼지 않습니다.
     *
     * @param inventory 인벤토리
     * @param match 조건
     * @param amount 뺄 개수
     * @return 모두 뺐으면 {@code true}
     */
    public static boolean take(Inventory inventory, Predicate<ItemStack> match, int amount) {
        if (count(inventory, match) < amount) return false;
        ItemStack[] items = inventory.getStorageContents();
        int left = amount;
        for (int i = 0; i < items.length && left > 0; i++) {
            if (items[i] == null || !match.test(items[i])) continue;
            int used = Math.min(left, items[i].getAmount());
            left -= used;
            if (used == items[i].getAmount()) items[i] = null;
            else items[i].setAmount(items[i].getAmount() - used);
        }
        inventory.setStorageContents(items);
        return true;
    }

    /**
     * 더 넣을 수 있는 개수를 셉니다.
     *
     * @param inventory 인벤토리
     * @param item 넣을 아이템
     * @return 들어갈 수 있는 개수
     */
    public static int space(Inventory inventory, ItemStack item) {
        int space = 0;
        for (ItemStack old : inventory.getStorageContents()) {
            if (old == null || old.getType().isAir()) space += item.getMaxStackSize();
            else if (old.isSimilar(item)) space += Math.max(0, item.getMaxStackSize() - old.getAmount());
        }
        return space;
    }

    /**
     * 아이템을 주고, 자리가 없으면 발밑에 떨어뜨립니다.
     *
     * @param player 플레이어
     * @param items 줄 아이템. 최대 묶음보다 많아도 됨
     */
    public static void give(Player player, ItemStack... items) {
        for (ItemStack item : items) {
            if (item == null || item.getType().isAir()) continue;
            int left = item.getAmount();
            while (left > 0) { // 100개처럼 한 묶음을 넘는 개수를 나눔
                ItemStack part = item.clone();
                part.setAmount(Math.min(left, Math.max(1, item.getMaxStackSize())));
                left -= part.getAmount();
                if (player.isDead()) { // 죽은 플레이어의 인벤토리에 넣으면 부활하면서 사라짐
                    player.getWorld().dropItem(player.getLocation(), part);
                    continue;
                }
                for (ItemStack rest : player.getInventory().addItem(part).values()) player.getWorld().dropItem(player.getLocation(), rest);
            }
        }
    }

    /**
     * ID로 아이템을 주고, 자리가 없으면 발밑에 떨어뜨립니다.
     *
     * @param player 플레이어
     * @param id 바닐라 이름이나 커스텀 ID
     * @param amount 개수
     */
    public static void give(Player player, String id, int amount) {
        ItemStack one = of(id, 1, player);
        one.setAmount(amount);
        give(player, one);
    }

    /**
     * 손대지 않은 아이템만 고르는 조건을 만듭니다. 이름을 짓거나 인챈트하거나 강화한 것은 빠지므로 팔기와 제출에 씁니다.
     *
     * @param id 바닐라 이름이나 커스텀 ID
     * @return 조건
     */
    public static Predicate<ItemStack> plain(String id) {
        Predicate<ItemStack> same = is(id);
        return item -> {
            if (!same.test(item)) return false;
            if (!io.github.lumpq.snowlib.system.CustomEnchant.of(item).isEmpty()) return false;
            io.github.lumpq.snowlib.system.ItemData data = io.github.lumpq.snowlib.system.ItemData.of(item);
            return data != null ? data.level() == 0 && data.gems().stream().allMatch(java.util.Objects::isNull) : of(id, 1, null).isSimilar(item);
        };
    }

    /**
     * 같은 아이템끼리 합치고 종류와 이름 순서로 정리합니다. 플레이어 인벤토리면 핫바는 건드리지 않습니다.
     *
     * @param inventory 인벤토리
     */
    public static void sort(Inventory inventory) {
        int from = inventory instanceof org.bukkit.inventory.PlayerInventory ? 9 : 0;
        ItemStack[] items = inventory.getStorageContents();
        Inventory work = org.bukkit.Bukkit.createInventory(null, 54);
        for (int i = from; i < items.length; i++) if (items[i] != null) work.addItem(items[i].clone());
        List<ItemStack> sorted = new java.util.ArrayList<>(java.util.Arrays.stream(work.getContents()).filter(java.util.Objects::nonNull).toList());
        sorted.sort(Comparator.comparing((ItemStack item) -> item.getType().name()).thenComparing(item -> String.valueOf(SnowItem.idOf(item))).thenComparing(item -> -item.getAmount()));
        if (sorted.size() > items.length - from) return; // 최대 묶음보다 많이 겹쳐 둔 아이템이 있어 다시 담을 수 없는 경우
        for (int i = from; i < items.length; i++) items[i] = i - from < sorted.size() ? sorted.get(i - from) : null;
        inventory.setStorageContents(items);
    }

    /**
     * 비었는지 확인합니다.
     *
     * @param item 아이템; {@code null} 가능
     * @return 없거나 공기이거나 0개면 {@code true}
     */
    public static boolean isEmpty(ItemStack item) { return item == null || item.getType().isAir() || item.getAmount() <= 0; }
}
