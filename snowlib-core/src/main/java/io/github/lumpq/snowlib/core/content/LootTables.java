package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Yaml.Range;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** 확률에 따라 아이템을 고름. weight를 적은 항목은 하나만 뽑고, 나머지는 저마다 확률로 나옴 */
final class LootTables implements Listener {
    /** 드롭 설정에서 테이블을 가리키는 앞부분 */
    static final String PREFIX = "loot:";
    private static final int DEPTH = 5; // 테이블이 서로를 가리켜도 멈추게 함

    /**
     * @param weight 0이면 chance로 나옴
     * @param bonus 행운과 약탈이 개수를 늘리는지
     */
    record Entry(String item, Range amount, double chance, double weight, boolean bonus, String condition) {}

    record Table(Range rolls, List<Entry> entries, String silkTouch, Range experience, Set<String> vanilla) {
        double weight() { return entries.stream().mapToDouble(Entry::weight).sum(); }
    }

    private final ContentImpl content;
    final Store<Table> store = new Store<>((name, section) -> parse(section));

    LootTables(ContentImpl content) {
        this.content = content;
    }

    private static Table parse(ConfigurationSection s) {
        List<Entry> entries = new ArrayList<>();
        for (ConfigurationSection e : Yaml.children(s, "entries").values()) {
            double weight = e.getDouble("weight");
            if (weight < 0) throw new IllegalArgumentException("weight는 0 이상이어야 합니다: " + weight);
            entries.add(new Entry(Yaml.required(e, "item"), Range.of(e, "amount", 1), Yaml.percent(e, "chance", 100), weight,
                    e.getBoolean("fortune") || e.getBoolean("looting"), e.getString("if")));
        }
        if (entries.isEmpty()) throw new IllegalArgumentException("entries에 아이템을 하나 이상 적으세요.");
        Set<String> vanilla = new HashSet<>();
        for (String key : Yaml.lines(s, "vanilla")) vanilla.add(key.contains(":") ? key : "minecraft:" + key);
        return new Table(Range.of(s, "rolls", 1), List.copyOf(entries), s.getString("silk-touch"), Range.of(s, "experience", 0), Set.copyOf(vanilla));
    }

    // ---- 뽑기 ----
    List<ItemStack> roll(Table table, Player player, ItemStack tool, int depth) {
        List<ItemStack> result = new ArrayList<>();
        if (table.silkTouch() != null && level(tool, Enchantment.SILK_TOUCH) > 0) {
            add(result, table.silkTouch(), 1, player, tool, depth);
            return result;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int bonus = Math.max(level(tool, Enchantment.FORTUNE), level(tool, Enchantment.LOOTING));
        for (int roll = table.rolls().pick(); roll > 0; roll--) {
            Entry chosen = null;
            double left = random.nextDouble(Math.max(table.weight(), 1e-9));
            for (Entry entry : table.entries()) {
                if (entry.weight() <= 0) {
                    if (random.nextDouble(100) < entry.chance()) drop(result, entry, bonus, player, tool, depth);
                } else if (chosen == null && (left -= entry.weight()) < 0) {
                    chosen = entry;
                }
            }
            if (chosen != null && random.nextDouble(100) < chosen.chance()) drop(result, chosen, bonus, player, tool, depth);
        }
        return result;
    }

    private void drop(List<ItemStack> result, Entry entry, int bonus, Player player, ItemStack tool, int depth) {
        if (entry.condition() != null && !Conditions.test(entry.condition(), new ActionContext(player, content.plugin(), null))) return;
        int amount = entry.amount().pick();
        // 바닐라 광석의 행운과 같은 계산
        if (entry.bonus() && bonus > 0) amount *= Math.max(0, ThreadLocalRandom.current().nextInt(bonus + 2) - 1) + 1;
        add(result, entry.item(), amount, player, tool, depth);
    }

    private void add(List<ItemStack> result, String item, int amount, Player player, ItemStack tool, int depth) {
        if (amount < 1) return;
        List<ItemStack> found = resolve(item, amount, player, tool, depth);
        if (found == null) content.plugin().getLogger().warning("드롭 테이블의 아이템을 찾을 수 없습니다: " + item);
        else result.addAll(found);
    }

    /** 아이템 ID나 loot:이름을 아이템으로 바꿈. 없으면 null */
    List<ItemStack> resolve(String text, int amount, Player player, ItemStack tool, int depth) {
        if (!text.startsWith(PREFIX)) return content.item(text, amount, player).map(List::of).orElse(null);
        Table table = table(text);
        if (table == null || depth >= DEPTH) return table == null ? null : List.of();
        List<ItemStack> result = new ArrayList<>();
        for (int i = 0; i < amount; i++) result.addAll(roll(table, player, tool, depth + 1));
        return result;
    }

    /** loot:이름이 가리키는 테이블. 아니거나 없으면 null */
    Table table(String text) { return text != null && text.startsWith(PREFIX) ? store.get(content.id(text.substring(PREFIX.length()))) : null; }

    private static int level(ItemStack tool, Enchantment enchantment) { return tool == null || tool.getType().isAir() ? 0 : tool.getEnchantmentLevel(enchantment); }

    // ---- 바닐라 상자 ----
    @EventHandler(ignoreCancelled = true)
    public void onGenerate(LootGenerateEvent event) {
        String key = event.getLootTable().getKey().toString();
        store.forEach((id, table) -> {
            if (!table.vanilla().contains(key)) return;
            List<ItemStack> loot = new ArrayList<>(event.getLoot());
            loot.addAll(roll(table, event.getEntity() instanceof Player player ? player : null, null, 0));
            event.setLoot(loot);
        });
    }
}
