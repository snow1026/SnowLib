package io.github.lumpq.snowlib.core.cutscene;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.cutscene.Cutscene;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** 플레이어를 관전 모드로 바꾸고 움직이는 Item Display의 시점을 보여 줌 */
public final class Cutscenes implements Listener {
    /** 원래 게임 모드와 자리. 서버가 갑자기 꺼져도 되돌릴 수 있게 플레이어에 저장함 */
    private static final NamespacedKey RETURN = Objects.requireNonNull(NamespacedKey.fromString("snowlib:cutscene_return"));
    private static final int SMOOTHING = 2; // 클라이언트가 위치를 이어 그리는 틱

    private static final class Playing {
        final Cutscene.Definition definition;
        final Plugin owner;
        final CompletableFuture<Boolean> result = new CompletableFuture<>();
        ItemDisplay camera;
        int tick;
        int cue;

        Playing(Cutscene.Definition definition, Plugin owner) {
            this.definition = definition;
            this.owner = owner;
        }
    }

    private final Plugin plugin;
    private final Map<UUID, Playing> playing = new ConcurrentHashMap<>();

    public Cutscenes(Plugin plugin) {
        this.plugin = plugin;
    }

    // ---- 재생 ----
    public CompletableFuture<Boolean> play(Cutscene.Definition definition, Plugin owner, Player player) {
        Playing next = new Playing(definition, owner);
        World world = Bukkit.getWorld(definition.world());
        if (world == null) {
            next.result.completeExceptionally(new IllegalStateException("월드가 없습니다: " + definition.world()));
            return next.result;
        }
        SnowScheduler scheduler = SnowScheduler.of(plugin);
        scheduler.runOwned(player, () -> {
            Playing old = playing.put(player.getUniqueId(), next);
            if (old == null) remember(player); // 다른 장면을 보던 중이면 처음 자리를 유지함
            else {
                closeCamera(player, old);
                old.result.complete(false);
            }
            scheduler.teleport(player, at(definition, world, 0)).whenComplete((moved, error) -> scheduler.entity(player).run(() -> {
                if (playing.get(player.getUniqueId()) != next) return;
                if (error != null || !Boolean.TRUE.equals(moved)) {
                    finish(player, next, false);
                    return;
                }
                begin(player, next, world);
            }));
        });
        return next.result;
    }

    private void begin(Player player, Playing scene, World world) {
        player.setGameMode(GameMode.SPECTATOR);
        scene.camera = world.spawn(at(scene.definition, world, 0), ItemDisplay.class, created -> {
            created.setPersistent(false);
            created.setTeleportDuration(SMOOTHING);
        });
        SnowScheduler.of(plugin).entity(player).runTimer(1, 1, task -> tick(task, player, scene, world));
    }

    private void tick(SnowTask task, Player player, Playing scene, World world) {
        if (playing.get(player.getUniqueId()) != scene || !player.isOnline()) {
            task.cancel();
            return;
        }
        // 첫 틱에는 클라이언트가 카메라 엔티티를 아직 모름
        if (scene.tick > 1 && !scene.camera.equals(player.getSpectatorTarget())) {
            if (scene.tick > 5 && scene.definition.skippable() && player.isSneaking()) {
                task.cancel();
                finish(player, scene, false);
                return;
            }
            if (player.getGameMode() != GameMode.SPECTATOR) player.setGameMode(GameMode.SPECTATOR);
            player.setSpectatorTarget(scene.camera);
        }
        List<Cutscene.Cue> cues = scene.definition.cues();
        while (scene.cue < cues.size() && cues.get(scene.cue).tick() <= scene.tick) run(player, scene, cues.get(scene.cue++));
        if (playing.get(player.getUniqueId()) != scene) return; // 액션이 장면을 멈췄거나 바꿈
        if (scene.tick >= scene.definition.length()) {
            task.cancel();
            finish(player, scene, true);
            return;
        }
        scene.tick++;
        SnowScheduler.of(plugin).teleport(scene.camera, at(scene.definition, world, scene.tick));
    }

    private static void run(Player player, Playing scene, Cutscene.Cue cue) {
        if (cue.handler() != null) {
            try {
                cue.handler().accept(player);
            } catch (RuntimeException e) {
                scene.owner.getLogger().log(Level.SEVERE, "장면의 " + cue.tick() / 20.0 + "초 처리 오류", e);
            }
        }
        SnowRegistry.actions().run(cue.actions(), new ActionContext(player, scene.owner, null));
    }

    public boolean isPlaying(Player player) { return playing.containsKey(player.getUniqueId()); }

    public boolean stop(Player player) {
        Playing scene = playing.get(player.getUniqueId());
        if (scene == null) return false;
        SnowScheduler.of(plugin).runOwned(player, () -> finish(player, scene, false));
        return true;
    }

    private void finish(Player player, Playing scene, boolean watched) {
        if (!playing.remove(player.getUniqueId(), scene)) return;
        Location last = scene.camera == null ? null : at(scene.definition, scene.camera.getWorld(), scene.tick);
        closeCamera(player, scene);
        restore(player, scene.definition.returns() ? null : last, () -> scene.result.complete(watched)); // 결과를 받은 쪽이 바로 순간이동시켜도 되게 함
    }

    private void closeCamera(Player player, Playing scene) {
        if (scene.camera == null) return;
        if (scene.camera.equals(player.getSpectatorTarget())) player.setSpectatorTarget(null);
        SnowScheduler.of(plugin).runOwned(scene.camera, scene.camera::remove);
    }

    // ---- 경로 ----
    private static Location at(Cutscene.Definition definition, World world, int tick) {
        double[] value = position(definition, tick);
        return new Location(world, value[0], value[1], value[2], Location.normalizeYaw((float) value[3]), (float) Math.clamp(value[4], -90, 90));
    }

    /** x, y, z, yaw, pitch */
    static double[] position(Cutscene.Definition definition, double tick) {
        List<Cutscene.Point> points = definition.points();
        int index = 0;
        while (index + 1 < points.size() && points.get(index + 1).tick() <= tick) index++;
        double[] from = values(points.get(index));
        if (index + 1 == points.size() || tick <= points.get(index).tick()) return from;
        double[] to = near(values(points.get(index + 1)), from[3]);
        double t = (tick - points.get(index).tick()) / (points.get(index + 1).tick() - points.get(index).tick());
        // 양 끝 구간에서는 앞뒤 점이 없으므로 같은 방향으로 이어진 것처럼 계산함
        double[] before = index > 0 ? near(values(points.get(index - 1)), from[3]) : null;
        double[] after = index + 2 < points.size() ? near(values(points.get(index + 2)), to[3]) : null;
        double[] result = new double[5];
        for (int i = 0; i < 5; i++) {
            double a = from[i];
            double b = to[i];
            if (definition.smooth()) {
                double previous = before == null ? 2 * a - b : before[i];
                double next = after == null ? 2 * b - a : after[i];
                result[i] = 0.5 * (2 * a + (b - previous) * t + (2 * previous - 5 * a + 4 * b - next) * t * t + (3 * a - previous - 3 * b + next) * t * t * t);
            } else {
                result[i] = a + (b - a) * t;
            }
        }
        return result;
    }

    private static double[] values(Cutscene.Point point) { return new double[] {point.x(), point.y(), point.z(), point.yaw(), point.pitch()}; }

    /** 350도에서 10도로 갈 때 뒤로 한 바퀴 돌지 않게 함 */
    private static double[] near(double[] value, double yaw) {
        value[3] = yaw + Location.normalizeYaw((float) (value[3] - yaw));
        return value;
    }

    // ---- 되돌리기 ----
    private void remember(Player player) {
        Location l = player.getLocation();
        player.getPersistentDataContainer().set(RETURN, PersistentDataType.STRING, String.join(";", player.getGameMode().name(), Objects.requireNonNull(l.getWorld()).getName(),
                l.getX() + "", l.getY() + "", l.getZ() + "", l.getYaw() + "", l.getPitch() + "", player.isFlying() + ""));
    }

    /** @param stay 원래 자리 대신 남을 곳; 돌아가면 null */
    private void restore(Player player, Location stay, Runnable done) {
        String text = player.getPersistentDataContainer().get(RETURN, PersistentDataType.STRING);
        if (text == null) {
            done.run();
            return;
        }
        String[] part = text.split(";");
        World world = Bukkit.getWorld(part[1]);
        Location home = stay != null ? stay.subtract(0, player.getEyeHeight(), 0) : world == null ? player.getWorld().getSpawnLocation()
                : new Location(world, Double.parseDouble(part[2]), Double.parseDouble(part[3]), Double.parseDouble(part[4]), Float.parseFloat(part[5]), Float.parseFloat(part[6]));
        SnowScheduler scheduler = SnowScheduler.of(plugin);
        // 먼저 옮겨야 공중에서 서바이벌이 되어 떨어지지 않음
        scheduler.teleport(player, home).whenComplete((moved, error) -> scheduler.entity(player).run(() -> {
            if (playing.containsKey(player.getUniqueId())) { // 그 사이 다른 장면이 시작됨
                done.run();
                return;
            }
            player.setGameMode(GameMode.valueOf(part[0]));
            if (Boolean.parseBoolean(part[7]) && player.getAllowFlight()) player.setFlying(true);
            player.setFallDistance(0);
            player.getPersistentDataContainer().remove(RETURN);
            done.run();
        }));
    }

    /** 도중에 나갔거나 서버가 꺼졌던 플레이어 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (player.getPersistentDataContainer().has(RETURN, PersistentDataType.STRING)) SnowScheduler.of(plugin).entity(player).run(() -> restore(player, null, () -> {}));
    }

    /** 되돌리는 것은 다시 접속할 때 함 */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Playing scene = playing.remove(event.getPlayer().getUniqueId());
        if (scene == null) return;
        closeCamera(event.getPlayer(), scene);
        scene.result.complete(false);
    }

    /** 플레이어는 다시 접속할 때 원래대로 돌아감 */
    public void stop() {
        playing.forEach((id, scene) -> {
            Player player = Bukkit.getPlayer(id);
            try {
                if (player != null) closeCamera(player, scene);
                scene.result.complete(false);
            } catch (RuntimeException ignored) {
                // 종료 중에는 예약이 거부될 수 있음
            }
        });
        playing.clear();
    }

    /** 다른 곳에서 정의를 지웠을 때 */
    public void release(Plugin owner) {
        playing.forEach((id, scene) -> {
            Player player = scene.owner == owner ? Bukkit.getPlayer(id) : null;
            if (player != null && owner != plugin) stop(player);
        });
    }
}
