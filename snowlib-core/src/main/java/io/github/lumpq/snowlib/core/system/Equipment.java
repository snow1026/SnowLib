package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.system.EquipSlot;
import io.github.lumpq.snowlib.system.EquipmentChangeEvent;
import io.github.lumpq.snowlib.system.ItemSet;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 추가 장비 칸과 세트. 손과 갑옷까지 모아 능력치를 줌 */
final class Equipment implements Listener {
    record Slot(String name, int count, String icon, boolean drop) {}

    record Bonus(int pieces, Grants grants, List<String> lore) {}

    record Set(String name, List<String> items, List<Bonus> bonuses) {}

    private final Systems systems;
    final Store<Slot> slots = new Store<>((name, section) -> slot(section));
    final Store<Set> sets = new Store<>((name, section) -> set(section));
    private final Map<String, ItemStack> cache = new ConcurrentHashMap<>(); // 저장한 글 → 아이템

    Equipment(Systems systems) {
        this.systems = systems;
        systems.bind(EquipSlot.class, "slots", slots, SlotHandle::new);
        systems.bind(ItemSet.class, "sets", sets, SetHandle::new);
        systems.giver(this::give);
    }

    private static Slot slot(ConfigurationSection s) {
        int count = s.getInt("count", 1);
        if (count < 1 || count > 9) throw new IllegalArgumentException("count는 1부터 9까지입니다: " + count);
        return new Slot(s.getString("name"), count, s.getString("icon", "light_gray_stained_glass_pane"), s.getBoolean("drop-on-death"));
    }

    private Set set(ConfigurationSection s) {
        List<Bonus> bonuses = new ArrayList<>();
        ConfigurationSection map = s.getConfigurationSection("bonuses");
        if (map != null) {
            for (String pieces : map.getKeys(false)) {
                ConfigurationSection bonus = map.getConfigurationSection(pieces);
                if (!pieces.matches("\\d+") || bonus == null) throw new IllegalArgumentException("bonuses는 {2: {stats: {...}}} 형식이어야 합니다: " + pieces);
                bonuses.add(new Bonus(Integer.parseInt(pieces), Grants.of(systems, bonus), Yaml.lines(bonus, "lore")));
            }
        }
        return new Set(s.getString("name"), Yaml.lines(s, "items").stream().map(systems.content()::fullId).toList(), bonuses);
    }

    // ---- 착용 ----
    /** 칸 이름과 아이템. 맞는 칸에 있는 것만 */
    private Map<String, ItemStack> worn(LivingEntity entity) {
        Map<String, ItemStack> result = new LinkedHashMap<>();
        EntityEquipment equipment = entity.getEquipment();
        if (equipment != null) {
            for (EquipmentSlot slot : List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                ItemStack item = equipment.getItem(slot);
                if (item == null || item.getType().isAir()) continue;
                String name = slot.name().toLowerCase(Locale.ROOT).replace("_", "");
                List<String> wanted = systems.traits().equip(item);
                // 따로 정하지 않은 아이템은 갑옷이면 입었을 때, 아니면 주 손에 들었을 때만 적용
                if (wanted == null ? slot == EquipmentSlot.HAND ? SnowImpl.get().adapter().slot(item.getType()) == EquipmentSlot.HAND : slot != EquipmentSlot.OFF_HAND : wanted.contains(name)) result.put(name, item);
            }
        }
        if (entity instanceof Player player) {
            slots.forEach((id, slot) -> {
                List<ItemStack> items = items(player, id);
                for (int i = 0; i < items.size(); i++) if (items.get(i) != null) result.put(id + "#" + i, items.get(i));
            });
        }
        return result;
    }

    private void give(Systems.Body body, Systems.Collector collector) {
        Map<String, ItemStack> worn = worn(body.entity);
        worn.forEach((slot, item) -> systems.traits().give(body.entity, item, "item:" + slot, collector));
        sets.forEach((id, set) -> {
            int count = count(body.entity, set, worn);
            for (Bonus bonus : set.bonuses()) if (count >= bonus.pieces()) collector.grant("set:" + id + ":" + bonus.pieces(), bonus.grants(), body.entity, Map.of("pieces", (double) count));
        });
    }

    private int count(LivingEntity entity, Set set, Map<String, ItemStack> worn) {
        java.util.Set<String> found = new HashSet<>();
        worn.values().forEach(item -> {
            String id = SnowItem.idOf(item);
            if (id != null && set.items().contains(id) && (!(entity instanceof Player player) || systems.traits().usable(player, item))) found.add(id);
        });
        return found.size();
    }

    // ---- 추가 칸 ----
    private List<ItemStack> items(Player player, String id) {
        Slot slot = Systems.need(slots, id);
        List<ItemStack> result = new ArrayList<>();
        for (int i = 0; i < slot.count(); i++) {
            String saved = systems.state(player).equipment.get(id + "#" + i);
            ItemStack item = saved == null ? null : cache.computeIfAbsent(saved, SnowItem::load);
            result.add(item == null ? null : item.clone());
        }
        if (cache.size() > 2000) cache.clear();
        return result;
    }

    private void set(Player player, String id, int index, ItemStack item) {
        Slot slot = Systems.need(slots, id);
        if (index < 0 || index >= slot.count()) throw new IllegalArgumentException("없는 칸: " + index);
        if (item == null || item.getType().isAir()) systems.state(player).equipment.remove(id + "#" + index);
        else systems.state(player).equipment.put(id + "#" + index, SnowItem.save(item));
        systems.refresh(player);
        Systems.call(new EquipmentChangeEvent(player, new SlotHandle(id), index, item));
    }

    private boolean accepts(String id, ItemStack item) {
        List<String> wanted = systems.traits().equip(item);
        return wanted != null && wanted.stream().anyMatch(name -> Systems.id(slots, name).equals(id));
    }

    void open(Player player) {
        if (slots.isEmpty()) {
            SnowText.of("<red>정의된 장비 칸이 없습니다").actionBar(player);
            return;
        }
        int total = slots.ids().stream().mapToInt(id -> slots.get(id).count()).sum();
        SnowGui gui = SnowGui.of(systems.plugin(), "<dark_gray>장비").rows(Math.clamp((total + 8) / 9, 1, 6));
        int next = 0;
        for (String id : slots.ids()) {
            for (int i = 0; i < slots.get(id).count() && next < 54; i++) {
                int index = i;
                gui.dynamic(next++, viewer -> icon(viewer, id, index), click -> swap(click, id, index));
            }
        }
        gui.open(player);
    }

    private SnowItem icon(Player player, String id, int index) {
        Slot slot = slots.get(id);
        if (slot == null) return SnowItem.of(org.bukkit.Material.BARRIER);
        ItemStack item = items(player, id).get(index);
        return item != null ? SnowItem.of(item) : SnowItem.of(Unlocks.icon(slot.icon())).name("<gray>" + Systems.label(id, slot.name())).lore("<dark_gray>아이템을 들고 클릭하면 끼웁니다").hideAll();
    }

    /** 커서의 아이템과 칸의 아이템을 바꿈 */
    private void swap(GuiClick click, String id, int index) {
        Player player = click.player();
        ItemStack cursor = player.getItemOnCursor();
        boolean empty = cursor.getType().isAir();
        ItemStack old = items(player, id).get(index);
        if (empty && old == null) return;
        if (!empty) {
            if (cursor.getAmount() != 1 || !accepts(id, cursor)) {
                SnowText.of("<red>이 칸에는 하나씩, 맞는 장비만 넣을 수 있습니다").actionBar(player);
                return;
            }
            if (!systems.traits().usable(player, cursor)) {
                SnowText.of("<red>아이템을 쓸 조건이 맞지 않습니다").actionBar(player);
                return;
            }
        }
        set(player, id, index, empty ? null : cursor.clone());
        click.event().getView().setCursor(old);
        click.refresh();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        if (event.getKeepInventory()) return;
        slots.forEach((id, slot) -> {
            if (!slot.drop()) return;
            List<ItemStack> items = items(event.getEntity(), id);
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i) == null) continue;
                event.getDrops().add(items.get(i));
                set(event.getEntity(), id, i, null);
            }
        });
    }

    // ---- API ----
    private final class SlotHandle extends BaseEntry implements EquipSlot {
        SlotHandle(String id) { super(id); }

        @Override
        public boolean exists() { return slots.get(id()) != null; }

        @Override
        String name() { return exists() ? slots.get(id()).name() : null; }

        @Override
        public int count() { return Systems.need(slots, id()).count(); }

        @Override
        public List<ItemStack> items(Player player) { return Collections.unmodifiableList(Equipment.this.items(player, id())); }

        @Override
        public void set(Player player, int index, ItemStack item) { Equipment.this.set(player, id(), index, item); }

        @Override
        public boolean accepts(ItemStack item) { return Equipment.this.accepts(id(), item); }
    }

    private final class SetHandle extends BaseEntry implements ItemSet {
        SetHandle(String id) { super(id); }

        @Override
        public boolean exists() { return sets.get(id()) != null; }

        @Override
        String name() { return exists() ? sets.get(id()).name() : null; }

        @Override
        public List<String> items() { return Systems.need(sets, id()).items(); }

        @Override
        public int worn(Player player) { return count(player, Systems.need(sets, id()), Equipment.this.worn(player)); }
    }
}
