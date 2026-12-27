package io.github.lumpq.snowlib.core.system;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.content.CustomItemUseEvent;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** 커스텀 아이템의 능력치, 무작위 옵션, 강화, 보석 */
public final class ItemTraits implements ItemDataAccess, Listener {
    private static final NamespacedKey DATA = Objects.requireNonNull(NamespacedKey.fromString("snowlib:item_data"));
    private static final Gson GSON = new Gson();
    private static final Set<String> KEYS = Set.of("stats", "abilities", "damage-type", "require", "equip", "tags", "affixes", "upgrade", "sockets", "gem", "require-text");

    /** 뽑힐 값. 최솟값과 최댓값이 정수면 정수로 나옴 */
    record Roll(String stat, double min, double max, String suffix, boolean whole) {
        String pick() {
            double value = min + ThreadLocalRandom.current().nextDouble() * (max - min);
            String number = whole ? String.valueOf(min + ThreadLocalRandom.current().nextLong((long) (max - min) + 1)).replaceAll("\\.0$", "") : Stats.number(value, 2);
            return suffix.equals("x") ? "x" + number : number + suffix;
        }
    }

    record Affix(String name, Set<String> pools, double weight, List<Roll> rolls) {}

    record Pool(String name, Yaml.Range count) {}

    record Upgrade(int max, Map<String, Formula> cost, Formula chance, String fail, Grants grants) {}

    record Definition(String name, List<String> lore, Grants grants, String damageType, String require, String requireText, List<String> equip, List<String> tags, List<Pool> pools, Upgrade upgrade,
                      List<String> sockets, List<String> gemFits, Grants gem) {}

    /** 아이템에 JSON으로 저장하는 형식 */
    private static final class Saved {
        int level;
        List<Entry> affixes = new ArrayList<>();
        List<String> gems = new ArrayList<>();
        Map<String, String> values = new LinkedHashMap<>();
    }

    private static final class Entry {
        String id;
        Map<String, String> stats = new LinkedHashMap<>();
    }

    private final Systems systems;
    private final Map<String, Definition> definitions = new ConcurrentHashMap<>();
    final Store<Affix> affixes = new Store<>((name, section) -> affix(section));

    ItemTraits(Systems systems) {
        this.systems = systems;
    }

    // ---- 정의 ----
    /** 아이템 yml에 이 클래스가 읽는 설정이 있을 때만 기억함 */
    public void define(String id, ConfigurationSection s) {
        if (!systems.enabled() || KEYS.stream().noneMatch(s::contains)) {
            definitions.remove(id);
            return;
        }
        definitions.put(id, parse(s));
    }

    public void forget(String id) { definitions.remove(id); }

    private Definition parse(ConfigurationSection s) {
        List<Pool> pools = new ArrayList<>();
        ConfigurationSection map = s.getConfigurationSection("affixes"); // {pool 이름: 1-3}
        if (map != null) for (String pool : map.getKeys(false)) pools.add(new Pool(pool, Yaml.Range.of(map, pool, 1)));
        Upgrade upgrade = null;
        ConfigurationSection up = s.getConfigurationSection("upgrade");
        if (up != null) {
            Map<String, Formula> cost = new LinkedHashMap<>();
            ConfigurationSection costs = up.getConfigurationSection("cost");
            if (costs != null) for (String key : costs.getKeys(false)) cost.put(key, systems.formula(String.valueOf(costs.get(key))));
            String fail = up.getString("fail", "keep");
            if (!Set.of("keep", "down", "destroy").contains(fail)) throw new IllegalArgumentException("upgrade의 fail은 keep, down, destroy 중에서 고르세요: " + fail);
            upgrade = new Upgrade(up.getInt("max", 10), cost, systems.formula(up.getString("chance", "100")), fail, Grants.of(systems, up));
        }
        List<String> sockets = s.isInt("sockets") ? Collections.nCopies(s.getInt("sockets"), "*") : Yaml.lines(s, "sockets");
        ConfigurationSection gem = s.getConfigurationSection("gem");
        return new Definition(s.getString("name", s.getString("item-name")), s.isList("lore") ? s.getStringList("lore") : List.of(), Grants.of(systems, s), s.getString("damage-type"),
                s.getString("require"), s.getString("require-text"), Yaml.lines(s, "equip"), Yaml.lines(s, "tags"), pools, upgrade, List.copyOf(sockets),
                gem == null ? null : gem.contains("fits") ? Yaml.lines(gem, "fits") : List.of("*"), gem == null ? Grants.NONE : Grants.of(systems, gem));
    }

    /** stats: {strength: [1, 5], crit: ["2%", "8%"]} */
    private static Affix affix(ConfigurationSection s) {
        List<Roll> rolls = new ArrayList<>();
        ConfigurationSection map = s.getConfigurationSection("stats");
        if (map == null) throw new IllegalArgumentException("stats에 능력치와 [최소, 최대]를 적으세요.");
        for (String stat : map.getKeys(false)) {
            List<?> range = map.isList(stat) ? map.getList(stat) : Collections.nCopies(2, map.get(stat));
            if (range == null || range.size() != 2) throw new IllegalArgumentException("stats의 " + stat + "은(는) [최소, 최대] 형식이어야 합니다.");
            String low = String.valueOf(range.get(0)).trim();
            String high = String.valueOf(range.get(1)).trim();
            String suffix = low.endsWith("%") ? "%" : low.startsWith("x") ? "x" : "";
            try {
                double min = Double.parseDouble(low.replaceAll("[%x+]", ""));
                double max = Double.parseDouble(high.replaceAll("[%x+]", ""));
                if (max < min) throw new IllegalArgumentException("stats의 " + stat + ": 최댓값이 최솟값보다 작습니다.");
                rolls.add(new Roll(stat, min, max, suffix, !low.contains(".") && !high.contains(".")));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("stats의 " + stat + "은(는) 숫자, 10%, x1.5 형식이어야 합니다: " + range);
            }
        }
        return new Affix(s.getString("name"), Set.copyOf(s.contains("pools") ? Yaml.lines(s, "pools") : List.of("default")), s.getDouble("weight", 1), rolls);
    }

    Definition definition(ItemStack item) {
        String id = definitions.isEmpty() || item == null || item.getType().isAir() ? null : SnowItem.idOf(item);
        return id == null ? null : definitions.get(id);
    }

    String damageType(ItemStack item) {
        Definition definition = definition(item);
        return definition == null ? null : definition.damageType();
    }

    // ---- 값 ----
    private static Saved saved(ItemStack item) {
        String text = SnowItem.get(item, DATA, PersistentDataType.STRING);
        if (text == null) return new Saved();
        try {
            Saved saved = GSON.fromJson(text, Saved.class);
            return saved == null ? new Saved() : saved;
        } catch (JsonSyntaxException e) {
            return new Saved();
        }
    }

    @Override
    public ItemData read(ItemStack item) {
        String id = item == null || item.getType().isAir() ? null : SnowItem.idOf(item);
        if (id == null || Systems.snow().content().customItem(item) == null) return null;
        Definition definition = definitions.get(id);
        Saved saved = saved(item);
        List<String> gems = new ArrayList<>(saved.gems);
        int sockets = definition == null ? 0 : definition.sockets().size();
        while (gems.size() < sockets) gems.add(null);
        return new Data(id, saved.level, saved.affixes.stream().map(entry -> new ItemData.Affix(entry.id, Map.copyOf(entry.stats))).toList(), gems, Map.copyOf(saved.values));
    }

    /** 새로 만든 아이템에 옵션을 뽑고 설명을 씀 */
    public ItemStack create(String id, ItemStack item) {
        Definition definition = definitions.get(id);
        if (definition == null) return item;
        ItemData data = new Data(id, 0, List.of(), new ArrayList<>(Collections.nCopies(definition.sockets().size(), null)), Map.of());
        return (definition.pools().isEmpty() ? data : data.reroll()).apply(item);
    }

    private List<ItemData.Affix> roll(Definition definition) {
        List<ItemData.Affix> result = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (Pool pool : definition.pools()) {
            for (int left = pool.count().pick(); left > 0; left--) {
                List<Map.Entry<String, Affix>> choices = new ArrayList<>();
                affixes.forEach((id, affix) -> {
                    if (affix.pools().contains(pool.name()) && !used.contains(id)) choices.add(Map.entry(id, affix));
                });
                double total = choices.stream().mapToDouble(choice -> choice.getValue().weight()).sum();
                if (total <= 0) break;
                double pick = ThreadLocalRandom.current().nextDouble(total);
                for (Map.Entry<String, Affix> choice : choices) {
                    if ((pick -= choice.getValue().weight()) >= 0) continue;
                    used.add(choice.getKey());
                    Map<String, String> stats = new LinkedHashMap<>();
                    choice.getValue().rolls().forEach(roll -> stats.put(roll.stat(), roll.pick()));
                    result.add(new ItemData.Affix(choice.getKey(), stats));
                    break;
                }
            }
        }
        return result;
    }

    private final class Data implements ItemData {
        private final String id;
        private final int level;
        private final List<Affix> affixes;
        private final List<String> gems;
        private final Map<String, String> values;

        Data(String id, int level, List<Affix> affixes, List<String> gems, Map<String, String> values) {
            this.id = id;
            this.level = level;
            this.affixes = affixes;
            this.gems = gems;
            this.values = values;
        }

        @Override
        public int level() { return level; }

        @Override
        public List<Affix> affixes() { return affixes; }

        @Override
        public List<String> gems() { return Collections.unmodifiableList(gems); }

        @Override
        public Map<String, String> values() { return values; }

        @Override
        public ItemData level(int next) { return new Data(id, Math.max(0, next), affixes, gems, values); }

        @Override
        public ItemData affixes(List<Affix> next) { return new Data(id, level, List.copyOf(next), gems, values); }

        @Override
        public ItemData reroll() {
            Definition definition = definitions.get(id);
            return definition == null ? this : affixes(roll(definition));
        }

        @Override
        public ItemData gem(int index, String gem) {
            List<String> next = new ArrayList<>(gems);
            next.set(index, gem);
            return new Data(id, level, affixes, next, values);
        }

        @Override
        public ItemData value(String key, String value) {
            Map<String, String> next = new LinkedHashMap<>(values);
            if (value == null) next.remove(key);
            else next.put(key, value);
            return new Data(id, level, affixes, gems, Map.copyOf(next));
        }

        @Override
        public ItemStack apply(ItemStack item) {
            SnowItem result = SnowItem.of(item);
            Definition definition = definitions.get(id);
            boolean plain = level == 0 && affixes.isEmpty() && values.isEmpty() && gems.stream().allMatch(Objects::isNull);
            if (plain) result.meta(meta -> meta.getPersistentDataContainer().remove(DATA)); // 같은 아이템끼리 겹쳐지게 함
            else {
                Saved saved = new Saved();
                saved.level = level;
                for (Affix affix : affixes) {
                    Entry entry = new Entry();
                    entry.id = affix.id();
                    entry.stats = affix.stats();
                    saved.affixes.add(entry);
                }
                saved.gems = gems;
                saved.values = values;
                result.data(DATA, PersistentDataType.STRING, GSON.toJson(saved));
            }
            if (definition != null) describe(result, definition, this);
            return result.build();
        }
    }

    // ---- 설명 ----
    /** 설명에 stats, affixes, sockets 자리를 적으면 거기에, 없으면 맨 아래에 능력치를 씀 */
    private void describe(SnowItem item, Definition definition, Data data) {
        if (definition.name() != null) item.itemName(fill(definition.name(), data) + (data.level > 0 && !definition.name().contains("<item_level>") ? " <yellow>+" + data.level : ""));
        List<String> stats = new ArrayList<>();
        lines(stats, definition.grants(), Map.of("level", (double) data.level));
        if (definition.upgrade() != null && data.level > 0) lines(stats, definition.upgrade().grants(), Map.of("level", (double) data.level));
        List<String> rolled = new ArrayList<>();
        for (ItemData.Affix affix : data.affixes) {
            Affix found = affixes.get(affix.id());
            affix.stats().forEach((stat, value) -> rolled.add((found != null && found.name() != null ? "<dark_aqua>" + found.name() + " " : "") + line(stat, value)));
        }
        List<String> sockets = new ArrayList<>();
        for (int i = 0; i < definition.sockets().size(); i++) {
            String gem = i < data.gems.size() ? data.gems.get(i) : null;
            Definition found = gem == null ? null : definitions.get(gem);
            if (gem == null) sockets.add("<dark_gray>◇ 빈 구멍" + (definition.sockets().get(i).equals("*") ? "" : " (" + definition.sockets().get(i) + ")"));
            else {
                List<String> effects = new ArrayList<>();
                if (found != null) lines(effects, found.gem(), Map.of("level", 0.0));
                sockets.add("<aqua>◆ " + (found == null || found.name() == null ? Systems.label(gem, null) : found.name()) + (effects.isEmpty() ? "" : " <gray>" + String.join("<gray>, ", effects)));
            }
        }
        if (definition.gemFits() != null) lines(stats, definition.gem(), Map.of("level", 0.0));
        if (definition.requireText() != null) stats.add("<red>" + definition.requireText());
        List<String> lore = new ArrayList<>();
        String all = String.join("\n", definition.lore());
        for (String text : definition.lore()) {
            switch (text.trim()) {
                case "<stats>" -> lore.addAll(stats);
                case "<affixes>" -> lore.addAll(rolled);
                case "<sockets>" -> lore.addAll(sockets);
                default -> lore.add(fill(text, data));
            }
        }
        if (!all.contains("<stats>")) lore.addAll(stats);
        if (!all.contains("<affixes>")) lore.addAll(rolled);
        if (!all.contains("<sockets>")) lore.addAll(sockets);
        item.clearLore();
        if (!lore.isEmpty()) item.lore(lore.toArray(String[]::new));
    }

    private static String fill(String text, Data data) {
        String result = text.replace("<item_level>", String.valueOf(data.level));
        for (Map.Entry<String, String> value : data.values.entrySet()) result = result.replace("<data:" + value.getKey() + ">", SnowText.escape(value.getValue()));
        return result.replaceAll("<data:[A-Za-z0-9_.-]+>", "");
    }

    private void lines(List<String> result, Grants grants, Map<String, Double> values) {
        for (Grants.Line line : grants.stats()) {
            double value = line.value().formula().eval(null, values);
            if (value != 0) result.add(line(line.stat(), switch (line.value().operation()) {
                case ADD -> Stats.number(value, value == Math.rint(value) ? 0 : 2);
                case PERCENT -> Stats.number(value, value == Math.rint(value) ? 0 : 1) + "%";
                case MULTIPLY -> "x" + Stats.number(value, 2);
            }));
        }
    }

    private String line(String stat, String value) {
        Stat found = systems.entry(Stat.class, stat);
        return systems.setting("stat-line", "<gray><name> <white><value>").replace("<name>", found.displayName()).replace("<value>", value.startsWith("x") || value.startsWith("-") ? value : "+" + value);
    }

    // ---- 능력치 ----
    @Override
    public boolean usable(Player player, ItemStack item) {
        Definition definition = definition(item);
        return definition == null || definition.require() == null || Conditions.test(definition.require(), new ActionContext(player, systems.plugin(), null));
    }

    /** 착용한 아이템 하나가 주는 능력치 */
    void give(LivingEntity entity, ItemStack item, String source, Systems.Collector collector) {
        Definition definition = definition(item);
        if (definition == null || entity instanceof Player player && !usable(player, item)) return;
        Saved saved = saved(item);
        Map<String, Double> values = Map.of("level", (double) saved.level);
        collector.grant(source, definition.grants(), entity, values);
        if (definition.upgrade() != null && saved.level > 0) collector.grant(source, definition.upgrade().grants(), entity, values);
        for (Entry affix : saved.affixes) {
            affix.stats.forEach((stat, text) -> {
                Grants.Value value = Grants.value(systems, text);
                collector.stat(stat, value.operation(), value.formula().eval(entity));
            });
        }
        for (String gem : saved.gems) {
            Definition found = gem == null ? null : definitions.get(gem);
            if (found != null) collector.grant(source, found.gem(), entity, Map.of());
        }
    }

    /** 이 아이템을 끼우는 칸. 정하지 않으면 null */
    List<String> equip(ItemStack item) {
        Definition definition = definition(item);
        return definition == null || definition.equip().isEmpty() ? null : definition.equip();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onUse(CustomItemUseEvent event) {
        if (usable(event.getPlayer(), event.getStack())) return;
        event.setCancelled(true);
        Definition definition = definition(event.getStack());
        SnowText.of(definition.requireText() != null ? "<red>" + definition.requireText() : "<red>아이템을 쓸 조건이 맞지 않습니다").actionBar(event.getPlayer());
    }

    // ---- 강화와 보석 ----
    @Override
    public ItemData.UpgradeResult upgrade(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        Definition definition = definition(item);
        if (definition == null || definition.upgrade() == null || item.getAmount() != 1) return ItemData.UpgradeResult.UNSUPPORTED;
        Upgrade upgrade = definition.upgrade();
        ItemData data = read(item);
        if (data.level() >= upgrade.max()) return ItemData.UpgradeResult.MAXED;
        Map<String, Double> values = Map.of("level", data.level() + 1.0);
        for (Map.Entry<String, Formula> cost : upgrade.cost().entrySet()) if (systems.entry(Currency.class, cost.getKey()).balance(player) < cost.getValue().eval(player, values)) return ItemData.UpgradeResult.COST;
        for (Map.Entry<String, Formula> cost : upgrade.cost().entrySet()) systems.entry(Currency.class, cost.getKey()).take(player, cost.getValue().eval(player, values), "upgrade");
        ItemData.UpgradeResult result;
        ItemStack next;
        if (ThreadLocalRandom.current().nextDouble(100) < upgrade.chance().eval(player, values)) {
            result = ItemData.UpgradeResult.SUCCESS;
            next = data.level(data.level() + 1).apply(item);
        } else if (upgrade.fail().equals("destroy")) {
            result = ItemData.UpgradeResult.DESTROYED;
            next = null;
        } else if (upgrade.fail().equals("down") && data.level() > 0) {
            result = ItemData.UpgradeResult.DOWNGRADED;
            next = data.level(data.level() - 1).apply(item);
        } else {
            return ItemData.UpgradeResult.FAILED;
        }
        player.getInventory().setItemInMainHand(next);
        systems.refresh(player);
        if (result == ItemData.UpgradeResult.SUCCESS) systems.objectives().report(player, "upgrade", List.of(Objects.requireNonNull(SnowItem.idOf(next))), 1);
        return result;
    }

    @Override
    public boolean socket(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        ItemStack gem = player.getInventory().getItemInOffHand();
        Definition definition = definition(item);
        Definition stone = definition(gem);
        if (definition == null || stone == null || stone.gemFits() == null || item.getAmount() != 1) return false;
        ItemData data = read(item);
        for (int i = 0; i < definition.sockets().size(); i++) {
            String wanted = definition.sockets().get(i);
            if (data.gems().get(i) != null || !wanted.equals("*") && !stone.gemFits().contains(wanted) && !stone.gemFits().contains("*")) continue;
            player.getInventory().setItemInMainHand(data.gem(i, SnowItem.idOf(gem)).apply(item));
            ItemStack left = gem.clone();
            left.setAmount(gem.getAmount() - 1);
            player.getInventory().setItemInOffHand(left.getAmount() > 0 ? left : null);
            systems.refresh(player);
            return true;
        }
        return false;
    }

}
