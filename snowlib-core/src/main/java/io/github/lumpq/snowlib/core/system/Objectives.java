package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.content.NpcInteractEvent;
import io.github.lumpq.snowlib.content.RegionEnterEvent;
import io.github.lumpq.snowlib.core.action.ActionScript;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.data.BlockData;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.CustomBlock;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 플레이어가 한 일을 세어 목표와 트랙에 알림 */
final class Objectives implements Listener {
    private static final int DEPTH = 5;

    /** @param check condition 목표에서 계속 확인하는 조건 */
    record GoalDefinition(String name, String text, Matcher matcher, String check, Formula amount) {}

    record Definition(String name, List<String> description, String icon, String category, String condition, List<String> requires, boolean auto, String repeat, boolean ordered, Duration limit,
                      boolean autoComplete, String share, double shareRange, List<GoalDefinition> goals, Effect start, Effect complete, Effect fail) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));
    private final ThreadLocal<Integer> depth = ThreadLocal.withInitial(() -> 0);
    private final Map<UUID, Double> walked = new ConcurrentHashMap<>();

    Objectives(Systems systems) {
        this.systems = systems;
        systems.bind(Objective.class, "objectives", store, Handle::new);
    }

    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        List<GoalDefinition> goals = new ArrayList<>();
        Yaml.children(s, "goals").forEach((key, goal) -> {
            boolean condition = "condition".equals(goal.getString("type"));
            goals.add(new GoalDefinition(key, goal.getString("text", key), condition ? null : Matcher.of(systems, goal, "count"), condition ? Yaml.required(goal, "check") : null,
                    systems.formula(goal.getString("amount", "1"))));
        });
        if (goals.isEmpty()) throw new IllegalArgumentException("goals에 세부 목표를 하나 이상 적으세요.");
        String repeat = s.getString("repeat", "never").toLowerCase(Locale.ROOT);
        if (!Set.of("never", "always", "daily", "weekly").contains(repeat)) ActionScript.duration(repeat);
        return new Definition(s.getString("name"), Yaml.lines(s, "description"), s.getString("icon", "writable_book"), s.getString("category", ""), s.getString("if"), Yaml.lines(s, "requires"),
                s.getBoolean("auto"), repeat, s.getBoolean("ordered"), s.contains("time-limit") ? ActionScript.duration(s.getString("time-limit", "0")) : null, s.getBoolean("auto-complete", true),
                s.getString("share"), s.getDouble("share-range", 48), List.copyOf(goals), settings.effects("start"), settings.effects("complete"), settings.effects("fail"));
    }

    // ---- 상태 ----
    private EntityState.ObjectiveState progress(Player player, String id) { return systems.state(player).objectives.get(id); }

    private double amount(Player player, GoalDefinition goal) { return Math.max(1, goal.amount().eval(player)); }

    private boolean filled(Player player, Definition objective, EntityState.ObjectiveState state) {
        return objective.goals().stream().allMatch(goal -> state.goals.getOrDefault(goal.name(), 0.0) >= amount(player, goal));
    }

    private Objective.State state(Player player, String id) {
        Definition objective = Systems.need(store, id);
        EntityState.ObjectiveState state = progress(player, id);
        if (state != null && state.active) return filled(player, objective, state) ? Objective.State.READY : Objective.State.ACTIVE;
        if (state != null && state.completed > 0 && !again(objective, state.finished)) return Objective.State.DONE;
        for (String need : objective.requires()) {
            EntityState.ObjectiveState done = progress(player, Systems.id(store, need));
            if (done == null || done.completed == 0) return Objective.State.LOCKED;
        }
        return objective.condition() == null || Conditions.test(objective.condition(), new ActionContext(player, store.owner(id), null)) ? Objective.State.AVAILABLE : Objective.State.LOCKED;
    }

    /** 다시 할 수 있는 때가 되었는지. daily와 weekly는 서버 시간대의 0시와 월요일 기준 */
    static boolean again(Definition objective, long finished) {
        return switch (objective.repeat()) {
            case "never" -> false;
            case "always" -> true;
            case "daily" -> date(finished).isBefore(LocalDate.now());
            case "weekly" -> date(finished).isBefore(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
            default -> SnowTime.now() - finished >= ActionScript.duration(objective.repeat()).toMillis();
        };
    }

    private static LocalDate date(long time) { return Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate(); }

    private boolean start(Player player, String id) {
        if (state(player, id) != Objective.State.AVAILABLE) return false;
        if (Systems.call(new ObjectiveEvent(player, new Handle(id), ObjectiveEvent.Type.START)).isCancelled()) return false;
        EntityState.ObjectiveState state = systems.state(player).objectives.computeIfAbsent(id, key -> new EntityState.ObjectiveState());
        state.active = true;
        state.started = SnowTime.now();
        state.goals.clear();
        systems.run(store.get(id).start(), player, store, id, Map.of());
        return true;
    }

    private void advance(Player player, String id, GoalDefinition goal, double amount) {
        Definition objective = store.get(id);
        EntityState.ObjectiveState state = progress(player, id);
        if (objective == null || state == null || !state.active || amount == 0) return;
        double need = amount(player, goal);
        double before = state.goals.getOrDefault(goal.name(), 0.0);
        double after = Math.clamp(before + amount, 0, need);
        if (before == after) return;
        state.goals.put(goal.name(), after);
        Systems.call(new ObjectiveEvent(player, new Handle(id), ObjectiveEvent.Type.PROGRESS));
        if (!filled(player, objective, state)) return;
        Systems.call(new ObjectiveEvent(player, new Handle(id), ObjectiveEvent.Type.READY));
        if (objective.autoComplete()) complete(player, id);
    }

    private boolean complete(Player player, String id) {
        if (state(player, id) != Objective.State.READY) return false;
        EntityState.ObjectiveState state = progress(player, id);
        state.active = false;
        state.finished = SnowTime.now();
        state.completed++;
        state.goals.clear();
        systems.run(store.get(id).complete(), player, store, id, Map.of("completed", (double) state.completed));
        Systems.call(new ObjectiveEvent(player, new Handle(id), ObjectiveEvent.Type.COMPLETE));
        report(player, "objective", List.of(id), 1);
        return true;
    }

    private void end(Player player, String id, ObjectiveEvent.Type type) {
        EntityState.ObjectiveState state = progress(player, id);
        if (state == null || !state.active) return;
        state.active = false;
        state.goals.clear();
        if (type == ObjectiveEvent.Type.FAIL) systems.run(Systems.need(store, id).fail(), player, store, id, Map.of());
        Systems.call(new ObjectiveEvent(player, new Handle(id), type));
    }

    void join(Player player) { walked.put(player.getUniqueId(), 0.0); }

    /** 1초마다: 저절로 시작, 제한 시간, 조건 목표 */
    void tick(Player player) {
        for (String id : store.ids()) {
            Definition objective = store.get(id);
            if (objective == null) continue;
            EntityState.ObjectiveState state = progress(player, id);
            if (state == null || !state.active) {
                if (objective.auto()) start(player, id);
                continue;
            }
            if (objective.limit() != null && SnowTime.now() - state.started > objective.limit().toMillis()) {
                end(player, id, ObjectiveEvent.Type.FAIL);
                continue;
            }
            for (GoalDefinition goal : objective.goals()) {
                if (goal.check() != null && open(player, objective, state, goal) && Conditions.test(goal.check(), new ActionContext(player, store.owner(id), null))) advance(player, id, goal, 1);
                if (!state.active) break; // 방금 끝남
            }
        }
        Double distance = walked.put(player.getUniqueId(), 0.0);
        if (distance != null && distance > 0.01) report(player, "move", List.of(player.isGliding() ? "glide" : player.isInsideVehicle() ? "ride" : player.isSwimming() ? "swim" : player.isSprinting() ? "sprint" : "walk"), distance);
        report(player, "playtime", List.of(player.getWorld().getName()), 1);
    }

    /** ordered면 아직 못 채운 첫 목표만 셈 */
    private boolean open(Player player, Definition objective, EntityState.ObjectiveState state, GoalDefinition goal) {
        if (state.goals.getOrDefault(goal.name(), 0.0) >= amount(player, goal)) return false;
        if (!objective.ordered()) return true;
        for (GoalDefinition each : objective.goals()) {
            if (each == goal) return true;
            if (state.goals.getOrDefault(each.name(), 0.0) < amount(player, each)) return false;
        }
        return true;
    }

    // ---- 활동 ----
    void report(Player player, String type, List<String> subjects, double amount) { report(player, type, subjects, amount, null); }

    private void report(Player player, String type, List<String> subjects, double amount, Block block) {
        if (store.isEmpty() && systems.tracks().store.isEmpty() && systems.pets().store.isEmpty() && !systems.rooms().busy() || !player.isOnline() || amount <= 0) return;
        if (!SnowScheduler.of(systems.plugin()).isOwned(player)) {
            SnowScheduler.of(systems.plugin()).entity(player).run(() -> report(player, type, subjects, amount, block));
            return;
        }
        if (depth.get() > DEPTH) return; // 보상이 다시 활동이 되어 끝나지 않는 경우
        depth.set(depth.get() + 1);
        try {
            ActivityEvent event = Systems.call(new ActivityEvent(player, type, subjects.isEmpty() ? "" : subjects.getFirst(), amount));
            if (event.isCancelled()) return;
            count(player, type, subjects, event.getAmount(), block, null);
            for (String group : shared()) {
                for (Player member : systems.groups().company(group, player)) {
                    if (member != player && member.getWorld().equals(player.getWorld())) SnowScheduler.of(systems.plugin()).runOwned(member, () -> count(member, type, subjects, event.getAmount(), block, player));
                }
            }
            systems.tracks().activity(player, type, subjects, event.getAmount(), block);
            systems.pets().activity(player, type, subjects, event.getAmount(), block);
            systems.rooms().activity(player, type, subjects, event.getAmount(), block);
        } finally {
            depth.set(depth.get() - 1);
        }
    }

    private Set<String> shared() {
        Set<String> result = new HashSet<>();
        store.forEach((id, objective) -> {
            if (objective.share() != null) result.add(objective.share());
        });
        return result;
    }

    /** @param doer 그룹에서 대신 한 사람; 직접 했으면 null */
    private void count(Player player, String type, List<String> subjects, double amount, Block block, Player doer) {
        for (Map.Entry<String, EntityState.ObjectiveState> entry : List.copyOf(systems.state(player).objectives.entrySet())) {
            Definition objective = store.get(entry.getKey());
            if (objective == null || !entry.getValue().active) continue;
            if (doer != null && (objective.share() == null || !systems.groups().company(objective.share(), player).contains(doer)
                    || doer.getLocation().distance(player.getLocation()) > objective.shareRange())) continue;
            for (GoalDefinition goal : objective.goals()) {
                if (goal.matcher() == null || !open(player, objective, entry.getValue(), goal) || !goal.matcher().matches(player, type, subjects, block, store.owner(entry.getKey()))) continue;
                advance(player, entry.getKey(), goal, amount * goal.matcher().value().eval(player));
                if (objective.ordered() || !entry.getValue().active) break; // 한 번의 일로 여러 단계를 넘기지 않음
            }
        }
    }

    private static List<String> ids(ItemStack item) {
        String custom = Systems.snow().content().idOf(item);
        String vanilla = item.getType().getKey().toString();
        return custom == null ? List.of(vanilla) : List.of(custom); // 커스텀 아이템을 바닐라 재료로 세지 않음
    }

    private static List<String> ids(Block block) {
        CustomBlock custom = CustomBlock.at(block);
        return List.of(custom != null ? custom.id() : block.getType().getKey().toString());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || killer == event.getEntity()) return;
        List<String> ids = Damages.ids(event.getEntity());
        SnowScheduler.of(systems.plugin()).runOwned(killer, () -> report(killer, "kill", ids, 1));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) { report(event.getEntity(), "death", List.of(), 1); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (systems.content().probing() || store.isEmpty() && systems.tracks().store.isEmpty() && systems.pets().store.isEmpty() && !systems.rooms().busy()) return;
        Block block = event.getBlock();
        report(event.getPlayer(), "break", ids(block), 1, block);
        BlockData.set(systems.plugin(), block, "placed", null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (store.isEmpty() && systems.tracks().store.isEmpty() || systems.content().probing()) return;
        // 자라는 것은 심은 뒤 수확해도 셀 수 있어야 함
        if (event.getBlock().getType().isSolid()) BlockData.set(systems.plugin(), event.getBlock(), "placed", "1");
        report(event.getPlayer(), "place", ids(event.getBlock()), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        ItemStack result = event.getCurrentItem();
        if (!(event.getWhoClicked() instanceof Player player) || result == null || result.getType().isAir()) return;
        int times = 1;
        if (event.isShiftClick()) {
            times = Arrays.stream(event.getInventory().getMatrix()).filter(item -> item != null && !item.getType().isAir()).mapToInt(ItemStack::getAmount).min().orElse(1);
        }
        report(player, "craft", ids(result), result.getAmount() * times);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSmelt(FurnaceExtractEvent event) { report(event.getPlayer(), "smelt", List.of(event.getItemType().getKey().toString()), event.getItemAmount()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        report(event.getEnchanter(), "enchant", event.getEnchantsToAdd().keySet().stream().map(Enchantment::getKey).map(Object::toString).toList(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && event.getItem().getThrower() == null) {
            ItemStack item = event.getItem().getItemStack();
            report(player, "pickup", ids(item), item.getAmount() - event.getRemaining());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH && event.getCaught() instanceof Item item) report(event.getPlayer(), "fish", ids(item.getItemStack()), item.getItemStack().getAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (event.getBreeder() instanceof Player player) report(player, "breed", List.of(event.getEntityType().getKey().toString()), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) { report(event.getPlayer(), "consume", ids(event.getItem()), 1); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTalk(NpcInteractEvent event) {
        if (!event.isLeftClick()) report(event.getPlayer(), "talk", List.of(event.getNpc().id()), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRegion(RegionEnterEvent event) { report(event.getPlayer(), "region", List.of(event.getRegion().id()), 1); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null || event instanceof org.bukkit.event.player.PlayerTeleportEvent) return;
        double x = event.getTo().getX() - event.getFrom().getX();
        double z = event.getTo().getZ() - event.getFrom().getZ();
        if (x != 0 || z != 0) walked.merge(event.getPlayer().getUniqueId(), Math.sqrt(x * x + z * z), Double::sum);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { walked.remove(event.getPlayer().getUniqueId()); }

    // ---- 화면 ----
    void open(Player player) {
        SnowGui.<String>list(systems.plugin(), "<dark_gray>목표", () -> store.ids().stream().filter(id -> {
            Objective.State state = state(player, id);
            return state != Objective.State.LOCKED && !(state == Objective.State.DONE && store.get(id).category().isEmpty());
        }).sorted(Comparator.comparing((String id) -> state(player, id)).thenComparing(id -> id)).toList(), this::icon, (click, id) -> {
            switch (state(click.player(), id)) {
                case AVAILABLE -> start(click.player(), id);
                case READY -> complete(click.player(), id);
                case ACTIVE -> {
                    if (click.isShift() && !store.get(id).auto()) end(click.player(), id, ObjectiveEvent.Type.ABANDON);
                }
                default -> {}
            }
            click.refresh();
        }).open(player);
    }

    private SnowItem icon(Player player, String id) {
        Definition objective = store.get(id);
        Objective.State state = state(player, id);
        SnowItem item = SnowItem.of(Unlocks.icon(objective.icon())).name(switch (state) {
            case READY -> "<green>";
            case ACTIVE -> "<yellow>";
            case DONE -> "<dark_gray>";
            default -> "<white>";
        } + Systems.label(id, objective.name())).clearLore();
        objective.description().forEach(line -> item.addLore("<gray>" + line));
        for (Objective.Goal goal : goals(player, id)) item.addLore((goal.done() ? "<green>✔ " : "<white>- ") + goal.text() + " <gray>" + Stats.number(goal.progress(), 0) + "/" + Stats.number(goal.amount(), 0));
        item.addLore(switch (state) {
            case AVAILABLE -> "<yellow>클릭: 시작";
            case READY -> "<green>클릭: 보상 받기";
            case ACTIVE -> objective.auto() ? "" : "<dark_gray>Shift+클릭: 포기";
            case DONE -> "<dark_gray>완료";
            case LOCKED -> "";
        });
        if (state == Objective.State.READY) item.glow();
        return item.hideAll();
    }

    private List<Objective.Goal> goals(Player player, String id) {
        EntityState.ObjectiveState state = progress(player, id);
        return Systems.need(store, id).goals().stream().map(goal -> new Objective.Goal(goal.name(), goal.text(), state == null ? 0 : state.goals.getOrDefault(goal.name(), 0.0), amount(player, goal))).toList();
    }

    /** 치환자용: 진행 중인 목표를 한 줄씩 */
    List<String> tracked(Player player) {
        List<String> result = new ArrayList<>();
        for (String id : new TreeSet<>(systems.state(player).objectives.keySet())) {
            if (store.get(id) == null || !progress(player, id).active) continue;
            Objective.Goal next = goals(player, id).stream().filter(goal -> !goal.done()).findFirst().orElse(null);
            String name = Systems.label(id, store.get(id).name());
            result.add(next == null ? "<green>" + name + " 완료" : "<yellow>" + name + " <white>" + next.text() + " <gray>" + Stats.number(next.progress(), 0) + "/" + Stats.number(next.amount(), 0));
        }
        return result;
    }

    private final class Handle extends BaseEntry implements Objective {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public String category() { return Systems.need(store, id()).category(); }

        @Override
        public State state(Player player) { return Objectives.this.state(player, id()); }

        @Override
        public List<Goal> goals(Player player) { return Objectives.this.goals(player, id()); }

        @Override
        public boolean start(Player player) { return Objectives.this.start(player, id()); }

        @Override
        public void progress(Player player, String goal, double amount) {
            advance(player, id(), Systems.need(store, id()).goals().stream().filter(each -> each.name().equals(goal)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("없는 세부 목표: " + goal)), amount);
        }

        @Override
        public boolean complete(Player player) { return Objectives.this.complete(player, id()); }

        @Override
        public void abandon(Player player) { end(player, id(), ObjectiveEvent.Type.ABANDON); }

        @Override
        public void reset(Player player) { systems.state(player).objectives.remove(id()); }

        @Override
        public int completed(Player player) {
            EntityState.ObjectiveState state = Objectives.this.progress(player, id());
            return state == null ? 0 : state.completed;
        }

        @Override
        public Duration remaining(Player player) {
            Duration limit = Systems.need(store, id()).limit();
            EntityState.ObjectiveState state = Objectives.this.progress(player, id());
            return limit == null || state == null || !state.active ? null : Duration.ofMillis(Math.max(0, state.started + limit.toMillis() - SnowTime.now()));
        }
    }
}
