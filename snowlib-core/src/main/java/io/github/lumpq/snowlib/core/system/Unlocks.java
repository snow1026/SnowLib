package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.*;

/** 선행 조건으로 이어진 해금 */
final class Unlocks {
    record Requirement(String node, int level) {}

    record Node(String name, List<String> lore, String icon, int slot, int max, List<Requirement> requires, List<Requirement> any, String condition, Map<String, Formula> cost, Grants grants, Effect run) {}

    record Definition(String name, int rows, double refund, Map<String, Node> nodes) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));

    Unlocks(Systems systems) {
        this.systems = systems;
        systems.bind(UnlockTree.class, "unlocks", store, Handle::new);
        systems.giver((body, collector) -> body.state.unlocks.forEach((key, level) -> {
            int space = key.indexOf(' ');
            Definition tree = store.get(key.substring(0, space));
            Node node = tree == null ? null : tree.nodes().get(key.substring(space + 1));
            if (node != null) collector.grant("unlock:" + key, node.grants(), body.entity, Map.of("level", (double) level));
        }));
    }

    private Definition parse(ConfigurationSection s) {
        Map<String, Node> nodes = new LinkedHashMap<>();
        Yaml.children(s, "nodes").forEach((key, node) -> {
            try {
                SettingsImpl settings = new SettingsImpl(systems, node);
                Map<String, Formula> cost = new LinkedHashMap<>();
                ConfigurationSection costs = node.getConfigurationSection("cost");
                if (costs != null) for (String currency : costs.getKeys(false)) cost.put(currency, systems.formula(String.valueOf(costs.get(currency))));
                nodes.put(key, new Node(node.getString("name", key), Yaml.lines(node, "lore"), node.getString("icon", "book"), node.getInt("slot", -1), settings.whole("max", 1, 1),
                        requirements(node, "requires"), requirements(node, "requires-any"), node.getString("if"), cost, Grants.of(systems, node), settings.effects("run")));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("nodes의 '" + key + "': " + e.getMessage());
            }
        });
        if (nodes.isEmpty()) throw new IllegalArgumentException("nodes에 항목을 하나 이상 적으세요.");
        nodes.forEach((key, node) -> {
            for (Requirement need : node.requires()) if (!nodes.containsKey(need.node())) throw new IllegalArgumentException("'" + key + "'의 선행 노드가 없습니다: " + need.node());
            for (Requirement need : node.any()) if (!nodes.containsKey(need.node())) throw new IllegalArgumentException("'" + key + "'의 선행 노드가 없습니다: " + need.node());
        });
        int rows = s.getInt("rows", 6);
        if (rows < 1 || rows > 6) throw new IllegalArgumentException("rows는 1부터 6까지입니다: " + rows);
        return new Definition(s.getString("name"), rows, Yaml.percent(s, "refund", 100) / 100, Collections.unmodifiableMap(nodes));
    }

    private static List<Requirement> requirements(ConfigurationSection s, String key) {
        return Yaml.lines(s, key).stream().map(text -> {
            String[] part = text.trim().split("\\s*:\\s*");
            return new Requirement(part[0], part.length > 1 ? Integer.parseInt(part[1]) : 1);
        }).toList();
    }

    int level(Player player, String id, String node) { return systems.state(player).unlocks.getOrDefault(id + " " + node, 0); }

    private static Node node(Definition tree, String name) {
        Node node = tree.nodes().get(name);
        if (node == null) throw new IllegalArgumentException("없는 노드: " + name);
        return node;
    }

    /** 재화를 빼고 남은 조건을 모두 확인함 */
    private UnlockTree.Result check(Player player, String id, String name) {
        Node node = node(Systems.need(store, id), name);
        int level = level(player, id, name);
        if (level >= node.max()) return UnlockTree.Result.MAXED;
        if (!node.requires().stream().allMatch(need -> level(player, id, need.node()) >= need.level())) return UnlockTree.Result.REQUIRES;
        if (!node.any().isEmpty() && node.any().stream().noneMatch(need -> level(player, id, need.node()) >= need.level())) return UnlockTree.Result.REQUIRES;
        if (node.condition() != null && !Conditions.test(node.condition(), new ActionContext(player, store.owner(id), null))) return UnlockTree.Result.CONDITION;
        for (Map.Entry<String, Formula> cost : node.cost().entrySet()) {
            if (systems.entry(Currency.class, cost.getKey()).balance(player) < cost.getValue().eval(player, Map.of("level", level + 1.0))) return UnlockTree.Result.COST;
        }
        return UnlockTree.Result.SUCCESS;
    }

    private UnlockTree.Result unlock(Player player, String id, String name) {
        UnlockTree.Result result = check(player, id, name);
        if (result != UnlockTree.Result.SUCCESS) return result;
        Node node = node(store.get(id), name);
        int next = level(player, id, name) + 1;
        if (Systems.call(new UnlockEvent(player, new Handle(id), name, next)).isCancelled()) return UnlockTree.Result.CANCELLED;
        Map<String, Double> values = Map.of("level", (double) next);
        List<Runnable> back = new ArrayList<>();
        for (Map.Entry<String, Formula> cost : node.cost().entrySet()) {
            Currency currency = systems.entry(Currency.class, cost.getKey());
            double amount = cost.getValue().eval(player, values);
            if (!currency.take(player, amount, "unlock " + id + " " + name)) { // 다른 플러그인이 막은 경우 앞에서 뺀 것을 돌려줌
                back.forEach(Runnable::run);
                return UnlockTree.Result.COST;
            }
            back.add(() -> currency.give(player, amount, "unlock cancelled"));
        }
        systems.state(player).unlocks.put(id + " " + name, next);
        systems.refresh(player);
        systems.run(node.run(), player, store, id, values);
        systems.objectives().report(player, "unlock", List.of(id + "/" + name, name), 1);
        return UnlockTree.Result.SUCCESS;
    }

    private void reset(Player player, String id) {
        Definition tree = Systems.need(store, id);
        tree.nodes().forEach((name, node) -> {
            Integer level = systems.state(player).unlocks.remove(id + " " + name);
            if (level == null) return;
            for (Map.Entry<String, Formula> cost : node.cost().entrySet()) {
                double paid = 0;
                for (int i = 1; i <= level; i++) paid += cost.getValue().eval(player, Map.of("level", (double) i));
                if (paid * tree.refund() > 0) systems.entry(Currency.class, cost.getKey()).give(player, paid * tree.refund(), "unlock reset " + id);
            }
        });
        systems.refresh(player);
    }

    // ---- 화면 ----
    private void open(Player player, String id) {
        Definition tree = Systems.need(store, id);
        Plugin owner = systems.plugin();
        SnowGui gui = SnowGui.of(owner, tree.name() == null ? Systems.label(id, null) : tree.name()).rows(tree.rows());
        int next = 0;
        Set<Integer> used = new HashSet<>();
        tree.nodes().values().forEach(node -> used.add(node.slot()));
        for (Map.Entry<String, Node> entry : tree.nodes().entrySet()) {
            int slot = entry.getValue().slot();
            while (slot < 0 && used.contains(next)) next++;
            if (slot < 0) slot = next++;
            if (slot >= tree.rows() * 9) continue;
            gui.dynamic(slot, viewer -> icon(viewer, id, entry.getKey(), entry.getValue()), click -> {
                String message = switch (unlock(click.player(), id, entry.getKey())) {
                    case SUCCESS -> "<green>" + entry.getValue().name() + "<green>을(를) 해금했습니다";
                    case MAXED -> "<gray>이미 최대 레벨입니다";
                    case REQUIRES -> "<red>선행 항목이 필요합니다";
                    case CONDITION -> "<red>조건이 맞지 않습니다";
                    case COST -> "<red>재화가 부족합니다";
                    case CANCELLED -> "<red>해금할 수 없습니다";
                };
                SnowText.of(message).actionBar(click.player());
                click.refresh();
            });
        }
        gui.open(player);
    }

    private SnowItem icon(Player player, String id, String name, Node node) {
        int level = level(player, id, name);
        UnlockTree.Result state = check(player, id, name);
        SnowItem item = SnowItem.of(icon(node.icon())).name((level > 0 ? "<green>" : state == UnlockTree.Result.SUCCESS ? "<yellow>" : "<gray>") + node.name()).clearLore();
        if (node.max() > 1) item.addLore("<gray>레벨 <white>" + level + "/" + node.max());
        node.lore().forEach(line -> item.addLore(line));
        if (level < node.max()) {
            for (Map.Entry<String, Formula> cost : node.cost().entrySet()) {
                Currency currency = systems.entry(Currency.class, cost.getKey());
                item.addLore("<gray>필요: " + currency.format(cost.getValue().eval(player, Map.of("level", level + 1.0))));
            }
            if (state == UnlockTree.Result.REQUIRES) {
                Map<String, Node> nodes = store.get(id).nodes();
                for (Requirement need : node.requires()) if (level(player, id, need.node()) < need.level()) item.addLore("<red>먼저: " + nodes.get(need.node()).name() + " " + need.level());
                if (!node.any().isEmpty()) item.addLore("<red>하나 이상: " + String.join(", ", node.any().stream().map(need -> nodes.get(need.node()).name()).toList()));
            }
            if (state == UnlockTree.Result.CONDITION) item.addLore("<red>조건이 맞지 않습니다");
        }
        if (level > 0) item.glow();
        return item.hideAll();
    }

    /** 바닐라 재료나 커스텀 아이템의 모양. 없으면 종이 */
    static org.bukkit.inventory.ItemStack icon(String name) {
        return Systems.snow().content().item(name, 1, null).orElseGet(() -> new org.bukkit.inventory.ItemStack(Material.PAPER));
    }

    private final class Handle extends BaseEntry implements UnlockTree {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public List<String> nodes() { return List.copyOf(Systems.need(store, id()).nodes().keySet()); }

        @Override
        public int level(Player player, String node) { return Unlocks.this.level(player, id(), node); }

        @Override
        public Result unlock(Player player, String node) { return Unlocks.this.unlock(player, id(), node); }

        @Override
        public void set(Player player, String node, int level) {
            int max = node(Systems.need(store, id()), node).max();
            if (level <= 0) systems.state(player).unlocks.remove(id() + " " + node);
            else systems.state(player).unlocks.put(id() + " " + node, Math.min(level, max));
            systems.refresh(player);
        }

        @Override
        public void reset(Player player) { Unlocks.this.reset(player, id()); }

        @Override
        public void open(Player player) { Unlocks.this.open(player, id()); }
    }
}
