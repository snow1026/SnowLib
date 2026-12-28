package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.content.Npc;
import io.github.lumpq.snowlib.content.NpcInteractEvent;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/** 제자리에 선 NPC. 저장하지 않는 엔티티라 청크가 로드될 때마다 다시 만듦 */
final class Npcs implements Listener {
    private static final NamespacedKey NPC = Objects.requireNonNull(NamespacedKey.fromString("snowlib:npc"));
    private static final NamespacedKey MANNEQUIN = NamespacedKey.minecraft("mannequin"); // 1.21.9부터 있는, 플레이어 모습의 엔티티
    private static final int PERIOD = 2;

    record Definition(String world, double x, double y, double z, float yaw, float pitch, String type, String skin, String model, String name, double look,
                      Map<EquipmentSlot, String> equipment, String dialogue, List<String> right, List<String> left) {
        Location location(World at) { return new Location(at, x, y, z, yaw, pitch); }
    }

    private final ContentImpl content;
    private final Map<String, Entity> live = new ConcurrentHashMap<>();
    final Store<Definition> store = new Store<>(Npcs::parse, (id, npc) -> refresh(id), this::refresh);

    Npcs(ContentImpl content) {
        this.content = content;
    }

    private static Definition parse(String name, ConfigurationSection s) {
        ConfigurationSection at = s.getConfigurationSection("location");
        if (at == null) throw new IllegalArgumentException("location에 world, x, y, z를 적으세요.");
        String type = s.getString("type", s.contains("skin") ? "player" : "villager").toLowerCase(Locale.ROOT);
        if (!type.equals("player")) living(type);
        return new Definition(Yaml.required(at, "world"), at.getDouble("x"), at.getDouble("y"), at.getDouble("z"), (float) at.getDouble("yaw"), (float) at.getDouble("pitch"),
                type, s.getString("skin"), s.getString("model"), s.getString("name"), s.isBoolean("look") ? s.getBoolean("look") ? 8 : 0 : s.getDouble("look", 8),
                Yaml.equipment(s), s.getString("dialogue"), Yaml.lines(s, "right-click"), Yaml.lines(s, "left-click"));
    }

    private static EntityType living(String name) {
        NamespacedKey key = NamespacedKey.fromString(name);
        EntityType type = key == null ? null : Registry.ENTITY_TYPE.get(key);
        if (type == null || type.getEntityClass() == null || !LivingEntity.class.isAssignableFrom(type.getEntityClass()) || type == EntityType.PLAYER) {
            throw new IllegalArgumentException("NPC로 쓸 수 없는 종류: " + name);
        }
        return type;
    }

    // ---- 표시 ----
    private void refresh(String id) {
        Entity old = live.remove(id);
        if (old != null) removeSafely(old);
        Definition npc = store.get(id);
        World world = npc == null ? null : Bukkit.getWorld(npc.world());
        if (world == null) return;
        Location location = npc.location(world);
        if (world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) SnowScheduler.of(content.plugin()).region(location).run(() -> spawn(id, npc));
    }

    private void spawn(String id, Definition npc) {
        World world = Bukkit.getWorld(npc.world());
        if (world == null || store.get(id) != npc) return; // 예약한 뒤에 바뀜
        Entity old = live.get(id);
        if (old != null && old.isValid()) return;
        LivingEntity entity = create(id, npc, npc.location(world));
        live.put(id, entity);
        if (npc.model() != null) MobTexture.fromId(npc.model()).apply(entity);
        if (npc.look() > 0) SnowScheduler.of(content.plugin()).entity(entity).runTimer(PERIOD, PERIOD, task -> look(task, id, npc, entity));
    }

    private LivingEntity create(String id, Definition npc, Location location) {
        if (npc.type().equals("player")) {
            if (Registry.ENTITY_TYPE.get(MANNEQUIN) != null) {
                LivingEntity entity = (LivingEntity) Bukkit.getEntityFactory().createEntitySnapshot(mannequin(npc.skin())).createEntity(location);
                dress(entity, id, npc);
                return entity;
            }
            content.plugin().getLogger().warning("NPC '" + id + "': 플레이어 모습은 1.21.9부터 쓸 수 있어 주민으로 표시합니다.");
        }
        EntityType type = npc.type().equals("player") ? EntityType.VILLAGER : living(npc.type());
        return (LivingEntity) Objects.requireNonNull(location.getWorld()).spawn(location, Objects.requireNonNull(type.getEntityClass()), created -> dress((LivingEntity) created, id, npc));
    }

    /** @param skin 플레이어 이름이나 textures 값(base64); 없으면 기본 스킨 */
    static String mannequin(String skin) {
        String profile = skin == null ? "" : skin.length() <= 16 ? ",profile:{name:" + quote(skin) + "}"
                : ",profile:{properties:[{name:\"textures\",value:" + quote(skin) + "}]}";
        return "{id:\"minecraft:mannequin\",immovable:1b,hide_description:1b" + profile + "}";
    }

    private static String quote(String text) {
        if (!text.matches("[A-Za-z0-9_+/=]+")) throw new IllegalArgumentException("skin은 플레이어 이름이나 textures 값이어야 합니다: " + text);
        return '"' + text + '"';
    }

    private void dress(LivingEntity entity, String id, Definition npc) {
        entity.setPersistent(false);
        entity.getPersistentDataContainer().set(NPC, PersistentDataType.STRING, id);
        entity.setSilent(true); // 무적으로 만들면 때려도 이벤트가 오지 않아 왼쪽 클릭을 알 수 없으므로 피해 이벤트를 취소함
        entity.setGravity(false);
        entity.setAI(false);
        entity.setCollidable(false);
        SnowImpl.get().adapter().keep(entity);
        if (npc.name() != null) {
            SnowImpl.get().textAdapter().customName(entity, SnowText.of(npc.name()).build());
            entity.setCustomNameVisible(true);
        }
        Mobs.equip(entity, npc.equipment(), content);
    }

    /** 가까운 플레이어를 바라보고, 아무도 없으면 원래 방향으로 돌아감 */
    private void look(SnowTask task, String id, Definition npc, LivingEntity entity) {
        if (live.get(id) != entity || !entity.isValid()) {
            task.cancel();
            return;
        }
        Location eye = entity.getEyeLocation();
        Player nearest = null;
        double best = npc.look() * npc.look();
        for (Entity near : entity.getNearbyEntities(npc.look(), npc.look(), npc.look())) {
            if (!(near instanceof Player player)) continue;
            double distance = player.getLocation().distanceSquared(eye);
            if (distance < best && distance > 0.01) {
                nearest = player;
                best = distance;
            }
        }
        Location to = nearest == null ? npc.location(entity.getWorld()) : eye.setDirection(nearest.getEyeLocation().subtract(eye).toVector());
        if (Math.abs(to.getYaw() - entity.getLocation().getYaw()) > 1 || Math.abs(to.getPitch() - entity.getLocation().getPitch()) > 1) entity.setRotation(to.getYaw(), to.getPitch());
    }

    // ---- 클릭 ----
    String idOf(Entity entity) { return entity == null ? null : entity.getPersistentDataContainer().get(NPC, PersistentDataType.STRING); }

    Entity entity(String id) {
        Entity entity = live.get(id);
        return entity != null && entity.isValid() ? entity : null;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(PlayerInteractEntityEvent event) {
        String id = idOf(event.getRightClicked());
        if (id == null) return;
        event.setCancelled(true); // 주민 거래 같은 바닐라 동작을 막음
        if (event.getHand() == EquipmentSlot.HAND) use(event.getPlayer(), id, event.getRightClicked(), false);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDamage(EntityDamageEvent event) {
        String id = idOf(event.getEntity());
        if (id == null) return;
        event.setCancelled(true);
        if (event instanceof EntityDamageByEntityEvent hit && hit.getDamager() instanceof Player player) use(player, id, event.getEntity(), true);
    }

    private void use(Player player, String id, Entity entity, boolean left) {
        Definition npc = store.get(id);
        if (npc == null) return;
        NpcInteractEvent event = new NpcInteractEvent(player, new Npc(id), entity, left);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return;
        Plugin owner = store.owner(id);
        SnowRegistry.actions().run(left ? npc.left() : npc.right(), new ActionContext(player, owner, null, entity));
        if (!left && npc.dialogue() != null && !content.startDialogue(npc.dialogue(), player, entity)) {
            owner.getLogger().warning("NPC '" + id + "'의 대화를 찾을 수 없습니다: " + npc.dialogue());
        }
    }

    // ---- 수명 ----
    @EventHandler
    public void onLoad(ChunkLoadEvent event) {
        String world = event.getWorld().getName();
        store.forEach((id, npc) -> {
            if (!npc.world().equals(world) || (int) Math.floor(npc.x()) >> 4 != event.getChunk().getX() || (int) Math.floor(npc.z()) >> 4 != event.getChunk().getZ()) return;
            SnowScheduler.of(content.plugin()).region(npc.location(event.getWorld())).runLater(2, () -> spawn(id, npc)); // 청크의 엔티티까지 준비된 뒤
        });
    }

    @EventHandler
    public void onUnload(ChunkUnloadEvent event) {
        live.values().removeIf(entity -> entity.getWorld().equals(event.getWorld()) && entity.getLocation().getBlockX() >> 4 == event.getChunk().getX()
                && entity.getLocation().getBlockZ() >> 4 == event.getChunk().getZ());
    }

    private void removeSafely(Entity entity) {
        try {
            SnowScheduler.of(content.plugin()).runOwned(entity, () -> {
                MobTexture.clear(entity);
                entity.remove();
            });
        } catch (RuntimeException ignored) {
            // 종료 중에는 예약하거나 엔티티를 지울 수 없음. 저장되지 않는 엔티티라 남지 않음
        }
    }

    void stop() {
        live.values().forEach(this::removeSafely);
        live.clear();
    }
}
