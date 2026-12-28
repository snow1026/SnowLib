package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.math.Weighted;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.CustomEnchant;
import io.github.lumpq.snowlib.system.Effect;
import io.github.lumpq.snowlib.system.EnchantProcEvent;
import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.EnchantingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** 커스텀 인챈트. 아이템에 ID와 레벨을 적고 설명 맨 위에 표시함 */
final class Enchants implements Listener {
    private static final NamespacedKey DATA = Objects.requireNonNull(NamespacedKey.fromString("snowlib:enchants"));
    private static final NamespacedKey LINES = Objects.requireNonNull(NamespacedKey.fromString("snowlib:enchant_lines")); // 우리가 적은 설명의 줄 수
    private static final NamespacedKey GLINT = Objects.requireNonNull(NamespacedKey.fromString("snowlib:enchant_glint")); // 반짝임도 우리가 켰음
    private static final List<String> TRIGGERS = List.of("hit", "hurt", "kill", "break");
    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    private static final Set<String> KINDS = Set.of("any", "weapon", "sword", "axe", "mace", "trident", "bow", "crossbow", "tool", "pickaxe", "shovel", "hoe", "armor", "helmet", "chestplate", "leggings",
            "boots", "shield", "elytra", "fishing_rod", "spear");

    record Definition(String name, int max, List<String> lore, List<String> items, Set<String> conflicts, Grants grants, Map<String, Effect> effects, Formula chance, Formula cooldown,
                      double weight, boolean curse) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));
    private final Map<String, Long> ready = new ConcurrentHashMap<>(); // 엔티티와 인챈트마다 다시 발동할 수 있는 때

    Enchants(Systems systems) {
        this.systems = systems;
        systems.bind(CustomEnchant.class, "enchants", store, Handle::new);
        systems.giver(this::give);
    }

    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        Map<String, Effect> effects = new LinkedHashMap<>();
        for (String trigger : TRIGGERS) if (s.contains(trigger)) effects.put(trigger, settings.effects(trigger));
        List<String> items = Yaml.lines(s, "items").stream().map(item -> item.toLowerCase(Locale.ROOT)).toList();
        for (String item : items) {
            if (!item.contains(":") && !KINDS.contains(item) && !KINDS.contains(item.replaceFirst("s$", "")) && Material.matchMaterial(item) == null) {
                throw new IllegalArgumentException("items에 쓸 수 없는 종류 '" + item + "'." + io.github.lumpq.snowlib.core.util.Suggest.hint(item, KINDS));
            }
        }
        return new Definition(s.getString("name"), settings.whole("max", 1, 1), Yaml.lines(s, "lore"), items, Set.copyOf(Yaml.lines(s, "conflicts")), Grants.of(systems, s), effects,
                s.contains("chance") ? settings.number("chance", "100") : null, s.contains("cooldown") ? settings.seconds("cooldown", "0") : null, s.getDouble("weight"), s.getBoolean("curse"));
    }

    // ---- 아이템 ----
    /** ID → 레벨 */
    static Map<String, Integer> read(ItemStack item) {
        String text = item == null || item.getType().isAir() ? null : SnowItem.get(item, DATA, PersistentDataType.STRING);
        Map<String, Integer> result = new LinkedHashMap<>();
        if (text != null) for (String entry : text.split(";")) {
            int split = entry.lastIndexOf('=');
            if (split > 0) result.put(entry.substring(0, split), Integer.parseInt(entry.substring(split + 1)));
        }
        return result;
    }

    /** 설명과 반짝임까지 고친 새 아이템 */
    ItemStack write(ItemStack item, Map<String, Integer> enchants) {
        ItemStack result = item.clone();
        ItemMeta meta = result.getItemMeta();
        if (meta == null) return result;
        var data = meta.getPersistentDataContainer();
        int old = data.getOrDefault(LINES, PersistentDataType.INTEGER, 0);
        List<String> lines = lines(enchants, result.getType() == Material.ENCHANTED_BOOK);
        SnowImpl.get().textAdapter().replaceLore(meta, old, lines);
        if (enchants.isEmpty()) {
            data.remove(DATA);
            data.remove(LINES);
            if (data.has(GLINT, PersistentDataType.BYTE)) {
                data.remove(GLINT);
                meta.setEnchantmentGlintOverride(null);
            }
        } else {
            data.set(DATA, PersistentDataType.STRING, String.join(";", enchants.entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue()).toList()));
            data.set(LINES, PersistentDataType.INTEGER, lines.size());
            if (!meta.hasEnchants() && !meta.hasEnchantmentGlintOverride()) {
                data.set(GLINT, PersistentDataType.BYTE, (byte) 1);
                meta.setEnchantmentGlintOverride(true);
            }
        }
        result.setItemMeta(meta);
        return result;
    }

    /** 설명을 통째로 새로 쓴 아이템에 다시 표시함 */
    ItemStack describe(ItemStack item) {
        Map<String, Integer> enchants = read(item);
        if (enchants.isEmpty()) return item;
        ItemMeta meta = Objects.requireNonNull(item.getItemMeta());
        meta.getPersistentDataContainer().remove(LINES);
        item.setItemMeta(meta);
        return write(item, enchants);
    }

    private List<String> lines(Map<String, Integer> enchants, boolean book) {
        List<String> result = new ArrayList<>();
        enchants.forEach((id, level) -> {
            Definition enchant = store.get(id);
            if (enchant == null) return; // 다른 플러그인을 잠시 뺐을 수 있으므로 값은 남겨 둠
            String color = enchant.curse() ? "<red>" : "<gray>";
            result.add(color + Systems.label(id, enchant.name()) + (enchant.max() == 1 && level == 1 ? "" : " " + (level < ROMAN.length && level > 0 ? ROMAN[level] : level)));
            if (book) for (String line : enchant.lore()) result.add("<dark_gray>" + SnowText.of(line).with("level", level)
                    .with("chance", enchant.chance() == null ? "100" : Stats.number(enchant.chance().eval(null, Map.of("level", (double) level)), 1).replaceAll("\\.0$", "")).build());
        });
        return result;
    }

    ItemStack set(ItemStack item, String id, int level) {
        Map<String, Integer> next = read(item);
        if (level <= 0) next.remove(id);
        else next.put(id, level);
        return write(item, next);
    }

    boolean fits(String id, ItemStack item, boolean conflicts) {
        Definition enchant = store.get(id);
        if (enchant == null || item == null || item.getType().isAir()) return false;
        if (item.getType() == Material.ENCHANTED_BOOK) return true;
        if (!enchant.items().isEmpty() && enchant.items().stream().noneMatch(kind -> kind(item, kind))) return false;
        if (!conflicts) return true;
        for (String other : read(item).keySet()) {
            if (other.equals(id)) continue;
            Definition found = store.get(other);
            if (clashes(enchant, other) || found != null && clashes(found, id)) return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta == null || meta.getEnchants().keySet().stream().noneMatch(vanilla -> enchant.conflicts().contains(vanilla.getKey().getKey()) || enchant.conflicts().contains(vanilla.getKey().toString()));
    }

    private boolean clashes(Definition enchant, String other) {
        for (String name : enchant.conflicts()) if (other.equals(name) || store.get(Systems.id(store, name)) != null && Systems.id(store, name).equals(other)) return true;
        return false;
    }

    /** 무기, 도구, 갑옷의 갈래나 재료, 커스텀 아이템의 ID와 태그 */
    private boolean kind(ItemStack item, String kind) {
        String type = item.getType().name().toLowerCase(Locale.ROOT);
        String single = KINDS.contains(kind) ? kind : kind.replaceFirst("s$", "");
        return switch (single) {
            case "any" -> true;
            case "sword", "pickaxe", "shovel", "hoe", "helmet", "chestplate", "leggings", "boots", "spear" -> type.endsWith("_" + single) || type.equals(single);
            case "axe" -> type.endsWith("_axe");
            case "weapon" -> type.endsWith("_sword") || type.endsWith("_axe") || type.endsWith("_spear") || Set.of("mace", "trident", "bow", "crossbow").contains(type);
            case "tool" -> type.endsWith("_pickaxe") || type.endsWith("_axe") || type.endsWith("_shovel") || type.endsWith("_hoe") || type.equals("shears");
            case "armor" -> type.endsWith("_helmet") || type.endsWith("_chestplate") || type.endsWith("_leggings") || type.endsWith("_boots");
            default -> {
                if (type.equals(kind.replace("minecraft:", ""))) yield true;
                String id = SnowItem.idOf(item);
                yield id != null && (id.equals(kind) || id.substring(id.indexOf(':') + 1).equals(kind)) || systems.traits().tags(item).contains(kind);
            }
        };
    }

    // ---- 착용 ----
    /** 책에 담긴 것은 들고 있어도 적용하지 않음 */
    private static boolean active(ItemStack item) { return item != null && item.getType() != Material.ENCHANTED_BOOK; }

    /** 착용한 장비에 바닐라처럼 왼손의 방패를 더함 */
    private Map<String, ItemStack> gear(LivingEntity entity) {
        Map<String, ItemStack> result = systems.equipment().worn(entity);
        ItemStack left = entity.getEquipment() == null ? null : entity.getEquipment().getItemInOffHand();
        if (left != null && left.getType() == Material.SHIELD) result.putIfAbsent("offhand", left);
        return result;
    }

    private void give(Systems.Body body, Systems.Collector collector) {
        if (store.isEmpty()) return;
        gear(body.entity).forEach((slot, item) -> {
            if (active(item)) read(item).forEach((id, level) -> {
                Definition enchant = store.get(id);
                if (enchant != null) collector.grant("enchant:" + id + ":" + slot, enchant.grants(), body.entity, Map.of("level", (double) level));
            });
        });
    }

    /** 수식용: 착용한 장비에 붙은 레벨의 합 */
    int worn(LivingEntity entity, String name) {
        String id = Systems.id(store, name);
        return store.get(id) == null ? 0 : gear(entity).values().stream().filter(Enchants::active).mapToInt(item -> read(item).getOrDefault(id, 0)).sum();
    }

    /**
     * 착용한 장비의 인챈트를 발동함.
     *
     * @param other 상대; 없으면 null
     * @param at 효과의 위치; null이면 상대나 자신의 위치
     */
    void trigger(LivingEntity entity, String trigger, LivingEntity other, Location at, Map<String, Double> values) {
        if (store.isEmpty() || !TRIGGERS.contains(trigger)) return;
        Map<String, Integer> levels = new LinkedHashMap<>();
        gear(entity).forEach((slot, item) -> {
            // 때리고 캐는 것은 손에 든 것만, 맞는 것은 손에 들지 않은 것만
            if (!active(item) || trigger.equals("hurt") == slot.equals("hand")) return;
            read(item).forEach((id, level) -> {
                Definition enchant = store.get(id);
                if (enchant != null && enchant.effects().containsKey(trigger)) levels.merge(id, level, Integer::sum);
            });
        });
        levels.forEach((id, level) -> fire(entity, trigger, other, at, id, level, values));
    }

    private void fire(LivingEntity entity, String trigger, LivingEntity other, Location at, String id, int level, Map<String, Double> values) {
        Definition enchant = store.get(id);
        Plugin owner = store.owner(id);
        if (enchant == null || owner == null) return;
        String key = entity.getUniqueId() + " " + id;
        long now = SnowTime.now();
        if (ready.getOrDefault(key, 0L) > now) return;
        Map<String, Double> all = new HashMap<>(values);
        all.put("level", (double) level);
        if (enchant.chance() != null && ThreadLocalRandom.current().nextDouble(100) >= enchant.chance().eval(entity, other, all)) return;
        if (Systems.call(new EnchantProcEvent(entity, new Handle(id), level, trigger)).isCancelled()) return;
        if (enchant.cooldown() != null) {
            if (ready.size() > 5000) ready.values().removeIf(until -> until <= now);
            ready.put(key, now + (long) (enchant.cooldown().eval(entity, other, all) * 1000));
        }
        enchant.effects().get(trigger).apply(new Cast(entity, other, at != null ? at : (other != null ? other : entity).getLocation(), owner, Map.copyOf(all)));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || killer == event.getEntity() || store.isEmpty()) return;
        Location at = event.getEntity().getLocation();
        SnowScheduler.of(systems.plugin()).runOwned(killer, () -> trigger(killer, "kill", null, at, Map.of()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (systems.content().probing()) return;
        trigger(event.getPlayer(), "break", null, event.getBlock().getLocation().add(0.5, 0.5, 0.5), Map.of());
    }

    // ---- 인챈트 테이블, 모루, 숫돌 ----
    private double setting(String key, double def) {
        try {
            return Double.parseDouble(systems.setting("enchants." + key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTable(EnchantItemEvent event) {
        if (store.isEmpty() || ThreadLocalRandom.current().nextDouble(100) >= setting("table-chance", 25)) return;
        Weighted<String> choices = Weighted.of();
        ItemStack before = event.getItem();
        boolean book = before.getType() == Material.BOOK;
        store.forEach((id, enchant) -> {
            if (enchant.weight() > 0 && (book || fits(id, before, true))) choices.add(id, enchant.weight());
        });
        String id = choices.pick();
        if (id == null) return;
        int level = Math.clamp((int) Math.ceil(store.get(id).max() * event.getExpLevelCost() / 30.0 * ThreadLocalRandom.current().nextDouble(0.5, 1)), 1, store.get(id).max());
        // 책은 이벤트가 끝난 뒤 인챈트 책으로 바뀌므로 그다음에 붙임
        SnowScheduler.of(systems.plugin()).entity(event.getEnchanter()).run(() -> {
            if (!(event.getInventory() instanceof EnchantingInventory table)) return;
            ItemStack now = table.getItem();
            if (now != null && (now.getType() == before.getType() || book && now.getType() == Material.ENCHANTED_BOOK) && fits(id, now, true)) table.setItem(set(now, id, level));
        });
    }

    /** 모루의 오른쪽 아이템에 있는 인챈트를 왼쪽 결과에 합침 */
    private ItemStack merge(ItemStack base, ItemStack from) {
        Map<String, Integer> next = read(base);
        boolean changed = false;
        for (Map.Entry<String, Integer> entry : read(from).entrySet()) {
            Definition enchant = store.get(entry.getKey());
            if (enchant == null || !fits(entry.getKey(), base, true)) continue;
            int old = next.getOrDefault(entry.getKey(), 0);
            int level = old == entry.getValue() ? Math.max(old, Math.min(old + 1, enchant.max())) : Math.max(old, entry.getValue());
            if (level == old) continue;
            next.put(entry.getKey(), level);
            changed = true;
        }
        return changed ? write(base, next) : null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvil(PrepareAnvilEvent event) {
        AnvilInventory anvil = event.getInventory();
        ItemStack first = anvil.getItem(0);
        ItemStack second = anvil.getItem(1);
        if (first == null || second == null || store.isEmpty() || read(second).isEmpty()) return;
        if (second.getType() != Material.ENCHANTED_BOOK && second.getType() != first.getType()) return;
        ItemStack vanilla = event.getResult();
        boolean none = vanilla == null || vanilla.getType().isAir();
        ItemStack result = merge(none ? first.clone() : vanilla, second);
        if (result == null) return;
        event.setResult(result);
        AnvilView view = event.getView();
        int cost = Math.max(1, (none ? 0 : view.getRepairCost()) + read(second).values().stream().mapToInt(Integer::intValue).sum() * 2);
        view.setRepairCost(cost);
        if (view.getPlayer() instanceof Player player) SnowScheduler.of(systems.plugin()).entity(player).run(() -> {
            view.setRepairCost(cost); // 서버가 이벤트 뒤에 비용을 다시 계산함
            player.updateInventory();
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onGrindstone(PrepareGrindstoneEvent event) {
        ItemStack source = null;
        int items = 0;
        for (int slot = 0; slot < 2; slot++) {
            ItemStack item = event.getInventory().getItem(slot);
            if (item == null || item.getType().isAir()) continue;
            items++;
            if (source == null || !read(item).isEmpty()) source = item;
        }
        if (source == null || read(source).isEmpty()) return;
        ItemStack result = event.getResult();
        if ((result == null || result.getType().isAir()) && items == 1) result = source.clone();
        if (result == null || result.getType().isAir()) return;
        Map<String, Integer> left = read(result);
        left.keySet().removeIf(id -> store.get(id) != null && !store.get(id).curse());
        event.setResult(result.getType() == Material.ENCHANTED_BOOK && left.isEmpty() ? new ItemStack(Material.BOOK) : write(result, left));
    }

    /** 책을 들고 아이템을 클릭하면 붙임 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryClickEvent event) {
        if (event.getClick() != ClickType.LEFT || !(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != player.getInventory()) return;
        ItemStack book = event.getCursor();
        ItemStack item = event.getCurrentItem();
        if (book == null || book.getType() != Material.ENCHANTED_BOOK || item == null || item.getType().isAir() || item.getType() == Material.ENCHANTED_BOOK || store.isEmpty() || read(book).isEmpty()) return;
        if (!Boolean.parseBoolean(systems.setting("enchants.drag-book", "true")) || !book.getEnchantments().isEmpty() || hasStored(book)) return; // 바닐라 인챈트가 섞인 책은 모루에서
        ItemStack result = item.getAmount() == 1 ? merge(item, book) : null;
        event.setCancelled(true);
        event.setResult(Event.Result.DENY);
        if (result == null) {
            SnowText.of("<red>이 아이템에는 붙일 수 없거나 이미 더 좋은 인챈트가 있습니다").actionBar(player);
            return;
        }
        event.setCurrentItem(result);
        ItemStack left = book.clone();
        left.setAmount(book.getAmount() - 1);
        event.getView().setCursor(left.getAmount() > 0 ? left : null);
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1, 1.2f);
        systems.refresh(player);
        if (player.getGameMode() == GameMode.CREATIVE) player.updateInventory();
    }

    private static boolean hasStored(ItemStack book) { return book.getItemMeta() instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta meta && meta.hasStoredEnchants(); }

    Map<CustomEnchant, Integer> of(ItemStack item) {
        Map<CustomEnchant, Integer> result = new LinkedHashMap<>();
        read(item).forEach((id, level) -> {
            if (store.get(id) != null) result.put(new Handle(id), level);
        });
        return result;
    }

    private final class Handle extends BaseEntry implements CustomEnchant {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public int maxLevel() { return Systems.need(store, id()).max(); }

        @Override
        public boolean curse() { return Systems.need(store, id()).curse(); }

        @Override
        public boolean fits(ItemStack item) { return Enchants.this.fits(id(), item, true); }

        @Override
        public int level(ItemStack item) { return read(item).getOrDefault(id(), 0); }

        @Override
        public ItemStack apply(ItemStack item, int level) {
            Systems.need(store, id());
            return set(item, id(), level);
        }

        @Override
        public ItemStack book(int level) { return apply(new ItemStack(Material.ENCHANTED_BOOK), level); }
    }
}
