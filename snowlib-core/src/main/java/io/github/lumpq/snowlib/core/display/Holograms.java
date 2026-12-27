package io.github.lumpq.snowlib.core.display;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.display.Hologram;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Marker;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 홀로그램의 Text Display를 만들고 고침. 저장하지 않는 엔티티라 청크가 로드될 때마다 다시 만듦 */
public final class Holograms implements Listener {
    private static final UUID EVERYONE = new UUID(0, 0);

    /** 월드에 나타난 홀로그램 하나. 그 위치를 소유한 스레드에서만 바꿈 */
    private static final class Live {
        final Hologram.Definition definition;
        final Entity anchor; // 청크와 함께 사라지는 타이머의 주인. 클라이언트에는 보내지 않음
        final Map<UUID, TextDisplay> displays = new HashMap<>();
        final Map<UUID, String> sent = new HashMap<>();
        volatile boolean closed;

        Live(Hologram.Definition definition, Entity anchor) {
            this.definition = definition;
            this.anchor = anchor;
        }
    }

    private final Plugin plugin;
    private final Map<String, Hologram.Definition> definitions = new ConcurrentHashMap<>();
    private final Map<String, Live> live = new ConcurrentHashMap<>();

    public Holograms(Plugin plugin) {
        this.plugin = plugin;
    }

    // ---- 정의 ----
    /** 같은 ID의 이전 홀로그램을 대신함 */
    public void put(String id, Hologram.Definition definition) {
        definitions.put(id, definition);
        refresh(id);
    }

    public void remove(String id) {
        definitions.remove(id);
        refresh(id);
    }

    private void refresh(String id) {
        Live old = live.remove(id);
        if (old != null) closeSafely(old);
        Hologram.Definition definition = definitions.get(id);
        World world = definition == null ? null : Bukkit.getWorld(definition.world());
        if (world == null) return;
        Location location = location(world, definition);
        if (world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) SnowScheduler.of(plugin).region(location).run(() -> spawn(id, definition));
    }

    private static Location location(World world, Hologram.Definition definition) {
        return new Location(world, definition.x(), definition.y(), definition.z(), definition.yaw(), definition.pitch());
    }

    // ---- 표시 ----
    private void spawn(String id, Hologram.Definition definition) {
        World world = Bukkit.getWorld(definition.world());
        if (world == null || definitions.get(id) != definition) return; // 예약한 뒤에 바뀜
        Live old = live.get(id);
        if (old != null && old.definition == definition && old.anchor.isValid()) return;
        if (old != null) close(old);
        Marker anchor = world.spawn(location(world, definition), Marker.class, created -> created.setPersistent(false));
        Live model = new Live(definition, anchor);
        live.put(id, model);
        update(model);
        int period = definition.refresh() > 0 ? definition.refresh() : separate(definition) ? 20 : 0;
        if (period > 0) SnowScheduler.of(plugin).entity(anchor).runTimer(period, period, task -> tick(task, model));
    }

    private void tick(SnowTask task, Live model) {
        if (model.closed || !model.anchor.isValid()) task.cancel();
        else update(model);
    }

    /** 플레이어마다 엔티티를 따로 만들어야 하는지 */
    private static boolean separate(Hologram.Definition definition) { return definition.perPlayer() || definition.permission() != null; }

    private void update(Live model) {
        Hologram.Definition definition = model.definition;
        if (!separate(definition)) {
            show(model, EVERYONE, null);
            return;
        }
        Location center = model.anchor.getLocation();
        SnowScheduler scheduler = SnowScheduler.of(plugin);
        Set<UUID> near = new HashSet<>();
        for (Player player : model.anchor.getWorld().getPlayers()) {
            if (!scheduler.isOwned(player) || player.getLocation().distanceSquared(center) > definition.range() * definition.range()
                    || definition.permission() != null && !player.hasPermission(definition.permission())) continue;
            near.add(player.getUniqueId());
            show(model, player.getUniqueId(), player);
        }
        for (UUID gone : List.copyOf(model.displays.keySet())) {
            if (near.contains(gone)) continue;
            model.displays.remove(gone).remove();
            model.sent.remove(gone);
        }
    }

    private void show(Live model, UUID key, Player viewer) {
        Hologram.Definition definition = model.definition;
        String text = SnowText.of(String.join("\n", definition.lines())).build(viewer);
        TextDisplay display = model.displays.get(key);
        if (display != null && display.isValid()) {
            if (!text.equals(model.sent.put(key, text))) SnowImpl.get().textAdapter().display(display, text);
            return;
        }
        TextDisplay created = model.anchor.getWorld().spawn(model.anchor.getLocation(), TextDisplay.class, entity -> {
            entity.setPersistent(false);
            if (viewer != null) entity.setVisibleByDefault(false);
            entity.setBillboard(definition.billboard());
            entity.setShadowed(definition.shadow());
            entity.setSeeThrough(definition.seeThrough());
            entity.setLineWidth(definition.lineWidth());
            entity.setViewRange((float) (definition.range() / 64)); // 1이 64블록
            if (definition.background() != null) entity.setBackgroundColor(definition.background());
            entity.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(definition.scale()), new Quaternionf()));
            SnowImpl.get().textAdapter().display(entity, text);
        });
        model.displays.put(key, created);
        model.sent.put(key, text);
        if (viewer != null) viewer.showEntity(plugin, created);
    }

    private void closeSafely(Live model) {
        try {
            SnowScheduler.of(plugin).runOwned(model.anchor.getLocation(), () -> close(model));
        } catch (RuntimeException ignored) {
            // 종료 중에는 예약하거나 엔티티를 지울 수 없음. 저장되지 않는 엔티티라 남지 않음
        }
    }

    private static void close(Live model) {
        model.closed = true;
        model.displays.values().forEach(Entity::remove);
        model.anchor.remove();
    }

    @EventHandler
    public void onLoad(ChunkLoadEvent event) {
        String world = event.getWorld().getName();
        definitions.forEach((id, definition) -> {
            if (!definition.world().equals(world) || (int) Math.floor(definition.x()) >> 4 != event.getChunk().getX()
                    || (int) Math.floor(definition.z()) >> 4 != event.getChunk().getZ()) return;
            // 청크의 엔티티까지 준비된 뒤에 만듦
            SnowScheduler.of(plugin).region(location(event.getWorld(), definition)).runLater(2, () -> spawn(id, definition));
        });
    }

    @EventHandler
    public void onUnload(ChunkUnloadEvent event) {
        live.values().removeIf(model -> model.anchor.getWorld().equals(event.getWorld())
                && model.anchor.getLocation().getBlockX() >> 4 == event.getChunk().getX() && model.anchor.getLocation().getBlockZ() >> 4 == event.getChunk().getZ());
    }

    public void stop() {
        definitions.clear();
        live.values().forEach(this::closeSafely);
        live.clear();
    }
}
