package io.github.lumpq.snowlib.player;

import io.github.lumpq.snowlib.combat.Combat;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 플레이어의 인벤토리, 체력, 경험치, 위치를 담아 두었다가 되돌립니다. 미니게임에 들어갈 때 씁니다.
 *
 * <pre>{@code
 * Snapshot before = Snapshot.of(player);
 * Snapshot.clear(player);               // 빈 상태로 게임 시작
 * ...
 * before.restore(player);               // 원래대로
 * }</pre>
 *
 * <p>서버가 갑자기 꺼져도 잃지 않으려면 {@link #save()}한 글을 데이터베이스에 저장하고, 다시 접속했을 때 {@link #load(String)}로 되돌리세요.
 */
public final class Snapshot {
    /** 골라서 되돌릴 수 있는 부분입니다. */
    public enum Part {
        /** 인벤토리와 갑옷, 손에 든 칸 */
        INVENTORY,
        /** 엔더 상자 */
        ENDER_CHEST,
        /** 체력과 흡수 */
        HEALTH,
        /** 배고픔 */
        FOOD,
        /** 경험치 */
        EXPERIENCE,
        /** 포션 효과와 불 */
        EFFECTS,
        /** 게임 모드와 비행 */
        GAME_MODE
    }

    private final YamlConfiguration data;

    private Snapshot(YamlConfiguration data) {
        this.data = data;
    }

    /**
     * 지금 상태를 담습니다. 플레이어는 바뀌지 않습니다.
     *
     * @param player 플레이어
     * @return 담은 상태
     */
    public static Snapshot of(Player player) {
        YamlConfiguration data = new YamlConfiguration();
        ItemStack[] items = player.getInventory().getContents();
        for (int i = 0; i < items.length; i++) if (!Items.isEmpty(items[i])) data.set("items." + i, items[i].clone());
        data.set("has-ender", true); // 예전에 저장한 글로 엔더 상자를 비우지 않게 함
        ItemStack[] ender = player.getEnderChest().getContents();
        for (int i = 0; i < ender.length; i++) if (!Items.isEmpty(ender[i])) data.set("ender." + i, ender[i].clone());
        data.set("held", player.getInventory().getHeldItemSlot());
        data.set("health", player.getHealth());
        data.set("absorption", player.getAbsorptionAmount());
        data.set("food", player.getFoodLevel());
        data.set("saturation", player.getSaturation());
        data.set("exhaustion", player.getExhaustion());
        data.set("level", player.getLevel());
        data.set("exp", player.getExp());
        data.set("fire", player.getFireTicks());
        data.set("mode", player.getGameMode().name());
        data.set("fly", player.getAllowFlight());
        data.set("flying", player.isFlying());
        data.set("effects", new ArrayList<>(player.getActivePotionEffects()));
        data.set("location", player.getLocation());
        return new Snapshot(data);
    }

    /**
     * 인벤토리와 효과를 비우고 체력과 배고픔을 채웁니다.
     *
     * @param player 플레이어
     */
    public static void clear(Player player) {
        player.closeInventory();
        player.getInventory().clear();
        player.setItemOnCursor(null);
        for (PotionEffect effect : List.copyOf(player.getActivePotionEffects())) player.removePotionEffect(effect.getType());
        player.setAbsorptionAmount(0);
        player.setFireTicks(0);
        player.setFoodLevel(20);
        player.setSaturation(5);
        player.setExhaustion(0);
        player.setLevel(0);
        player.setExp(0);
        player.setFallDistance(0);
        if (!player.isDead()) player.setHealth(Combat.maxHealth(player));
    }

    /**
     * 담을 때의 상태로 되돌립니다. 위치는 되돌리지 않으므로 필요하면 {@link #location()}으로 옮기세요.
     *
     * @param player 플레이어
     */
    public void restore(Player player) {
        clear(player);
        restore(player, EnumSet.complementOf(EnumSet.of(Part.ENDER_CHEST)));
    }

    /**
     * 정한 부분만 담을 때의 상태로 되돌리고 나머지는 그대로 둡니다.
     *
     * @param player 플레이어
     * @param parts 되돌릴 부분
     */
    public void restore(Player player, Set<Part> parts) {
        if (parts.contains(Part.INVENTORY)) {
            player.getInventory().setContents(items("items", player.getInventory().getContents().length));
            player.getInventory().setHeldItemSlot(data.getInt("held"));
        }
        if (parts.contains(Part.ENDER_CHEST) && data.getBoolean("has-ender")) player.getEnderChest().setContents(items("ender", player.getEnderChest().getSize()));
        if (parts.contains(Part.EFFECTS)) {
            for (PotionEffect effect : List.copyOf(player.getActivePotionEffects())) player.removePotionEffect(effect.getType());
            for (Object effect : data.getList("effects", List.of())) if (effect instanceof PotionEffect potion) player.addPotionEffect(potion);
            player.setFireTicks(data.getInt("fire"));
        }
        if (parts.contains(Part.GAME_MODE)) {
            player.setGameMode(GameMode.valueOf(data.getString("mode", "SURVIVAL")));
            player.setAllowFlight(data.getBoolean("fly"));
            player.setFlying(data.getBoolean("fly") && data.getBoolean("flying"));
        }
        if (parts.contains(Part.FOOD)) {
            player.setFoodLevel(data.getInt("food"));
            player.setSaturation((float) data.getDouble("saturation"));
            player.setExhaustion((float) data.getDouble("exhaustion"));
        }
        if (parts.contains(Part.EXPERIENCE)) {
            player.setLevel(data.getInt("level"));
            player.setExp((float) Math.clamp(data.getDouble("exp"), 0, 1));
        }
        if (parts.contains(Part.HEALTH)) {
            if (!player.isDead()) player.setHealth(Math.clamp(data.getDouble("health"), 0.5, Combat.maxHealth(player)));
            player.setAbsorptionAmount(Math.max(0, data.getDouble("absorption"))); // 흡수 효과가 최대치를 정하므로 효과 뒤에
        }
        player.updateInventory();
    }

    private ItemStack[] items(String path, int size) {
        ItemStack[] items = new ItemStack[size];
        var saved = data.getConfigurationSection(path);
        if (saved == null) return items;
        for (String key : saved.getKeys(false)) {
            int slot = Integer.parseInt(key);
            ItemStack item = saved.getItemStack(key);
            if (item != null && slot < size) items[slot] = item.clone();
        }
        return items;
    }

    /** {@return 담을 때의 위치; 월드가 없어졌으면 {@code null}} */
    public Location location() {
        Location at = data.getLocation("location");
        return at == null || !at.isWorldLoaded() ? null : at.clone();
    }

    /** {@return 담은 아이템. 칸 번호마다의 복사본} */
    public Map<Integer, ItemStack> items() {
        Map<Integer, ItemStack> result = new java.util.TreeMap<>();
        var saved = data.getConfigurationSection("items");
        if (saved != null) for (String key : saved.getKeys(false)) if (saved.getItemStack(key) instanceof ItemStack item) result.put(Integer.parseInt(key), item.clone());
        return result;
    }

    /** {@return {@link #load}로 읽을 수 있는 글} */
    public String save() { return data.saveToString(); }

    /**
     * 저장한 글을 읽습니다.
     *
     * @param text {@link #save()}의 결과
     * @return 담은 상태
     * @throws IllegalArgumentException 읽을 수 없는 글인 경우
     */
    public static Snapshot load(String text) {
        YamlConfiguration data = new YamlConfiguration();
        try {
            data.loadFromString(text);
        } catch (InvalidConfigurationException e) {
            throw new IllegalArgumentException("플레이어 상태를 읽을 수 없습니다.", e);
        }
        return new Snapshot(data);
    }
}
