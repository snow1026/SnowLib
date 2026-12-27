package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.pack.engine.CustomBlockAsset;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** 노트블록을 캐는 속도를 새 블록의 단단함에 맞게 바꿈. 클라이언트도 같은 속성을 쓰므로 금 가는 모습이 어긋나지 않음 */
public final class Digging {
    private static final NamespacedKey KEY = Objects.requireNonNull(NamespacedKey.fromString("snowlib:custom_block_hardness"));
    private static final double NOTE_BLOCK = 0.8;
    private static final List<List<String>> TIERS = List.of(List.of("WOODEN", "GOLDEN"), List.of("STONE", "COPPER"), List.of("IRON"),
            List.of("DIAMOND"), List.of("NETHERITE"));

    private Digging() {}

    /** 이 도구로 캐면 아이템이 나오는지 */
    public static boolean harvests(CustomBlockAsset.Settings block, Material tool) {
        if (!block.requireTool()) return true;
        return matches(block, tool) && (block.tier() == null || rank(tool.name()) >= rank(block.tier().toUpperCase(Locale.ROOT) + "_"));
    }

    /**
     * 노트블록을 캘 때의 속도에 곱할 값.
     *
     * @param bonus 효율 인챈트가 더하는 속도. 알맞은 도구에만 적용됨
     */
    public static double multiplier(CustomBlockAsset.Settings block, Material tool, double bonus) {
        double hardness = block.hardness() == null ? NOTE_BLOCK : block.hardness();
        if (block.tools().isEmpty()) return NOTE_BLOCK / hardness;
        double wanted = matches(block, tool) ? speed(tool.name(), bonus) : 1;
        double current = tool.name().endsWith("_AXE") ? speed(tool.name(), bonus) : 1;
        return wanted / current * NOTE_BLOCK / hardness * (harvests(block, tool) ? 1 : 0.3);
    }

    /** 블록을 치기 시작할 때마다 호출. null이면 원래 속도로 되돌림 */
    public static void apply(Player player, CustomBlockAsset.Settings block) {
        Attribute attribute = SnowImpl.get().lookup().attribute("block_break_speed").orElse(null);
        AttributeInstance speed = attribute == null ? null : player.getAttribute(attribute);
        if (speed == null) return;
        for (AttributeModifier modifier : List.copyOf(speed.getModifiers())) {
            if (KEY.equals(modifier.getKey())) speed.removeModifier(modifier);
        }
        if (block == null || block.hardness() == null && block.tools().isEmpty()) return;
        ItemStack tool = player.getInventory().getItemInMainHand();
        int efficiency = tool.getEnchantmentLevel(Enchantment.EFFICIENCY);
        double multiplier = multiplier(block, tool.getType(), efficiency > 0 ? efficiency * efficiency + 1 : 0);
        speed.addModifier(new AttributeModifier(KEY, Math.min(multiplier, 1000) - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
    }

    private static boolean matches(CustomBlockAsset.Settings block, Material tool) {
        String name = tool.name().toLowerCase(Locale.ROOT);
        return block.tools().stream().anyMatch(wanted -> name.equals(wanted) || name.endsWith("_" + wanted));
    }

    private static double speed(String tool, double bonus) {
        double speed = tool.startsWith("GOLDEN_") ? 12 : tool.startsWith("COPPER_") ? 5 : switch (rank(tool)) {
            case 0 -> 2;
            case 1 -> 4;
            case 2 -> 6;
            case 3 -> 8;
            case 4 -> 9;
            default -> 1.5; // 가위처럼 등급이 없는 도구
        };
        return speed + bonus;
    }

    private static int rank(String tool) {
        for (int i = 0; i < TIERS.size(); i++) {
            for (String prefix : TIERS.get(i)) if (tool.startsWith(prefix + "_")) return i;
        }
        return -1;
    }
}
