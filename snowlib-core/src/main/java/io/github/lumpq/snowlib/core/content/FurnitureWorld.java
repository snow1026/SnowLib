package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.content.Furniture;
import io.github.lumpq.snowlib.content.FurnitureBreakEvent;
import io.github.lumpq.snowlib.content.FurnitureInteractEvent;
import io.github.lumpq.snowlib.content.FurniturePlaceEvent;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 가구 하나는 모델을 보여 주는 Item Display와 클릭을 받는 Interaction으로 이루어짐. 둘 다 월드에 저장되므로 따로 복원하지 않고,
 * 함께 놓은 방벽과 빛 블록의 위치는 Interaction에 적어 둠.
 */
public final class FurnitureWorld implements Listener {
    /** 설치용 아이템과 Interaction에 적는 가구 ID */
    static final NamespacedKey FURNITURE = key("furniture");
    private static final NamespacedKey DISPLAY = key("furniture_display"); // Interaction → Item Display의 UUID
    private static final NamespacedKey OWNER = key("furniture_owner"); // Item Display → Interaction의 UUID
    private static final NamespacedKey BLOCKS = key("furniture_blocks");
    private static final NamespacedKey YAW = key("furniture_yaw");
    private static final NamespacedKey SEAT = key("furniture_seat");
    private static final double SKIN = 0.01; // 방벽보다 살짝 커야 클릭이 방벽에 막히지 않음

    /** 앉아 있는 플레이어. from은 일어날 때 돌아갈 곳 */
    private record Sitting(ItemDisplay seat, UUID furniture, int index, Location from) {}

    private final ContentImpl content;
    private final Map<UUID, Sitting> sitting = new ConcurrentHashMap<>(); // 플레이어별

    FurnitureWorld(ContentImpl content) {
        this.content = content;
    }

    private static NamespacedKey key(String name) { return Objects.requireNonNull(NamespacedKey.fromString("snowlib:" + name)); }

    // ---- 설치 ----
    Entity place(String id, Block block, float yaw) {
        ContentImpl.Owned<Furniture.Definition> found = content.furnitureDefinition(id);
        if (found == null) return null;
        Furniture.Definition definition = found.value();
        boolean wide = definition.solid().stream().anyMatch(cell -> cell.getBlockX() != 0 || cell.getBlockZ() != 0);
        float step = 360f / (wide ? 4 : definition.directions());
        float facing = Location.normalizeYaw(Math.round(yaw / step) * step);

        List<Block> solid = definition.solid().stream().map(cell -> {
            Vector turned = turn(cell, facing);
            return block.getRelative((int) Math.round(turned.getX()), cell.getBlockY(), (int) Math.round(turned.getZ()));
        }).toList();
        for (Block cell : solid) if (!free(cell) || occupied(cell)) return null;

        Map<Block, String> blocks = new LinkedHashMap<>();
        solid.forEach(cell -> blocks.put(cell, "barrier"));
        if (definition.light() > 0) {
            Block lamp = blocks.containsKey(block) ? block.getRelative(0, (int) Math.ceil(definition.height()), 0) : block;
            if (free(lamp)) blocks.putIfAbsent(lamp, "light");
        }
        blocks.forEach((cell, kind) -> {
            if (kind.equals("barrier")) cell.setType(Material.BARRIER);
            else light(cell, definition.light());
        });

        Location base = block.getLocation().add(0.5, 0, 0.5);
        double inflate = blocks.containsValue("barrier") ? SKIN : 0;
        Interaction hitbox = block.getWorld().spawn(base.clone().subtract(0, inflate, 0), Interaction.class, created -> {
            created.setInteractionWidth((float) (definition.width() + inflate * 2));
            created.setInteractionHeight((float) (definition.height() + inflate * 2));
            created.setResponsive(true);
            PersistentDataContainer data = created.getPersistentDataContainer();
            data.set(FURNITURE, PersistentDataType.STRING, id);
            data.set(YAW, PersistentDataType.FLOAT, facing);
            StringJoiner text = new StringJoiner(";");
            blocks.forEach((cell, kind) -> text.add(cell.getX() + "," + cell.getY() + "," + cell.getZ() + "," + kind));
            data.set(BLOCKS, PersistentDataType.STRING, text.toString());
        });
        float scale = (float) definition.scale();
        Location at = base.clone().add(turn(definition.offset(), facing)).add(0, 0.5 * scale, 0); // 모델의 한가운데가 엔티티 위치에 옴
        at.setYaw(facing);
        ItemDisplay display = block.getWorld().spawn(at, ItemDisplay.class, created -> {
            created.setItemStack(SnowItem.of(definition.item().build()).texture(definition.model()).build());
            created.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            created.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
            created.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, hitbox.getUniqueId().toString());
        });
        hitbox.getPersistentDataContainer().set(DISPLAY, PersistentDataType.STRING, display.getUniqueId().toString());
        return hitbox;
    }

    /** 앞면이 북쪽(yaw 180)일 때의 상대 위치를 실제 방향으로 돌림 */
    static Vector turn(Vector local, float yaw) {
        double angle = Math.toRadians(yaw - 180);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vector(local.getX() * cos - local.getZ() * sin, local.getY(), local.getX() * sin + local.getZ() * cos);
    }

    private static boolean free(Block block) {
        return block.getY() >= block.getWorld().getMinHeight() && block.getY() < block.getWorld().getMaxHeight()
                && (block.getType().isAir() || block.getType() == Material.LIGHT || Tag.REPLACEABLE.isTagged(block.getType()) && !block.isLiquid());
    }

    /** 방벽 안에 몹이나 플레이어가 끼지 않게 함 */
    private static boolean occupied(Block block) {
        return block.getWorld().getNearbyEntities(BoundingBox.of(block)).stream().anyMatch(entity -> entity instanceof LivingEntity
                && !(entity instanceof Player player && player.getGameMode() == GameMode.SPECTATOR));
    }

    public static void light(Block block, int level) {
        Levelled data = (Levelled) Bukkit.createBlockData(Material.LIGHT);
        data.setLevel(level);
        block.setBlockData(data, false);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(PlayerInteractEvent event) {
        Block clicked = event.getClickedBlock();
        ItemStack item = event.getItem();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || clicked == null || item == null || event.getHand() == null
                || event.useItemInHand() == Event.Result.DENY) return;
        String id = SnowItem.get(item, FURNITURE, PersistentDataType.STRING);
        if (id == null) return;
        Player player = event.getPlayer();
        if (!player.isSneaking() && event.useInteractedBlock() != Event.Result.DENY && CustomItems.opens(clicked)) return;
        event.setCancelled(true);
        ContentImpl.Owned<Furniture.Definition> found = content.furnitureDefinition(id);
        if (found == null || player.getGameMode() == GameMode.ADVENTURE) return;

        boolean replace = clicked.getType() == Material.LIGHT || Tag.REPLACEABLE.isTagged(clicked.getType());
        BlockFace face = replace ? BlockFace.UP : event.getBlockFace();
        Block target = replace ? clicked : clicked.getRelative(face);
        Furniture.Surface surface = switch (face) {
            case UP -> Furniture.Surface.FLOOR;
            case DOWN -> Furniture.Surface.CEILING;
            default -> Furniture.Surface.WALL;
        };
        if (!found.value().surfaces().contains(surface) || !free(target) || taken(target)) return;
        if (!Probe.canPlace(player, target, clicked, item, event.getHand())) return;
        Furniture furniture = new Furniture(id);
        FurniturePlaceEvent custom = new FurniturePlaceEvent(target, player, furniture);
        Bukkit.getPluginManager().callEvent(custom);
        if (custom.isCancelled()) return;

        float yaw = surface == Furniture.Surface.WALL ? yaw(face) : player.getLocation().getYaw() + 180; // 앞면이 플레이어를 봄
        Entity placed = place(id, target, yaw);
        if (placed == null) return;
        target.getWorld().playSound(placed.getLocation(), Sound.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 1, 0.8f);
        player.swingMainHand();
        if (player.getGameMode() != GameMode.CREATIVE) {
            ItemStack left = item.clone();
            left.setAmount(item.getAmount() - 1);
            player.getInventory().setItem(event.getHand(), left.getAmount() > 0 ? left : null);
        }
        CustomItems.run(player, found.owner(), found.value().actions().getOrDefault("place", List.of()));
    }

    /** 같은 칸에 다른 가구가 이미 있는지 */
    private static boolean taken(Block block) {
        return block.getWorld().getNearbyEntities(BoundingBox.of(block).expand(-0.25)).stream().anyMatch(entity ->
                entity instanceof Interaction && cell(entity).equals(block) && idOf(entity) != null);
    }

    private static float yaw(BlockFace face) {
        return switch (face) {
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> -90;
            default -> 0;
        };
    }

    // ---- 조회와 제거 ----
    private static String idOf(Entity entity) { return entity.getPersistentDataContainer().get(FURNITURE, PersistentDataType.STRING); }

    Furniture of(Entity entity) {
        Entity hitbox = hitbox(entity);
        return hitbox == null ? null : new Furniture(idOf(hitbox));
    }

    /** 가구가 놓인 칸 */
    private static Block cell(Entity hitbox) { return hitbox.getLocation().add(0, SKIN * 2, 0).getBlock(); }

    /** 가구에 속한 어느 엔티티든 Interaction으로 바꿈 */
    private static Entity hitbox(Entity entity) {
        if (entity == null) return null;
        if (entity instanceof Interaction) return idOf(entity) == null ? null : entity;
        Entity owner = linked(entity, OWNER);
        return owner == null || idOf(owner) == null ? null : owner;
    }

    private static Entity linked(Entity entity, NamespacedKey key) {
        String id = entity.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        return id == null ? null : Bukkit.getEntity(UUID.fromString(id));
    }

    boolean remove(Entity entity) {
        Entity hitbox = hitbox(entity);
        if (hitbox == null) return false;
        sitting.forEach((player, value) -> {
            if (value.furniture().equals(hitbox.getUniqueId())) value.seat().eject(); // onDismount가 뒷정리를 함
        });
        String blocks = hitbox.getPersistentDataContainer().getOrDefault(BLOCKS, PersistentDataType.STRING, "");
        for (String entry : blocks.split(";")) {
            String[] part = entry.split(",");
            if (part.length != 4) continue;
            Block block = hitbox.getWorld().getBlockAt(Integer.parseInt(part[0]), Integer.parseInt(part[1]), Integer.parseInt(part[2]));
            if (block.getType() == (part[3].equals("light") ? Material.LIGHT : Material.BARRIER)) block.setType(Material.AIR);
        }
        Entity display = linked(hitbox, DISPLAY);
        if (display != null) display.remove();
        hitbox.remove();
        return true;
    }

    /** Interaction을 때리면 피해가 없어도 이벤트가 옴 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        String id = event.getEntity() instanceof Interaction ? idOf(event.getEntity()) : null;
        if (id == null) return;
        event.setCancelled(true);
        if (event.getDamager() instanceof Player player) breakBy(player, event.getEntity(), id);
    }

    private boolean breakBy(Player player, Entity hitbox, String id) {
        if (player.getGameMode() == GameMode.ADVENTURE || player.getGameMode() == GameMode.SPECTATOR) return false;
        Location location = cell(hitbox).getLocation().add(0.5, 0, 0.5);
        if (!Probe.canBreak(player, cell(hitbox))) return false;
        ContentImpl.Owned<Furniture.Definition> found = content.furnitureDefinition(id);
        List<ItemStack> drops = new ArrayList<>();
        if (found != null && player.getGameMode() != GameMode.CREATIVE && !"".equals(found.value().drop()) && found.value().amount() > 0) {
            String drop = found.value().drop() == null ? id : found.value().drop();
            List<ItemStack> items = content.drops(drop, found.value().amount(), player, player.getInventory().getItemInMainHand());
            if (items == null) content.plugin().getLogger().warning("가구 '" + id + "'의 drop을 찾을 수 없습니다: " + drop);
            else drops.addAll(items);
        }
        FurnitureBreakEvent event = new FurnitureBreakEvent(hitbox, player, new Furniture(id), drops);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !remove(hitbox)) return false;
        location.getWorld().playSound(location, Sound.BLOCK_WOOD_BREAK, SoundCategory.BLOCKS, 1, 0.8f);
        for (ItemStack drop : event.getDrops()) location.getWorld().dropItemNaturally(location.clone().add(0, 0.3, 0), drop);
        if (found != null) CustomItems.run(player, found.owner(), found.value().actions().getOrDefault("break", List.of()));
        return true;
    }

    /** 크리에이티브에서는 방벽을 직접 부술 수 있음 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.BARRIER || Probe.active()) return;
        String cell = block.getX() + "," + block.getY() + "," + block.getZ() + ",barrier";
        for (Entity entity : block.getWorld().getNearbyEntities(BoundingBox.of(block).expand(8), entity -> entity instanceof Interaction)) {
            String id = idOf(entity);
            String blocks = entity.getPersistentDataContainer().get(BLOCKS, PersistentDataType.STRING);
            if (id == null || blocks == null || !Arrays.asList(blocks.split(";")).contains(cell)) continue;
            event.setCancelled(!breakBy(event.getPlayer(), entity, id));
            return;
        }
    }

    // ---- 클릭과 앉기 ----
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(PlayerInteractEntityEvent event) {
        String id = event.getRightClicked() instanceof Interaction ? idOf(event.getRightClicked()) : null;
        if (id == null || event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        FurnitureInteractEvent custom = new FurnitureInteractEvent(event.getRightClicked(), player, new Furniture(id));
        Bukkit.getPluginManager().callEvent(custom);
        ContentImpl.Owned<Furniture.Definition> found = content.furnitureDefinition(id);
        if (custom.isCancelled() || found == null) return;
        CustomItems.run(player, found.owner(), found.value().actions().getOrDefault("right-click", List.of()));
        if (!player.isSneaking() && !player.isInsideVehicle()) sit(player, event.getRightClicked(), found.value());
    }

    private void sit(Player player, Entity hitbox, Furniture.Definition definition) {
        float yaw = hitbox.getPersistentDataContainer().getOrDefault(YAW, PersistentDataType.FLOAT, 0f);
        for (int i = 0; i < definition.seats().size(); i++) {
            int index = i;
            if (sitting.values().stream().anyMatch(other -> other.furniture().equals(hitbox.getUniqueId()) && other.index() == index)) continue;
            Location location = cell(hitbox).getLocation().add(0.5, 0, 0.5).add(turn(definition.seats().get(i), yaw));
            location.setYaw(yaw);
            ItemDisplay seat = hitbox.getWorld().spawn(location, ItemDisplay.class, created -> {
                created.setPersistent(false);
                created.getPersistentDataContainer().set(SEAT, PersistentDataType.BYTE, (byte) 1);
            });
            sitting.put(player.getUniqueId(), new Sitting(seat, hitbox.getUniqueId(), i, player.getLocation()));
            if (!seat.addPassenger(player)) {
                sitting.remove(player.getUniqueId());
                seat.remove();
            }
            return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (event.getEntity() instanceof Player player) stand(player);
    }

    /** 앉은 채로 나가면 자리가 플레이어 데이터에 저장되므로 먼저 일으킴 */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Sitting value = sitting.remove(event.getPlayer().getUniqueId());
        if (value == null) return;
        event.getPlayer().leaveVehicle();
        value.seat().remove();
    }

    /** 의자에 막는 블록이 있으면 그 안에 끼므로 앉기 전의 자리로 돌려보냄 */
    private void stand(Player player) {
        Sitting value = sitting.remove(player.getUniqueId());
        if (value == null) return;
        SnowScheduler scheduler = SnowScheduler.of(content.plugin());
        scheduler.entity(value.seat()).run(value.seat()::remove);
        scheduler.entity(player).run(() -> {
            if (!player.isOnline() || player.isDead() || player.isInsideVehicle()) return;
            Location from = value.from().clone();
            Location now = player.getLocation();
            if (!Objects.equals(from.getWorld(), now.getWorld()) || from.distanceSquared(now) > 25) return; // 다른 곳으로 순간이동한 경우
            from.setYaw(now.getYaw());
            from.setPitch(now.getPitch());
            scheduler.teleport(player, from);
        });
    }

    void stop() {
        for (Sitting value : sitting.values()) {
            try {
                SnowScheduler.of(content.plugin()).runOwned(value.seat(), value.seat()::remove);
            } catch (RuntimeException ignored) {
                // 종료 중에는 예약이 거부될 수 있음. 저장되지 않는 엔티티라 남지 않음
            }
        }
        sitting.clear();
    }
}
