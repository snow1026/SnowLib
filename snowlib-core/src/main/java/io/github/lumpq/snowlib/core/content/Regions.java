package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.content.Region;
import io.github.lumpq.snowlib.content.RegionEnterEvent;
import io.github.lumpq.snowlib.content.RegionLeaveEvent;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.hook.Protection;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 플레이어가 어느 구역에 있는지 기억하고, 달라질 때 액션을 실행함 */
final class Regions implements Listener {
    private static final int PERIOD = 10;

    /** 구역에서 막거나 허용하는 일. 바닐라 동작은 모두 허용이므로 주로 false를 적음 */
    private static final Set<String> FLAGS = Set.of("build", "interact", "pvp", "damage", "mob-damage", "mob-spawn", "explode", "hunger", "drop-items", "keep-inventory", "fly", "abilities", "mounts");

    record Definition(String name, String world, double[] min, double[] max, int priority, List<String> enter, List<String> leave, int every, List<String> run, List<String> huds,
                      Map<String, Boolean> flags, String entry, String bypass) {
        boolean contains(Location at) {
            return at.getWorld() != null && at.getWorld().getName().equals(world) && at.getX() >= min[0] && at.getX() < max[0] && at.getY() >= min[1] && at.getY() < max[1]
                    && at.getZ() >= min[2] && at.getZ() < max[2];
        }
    }

    private static final class State {
        final Set<String> inside = new HashSet<>();
        long tick;
        boolean fly; // 구역이 허용한 비행
    }

    private final ContentImpl content;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();
    final Store<Definition> store = new Store<>(Regions::parse, (id, region) -> watchAll(), id -> {});

    Regions(ContentImpl content) {
        this.content = content;
    }

    /** 두 모서리의 블록을 모두 포함함 */
    private static Definition parse(String name, ConfigurationSection s) {
        double[] a = Yaml.vector(s, "from");
        double[] b = Yaml.vector(s, "to");
        double[] min = new double[3];
        double[] max = new double[3];
        for (int i = 0; i < 3; i++) {
            min[i] = Math.floor(Math.min(a[i], b[i]));
            max[i] = Math.floor(Math.max(a[i], b[i])) + 1;
        }
        int every = Yaml.ticks(s, "every", 0);
        if (every != 0 && every < PERIOD) throw new IllegalArgumentException("every는 0.5초 이상이어야 합니다.");
        return new Definition(s.getString("name", name), Yaml.required(s, "world"), min, max, s.getInt("priority"), Yaml.lines(s, "enter"), Yaml.lines(s, "leave"),
                every, Yaml.lines(s, "run"), Yaml.lines(s, "huds"), flags(s), s.getString("entry"), s.getString("bypass", "snowlib.region.bypass"));
    }

    private static Map<String, Boolean> flags(ConfigurationSection s) {
        Map<String, Boolean> result = new HashMap<>();
        ConfigurationSection map = s.getConfigurationSection("flags");
        if (map != null) {
            for (String flag : map.getKeys(false)) {
                if (!FLAGS.contains(flag)) throw new IllegalArgumentException("알 수 없는 flags '" + flag + "'. 사용 가능: " + String.join(", ", new TreeSet<>(FLAGS)));
                result.put(flag, map.getBoolean(flag));
            }
        }
        return Map.copyOf(result);
    }

    /** 이 위치에서 우선순위가 가장 높은 구역이 정한 값. 정한 구역이 없으면 def */
    private boolean flag(Location at, String flag, boolean def) {
        Boolean[] found = {null};
        int[] best = {0};
        store.forEach((id, region) -> {
            Boolean value = region.flags().get(flag);
            if (value == null || found[0] != null && best[0] >= region.priority() || !region.contains(at)) return;
            found[0] = value;
            best[0] = region.priority();
        });
        return found[0] == null ? def : found[0];
    }

    /** 플레이어의 행동이 막히는지. 우회 권한은 구역마다 정할 수 있음 */
    private boolean denied(Player player, Location at, String flag) {
        if (store.isEmpty() || flag(at, flag, true)) return false;
        List<Region> regions = at(at);
        Definition region = regions.stream().map(each -> store.get(each.id())).filter(each -> each != null && each.flags().containsKey(flag)).findFirst().orElse(null);
        return region == null || !player.hasPermission(region.bypass());
    }

    boolean allows(Player player, Location at, Protection.Action action) {
        return !denied(player, at, switch (action) {
            case BUILD -> "build";
            case INTERACT -> "interact";
            case ATTACK -> "pvp";
            case ABILITY -> "abilities";
            case RIDE -> "mounts";
        });
    }

    private void deny(Player player, Location at, Cancellable event, String flag) {
        if (!denied(player, at, flag)) return;
        event.setCancelled(true);
        SnowText.of("<red>이곳에서는 할 수 없습니다").actionBar(player);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) { deny(event.getPlayer(), event.getBlock().getLocation(), event, "build"); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) { deny(event.getPlayer(), event.getBlock().getLocation(), event, "build"); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent event) { deny(event.getPlayer(), event.getBlock().getLocation(), event, "build"); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) { deny(event.getPlayer(), event.getBlock().getLocation(), event, "build"); }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block != null && event.getAction() != Action.LEFT_CLICK_BLOCK && CustomItems.opens(block) && denied(event.getPlayer(), block.getLocation(), "interact")) event.setUseInteractedBlock(Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) { deny(event.getPlayer(), event.getPlayer().getLocation(), event, "drop-items"); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (store.isEmpty() || !(event.getEntity() instanceof Player player)) return;
        Location at = player.getLocation();
        if (!flag(at, "damage", true)) {
            event.setCancelled(true);
            return;
        }
        if (!(event instanceof EntityDamageByEntityEvent hit)) return;
        Object source = hit.getDamager() instanceof Projectile projectile ? projectile.getShooter() : hit.getDamager();
        if (source instanceof Player attacker ? attacker != player && (!flag(at, "pvp", true) || !flag(attacker.getLocation(), "pvp", true)) : source instanceof LivingEntity && !flag(at, "mob-damage", true)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM && event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.COMMAND && !store.isEmpty()
                && !flag(event.getLocation(), "mob-spawn", true)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (!store.isEmpty()) event.blockList().removeIf(block -> !flag(block.getLocation(), "explode", true));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (!store.isEmpty()) event.blockList().removeIf(block -> !flag(block.getLocation(), "explode", true));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (!store.isEmpty() && event.getEntity() instanceof Player player && event.getFoodLevel() < player.getFoodLevel() && !flag(player.getLocation(), "hunger", true)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent event) {
        if (store.isEmpty() || !flag(event.getEntity().getLocation(), "keep-inventory", false)) return;
        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setKeepLevel(true);
        event.setDroppedExp(0);
    }

    /** 서바이벌에서 날 수 있는 구역. 다른 플러그인이 준 비행은 건드리지 않음 */
    private void fly(Player player, State state, Location at) {
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE) return;
        boolean allowed = flag(at, "fly", false);
        if (allowed && !player.getAllowFlight()) {
            player.setAllowFlight(true);
            state.fly = true;
        } else if (!allowed && state.fly) {
            state.fly = false;
            player.setFlying(false);
            player.setAllowFlight(false);
            player.setFallDistance(0);
        }
    }

    /** entry 조건이 맞지 않으면 들어갈 수 없음 */
    private boolean barred(Player player, String id) {
        Definition region = store.get(id);
        return region != null && region.entry() != null && !player.hasPermission(region.bypass())
                && !Conditions.test(region.entry(), new ActionContext(player, store.owner(id), null));
    }

    List<Region> at(Location location) {
        List<Map.Entry<String, Integer>> found = new ArrayList<>();
        store.forEach((id, region) -> {
            if (region.contains(location)) found.add(Map.entry(id, region.priority()));
        });
        return found.stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> new Region(entry.getKey())).toList();
    }

    /** 치환자용: 가장 높은 구역의 이름. 없으면 빈 문자열 */
    String name(Location location) {
        List<Region> found = at(location);
        Definition region = found.isEmpty() ? null : store.get(found.getFirst().id());
        return region == null ? "" : region.name();
    }

    // ---- 확인 ----
    private void watchAll() { Bukkit.getOnlinePlayers().forEach(this::watch); }

    /** 구역을 쓰지 않는 서버에서는 타이머를 만들지 않음 */
    private void watch(Player player) {
        State state = new State();
        if (store.isEmpty() || states.putIfAbsent(player.getUniqueId(), state) != null) return;
        SnowScheduler.of(content.plugin()).entity(player).runTimer(1, PERIOD, task -> tick(task, player, state));
    }

    /** 탈것, 부활, 설정 변경처럼 이동 이벤트로 알 수 없는 변화도 여기서 처리함 */
    private void tick(SnowTask task, Player player, State state) {
        if (states.get(player.getUniqueId()) != state || !player.isOnline()) {
            task.cancel();
            return;
        }
        state.tick += PERIOD;
        update(player, state, player.getLocation(), null);
        for (String id : List.copyOf(state.inside)) {
            Definition region = store.get(id);
            if (region != null && region.every() > 0 && state.tick % (region.every() / PERIOD * PERIOD) == 0) run(player, id, region.run());
        }
    }

    /** @param event 취소할 수 있는 이동; 이미 옮겨졌으면 null */
    private void update(Player player, State state, Location to, Cancellable event) {
        Set<String> now = new HashSet<>();
        store.forEach((id, region) -> {
            if (region.contains(to)) now.add(id);
        });
        if (now.equals(state.inside)) return;
        List<String> left = state.inside.stream().filter(id -> !now.contains(id)).toList();
        List<String> entered = now.stream().filter(id -> !state.inside.contains(id)).toList();
        for (String id : left) if (refused(new RegionLeaveEvent(player, new Region(id)), event)) return;
        for (String id : entered) {
            if (event != null && barred(player, id)) {
                event.setCancelled(true);
                SnowText.of("<red>들어갈 수 없습니다").actionBar(player);
                return;
            }
            if (refused(new RegionEnterEvent(player, new Region(id)), event)) return;
        }
        state.inside.clear();
        state.inside.addAll(now);
        fly(player, state, to);
        for (String id : left) {
            Definition region = store.get(id);
            if (region == null) continue; // 지워진 구역
            region.huds().forEach(hud -> Hud.fromId(hud).hide(player));
            later(player, id, region.leave());
        }
        for (String id : entered) {
            Definition region = store.get(id);
            region.huds().forEach(hud -> Hud.fromId(hud).show(player));
            later(player, id, region.enter());
        }
    }

    private static <E extends PlayerEvent & Cancellable> boolean refused(E custom, Cancellable event) {
        Bukkit.getPluginManager().callEvent(custom);
        if (event == null || !custom.isCancelled()) return false;
        event.setCancelled(true);
        return true;
    }

    /** 이동 이벤트는 실제로 옮겨지기 전에 오므로, 위치를 쓰는 치환자와 액션이 맞도록 옮겨진 뒤에 실행함 */
    private void later(Player player, String id, List<String> lines) {
        if (!lines.isEmpty()) SnowScheduler.of(content.plugin()).entity(player).run(() -> run(player, id, lines));
    }

    private void run(Player player, String id, List<String> lines) {
        Plugin owner = store.owner(id);
        if (owner != null) CustomItems.run(player, owner, lines);
    }

    // ---- 이벤트 ----
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        State state = states.get(event.getPlayer().getUniqueId());
        if (state == null || to == null || to.getBlockX() == event.getFrom().getBlockX() && to.getBlockY() == event.getFrom().getBlockY()
                && to.getBlockZ() == event.getFrom().getBlockZ()) return;
        update(event.getPlayer(), state, to, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        State state = states.get(event.getPlayer().getUniqueId());
        if (state != null && event.getTo() != null) update(event.getPlayer(), state, event.getTo(), event);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { watch(event.getPlayer()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        State state = states.remove(event.getPlayer().getUniqueId());
        if (state != null && state.fly) event.getPlayer().setAllowFlight(false);
    }

    void stop() { states.clear(); }
}
