package io.github.lumpq.snowlib.core.pack;

import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.pack.engine.AssetId;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 투명하게 만든 몹에 Item Display를 태워 모델을 보여 줌. Display는 저장하지 않고 몹에 적힌 ID로 다시 만듦 */
public final class MobModels implements Listener {
    private static final NamespacedKey MODEL = key("mob_model");
    private static final NamespacedKey DISPLAY = key("mob_display");
    private static final int PERIOD = 2;
    private static final float HALF_BLOCK = 0.5f; // 모델의 y=0은 Display 중심에서 반 블록 아래

    private record Shown(ItemDisplay display, AssetId id) {}

    private final Plugin plugin;
    private final SnowPackImpl pack;
    private final Map<UUID, Shown> shown = new ConcurrentHashMap<>();

    MobModels(Plugin plugin, SnowPackImpl pack) {
        this.plugin = plugin;
        this.pack = pack;
    }

    private static NamespacedKey key(String name) { return Objects.requireNonNull(NamespacedKey.fromString("snowlib:" + name)); }

    // ---- 적용 ----
    void apply(Entity entity, MobTexture texture) {
        if (entity instanceof Player) throw new IllegalArgumentException("플레이어에게는 몹 모델을 적용할 수 없습니다.");
        entity.getPersistentDataContainer().set(MODEL, PersistentDataType.STRING, texture.id());
        show(entity, texture.id());
    }

    void clear(Entity entity) {
        if (!entity.getPersistentDataContainer().has(MODEL, PersistentDataType.STRING)) return;
        entity.getPersistentDataContainer().remove(MODEL);
        remove(entity.getUniqueId());
        if (entity instanceof LivingEntity living) living.setInvisible(false);
    }

    private void show(Entity entity, String text) {
        AssetId id = pack.parse(text);
        remove(entity.getUniqueId());
        ItemStack item = pack.mobItem(id);
        float scale = pack.mobScale(id);
        ItemDisplay display = entity.getWorld().spawn(entity.getLocation(), ItemDisplay.class, created -> {
            created.setPersistent(false);
            created.getPersistentDataContainer().set(DISPLAY, PersistentDataType.STRING, text);
            created.setItemStack(item);
            created.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            created.setTeleportDuration(PERIOD);
            place(created, (float) entity.getHeight(), scale);
        });
        if (entity instanceof LivingEntity living) living.setInvisible(true);
        entity.addPassenger(display);
        shown.put(entity.getUniqueId(), new Shown(display, id));
        SnowScheduler.of(plugin).entity(display).runTimer(1, PERIOD, task -> follow(task, entity, display));
    }

    /** 타는 높이는 몹마다 다르므로 실제 위치를 재서 발이 바닥에 닿게 함 */
    private void follow(SnowTask task, Entity entity, ItemDisplay display) {
        Shown current = shown.get(entity.getUniqueId());
        if (current == null || current.display() != display || !entity.isValid()) {
            task.cancel();
            display.remove();
            shown.computeIfPresent(entity.getUniqueId(), (key, value) -> value.display() == display ? null : value);
            return;
        }
        if (!entity.equals(display.getVehicle()) && !entity.addPassenger(display)) return;
        place(display, (float) (display.getLocation().getY() - entity.getLocation().getY()), pack.mobScale(current.id()));
        float yaw = entity.getLocation().getYaw();
        if (Math.abs(yaw - display.getLocation().getYaw()) > 1) display.setRotation(yaw, 0);
    }

    /** 바뀐 것이 있을 때만 보냄 */
    private static void place(ItemDisplay display, float height, float scale) {
        Transformation old = display.getTransformation();
        float y = HALF_BLOCK - height;
        if (Math.abs(old.getTranslation().y() - y) < 0.01f && Math.abs(old.getScale().x() - scale) < 0.001f) return;
        display.setTransformation(new Transformation(new Vector3f(0, y, 0), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
    }

    private void remove(UUID entity) {
        Shown old = shown.remove(entity);
        if (old != null) old.display().remove();
    }

    // ---- 수명 ----
    void start() {
        if (pack.isFolia()) return; // 다른 리전의 엔티티를 여기서 만질 수 없음. 로드 이벤트로 처리됨
        for (World world : Bukkit.getWorlds()) world.getEntities().forEach(this::restore);
    }

    void stop() {
        for (Shown value : shown.values()) {
            try {
                SnowScheduler.of(plugin).runOwned(value.display(), value.display()::remove);
            } catch (RuntimeException ignored) {
                // 종료 중에는 예약이 거부될 수 있음. 저장되지 않는 엔티티라 남지 않음
            }
        }
        shown.clear();
    }

    private void restore(Entity entity) {
        if (entity.getPersistentDataContainer().has(DISPLAY, PersistentDataType.STRING)) {
            if (shown.values().stream().noneMatch(value -> value.display().equals(entity))) entity.remove();
            return;
        }
        String id = entity.getPersistentDataContainer().get(MODEL, PersistentDataType.STRING);
        if (id != null && !shown.containsKey(entity.getUniqueId())) show(entity, id);
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            var data = entity.getPersistentDataContainer();
            if (!data.has(MODEL, PersistentDataType.STRING) && !data.has(DISPLAY, PersistentDataType.STRING)) continue;
            SnowScheduler.of(plugin).entity(entity).run(() -> restore(entity)); // 로드가 끝난 뒤에 스폰해야 안전함
        }
    }

    @EventHandler
    public void onUnload(EntitiesUnloadEvent event) {
        event.getEntities().forEach(entity -> shown.remove(entity.getUniqueId()));
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) { remove(event.getEntity().getUniqueId()); }
}
