package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.content.Region;
import io.github.lumpq.snowlib.content.RegionEnterEvent;
import io.github.lumpq.snowlib.content.RegionLeaveEvent;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerEvent;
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

    record Definition(String name, String world, double[] min, double[] max, int priority, List<String> enter, List<String> leave, int every, List<String> run, List<String> huds) {
        boolean contains(Location at) {
            return at.getWorld() != null && at.getWorld().getName().equals(world) && at.getX() >= min[0] && at.getX() < max[0] && at.getY() >= min[1] && at.getY() < max[1]
                    && at.getZ() >= min[2] && at.getZ() < max[2];
        }
    }

    private static final class State {
        final Set<String> inside = new HashSet<>();
        long tick;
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
                every, Yaml.lines(s, "run"), Yaml.lines(s, "huds"));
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
        for (String id : entered) if (refused(new RegionEnterEvent(player, new Region(id)), event)) return;
        state.inside.clear();
        state.inside.addAll(now);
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
    public void onQuit(PlayerQuitEvent event) { states.remove(event.getPlayer().getUniqueId()); }

    void stop() { states.clear(); }
}
