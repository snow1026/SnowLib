package io.github.lumpq.snowlib.core.pack;

import io.github.lumpq.snowlib.pack.MobPartDamageEvent;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.pack.engine.AssetId;
import io.github.lumpq.snowlib.pack.engine.MobAnimation;
import io.github.lumpq.snowlib.pack.engine.MobRig;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** 투명하게 만든 몹에 부분별 Item Display를 태워 모델을 보여 줌. Display는 저장하지 않고 몹에 적힌 ID로 다시 만듦 */
public final class MobModels implements Listener {
    private static final NamespacedKey MODEL = key("mob_model");
    private static final NamespacedKey DISPLAY = key("mob_display");
    private static final NamespacedKey HITBOX = key("mob_hitbox");
    private static final int PERIOD = 2;
    private static final double REACH = 8; // 부위를 찾아볼 거리(블록)
    private static final int HURT_TICKS = 10; // 바닐라 몹이 빨갛게 보이는 시간
    private static final Color HURT = Color.fromRGB(0xFF6060);
    private static final double MOVING = 0.02 * 0.02; // 한 주기에 이보다 멀리 움직이면 걷는 것으로 봄

    /** 화면에 보이는 모델 하나. 몹을 소유한 스레드에서만 바꿈 */
    private static final class Shown {
        final Entity entity;
        final MobRig rig;
        final List<ItemDisplay> displays = new ArrayList<>(); // 큐브가 없는 뼈대는 null
        final List<Transformation> sent = new ArrayList<>();
        Location last;
        String animation;
        String requested;
        int ticks;
        int hurt; // 원래 색으로 돌아갈 때까지 남은 틱
        final List<Interaction> boxes = new ArrayList<>(); // rig.hitboxes()와 같은 순서
        MobRig.Hitbox hit; // 지금 처리 중인 공격이 맞은 부위
        boolean dying; // 몹은 이미 죽었고 사망 애니메이션만 남음
        float height;

        Shown(Entity entity, MobRig rig) {
            this.entity = entity;
            this.rig = rig;
            this.last = entity.getLocation();
        }

        /** 요청한 움직임이 우선이고, 없으면 걷기나 서 있기 */
        MobAnimation next() {
            if (dying) {
                ticks += PERIOD;
                return rig.animations().get("death");
            }
            Location now = entity.getLocation();
            double x = now.getX() - last.getX();
            double z = now.getZ() - last.getZ();
            last = now;
            MobAnimation asked = requested == null ? null : rig.animations().get(requested);
            if (asked != null && requested.equals(animation) && asked.finished(ticks / 20.0)) {
                requested = null;
                asked = null;
            }
            String name = asked != null ? requested : x * x + z * z > MOVING && rig.animations().containsKey("walk") ? "walk" : "idle";
            if (!name.equals(animation)) {
                animation = name;
                ticks = 0;
            }
            ticks += PERIOD;
            return rig.animations().get(name);
        }
    }

    private final Plugin plugin;
    private final SnowPackImpl pack;
    private final Map<UUID, Shown> shown = new ConcurrentHashMap<>();
    private final Map<UUID, Shown> boxes = new ConcurrentHashMap<>(); // 히트박스 엔티티별
    private final Set<Shown> dying = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Entity> waiting = new ConcurrentHashMap<>(); // 아직 팩에 모델이 없는 몹

    MobModels(Plugin plugin, SnowPackImpl pack) {
        this.plugin = plugin;
        this.pack = pack;
    }

    private static NamespacedKey key(String name) { return Objects.requireNonNull(NamespacedKey.fromString("snowlib:" + name)); }

    // ---- 적용 ----
    void apply(Entity entity, MobTexture texture) {
        if (entity instanceof Player) throw new IllegalArgumentException("플레이어에게는 몹 모델을 적용할 수 없습니다.");
        entity.getPersistentDataContainer().set(MODEL, PersistentDataType.STRING, texture.id());
        show(entity);
        play(entity, "spawn");
    }

    void clear(Entity entity) {
        if (!entity.getPersistentDataContainer().has(MODEL, PersistentDataType.STRING)) return;
        entity.getPersistentDataContainer().remove(MODEL);
        remove(entity.getUniqueId());
        if (entity instanceof LivingEntity living) living.setInvisible(false);
    }

    boolean play(Entity entity, String animation) {
        Shown current = shown.get(entity.getUniqueId());
        if (current == null) return false;
        if (animation != null && !current.rig.animations().containsKey(animation)) return false;
        current.requested = animation;
        current.animation = null; // 같은 움직임도 처음부터 다시 재생
        return true;
    }

    private void show(Entity entity) {
        remove(entity.getUniqueId());
        String text = entity.getPersistentDataContainer().get(MODEL, PersistentDataType.STRING);
        if (text == null) return;
        AssetId id = pack.parse(text);
        MobRig rig = pack.mobRig(id);
        if (rig == null) {
            waiting.put(entity.getUniqueId(), entity);
            return;
        }
        Shown model = new Shown(entity, rig);
        List<MobRig.Pose> poses = rig.pose(null, 0);
        Location location = entity.getLocation();
        location.setPitch(0);
        for (int i = 0; i < poses.size(); i++) {
            AssetId item = rig.bones().get(i).item();
            Transformation start = transformation(poses.get(i), (float) entity.getHeight());
            model.sent.add(start);
            model.displays.add(item == null ? null : entity.getWorld().spawn(location, ItemDisplay.class, created -> {
                created.setPersistent(false);
                created.getPersistentDataContainer().set(DISPLAY, PersistentDataType.STRING, text);
                created.setItemStack(pack.mobItem(item, Color.WHITE));
                created.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                created.setTeleportDuration(PERIOD);
                created.setInterpolationDuration(PERIOD);
                created.setTransformation(start);
            }));
        }
        if (entity instanceof LivingEntity living) living.setInvisible(true);
        shown.put(entity.getUniqueId(), model);
        ItemDisplay anchor = null;
        for (ItemDisplay display : model.displays) {
            if (display == null) continue;
            entity.addPassenger(display);
            if (anchor == null) anchor = display;
        }
        if (anchor == null) return;
        spawnBoxes(model, text, poses);
        ItemDisplay first = anchor;
        SnowScheduler.of(plugin).entity(first).runTimer(1, PERIOD, task -> update(task, model, first));
    }

    private void update(SnowTask task, Shown model, ItemDisplay anchor) {
        Entity entity = model.entity;
        if (model.dying) {
            if (model.ticks / 20.0 >= model.rig.animations().get("death").length()) {
                task.cancel();
                dying.remove(model);
                discard(model);
                return;
            }
        } else if (shown.get(entity.getUniqueId()) != model || !entity.isValid()) {
            task.cancel();
            discard(model);
            shown.remove(entity.getUniqueId(), model);
            return;
        }
        for (ItemDisplay display : model.displays) {
            if (!model.dying && display != null && !entity.equals(display.getVehicle()) && !entity.addPassenger(display)) return;
        }
        if (model.hurt > 0 && (model.hurt -= PERIOD) <= 0) paint(model, Color.WHITE);
        // 타는 높이는 몹마다 다르므로 실제 위치를 재서 발이 바닥에 닿게 함
        // 죽은 몹은 1초 뒤 사라지고 모델은 마지막 자리에 남음
        if (!model.dying || entity.equals(anchor.getVehicle())) model.height = (float) (anchor.getLocation().getY() - entity.getLocation().getY());
        float height = model.height;
        List<MobRig.Pose> poses = model.rig.pose(model.next(), model.ticks / 20.0);
        float yaw = entity.getLocation().getYaw();
        boolean turned = Math.abs(yaw - anchor.getLocation().getYaw()) > 1;
        for (int i = 0; i < poses.size(); i++) {
            ItemDisplay display = model.displays.get(i);
            if (display == null) continue;
            Transformation next = transformation(poses.get(i), height);
            if (!close(model.sent.get(i), next)) {
                model.sent.set(i, next);
                display.setInterpolationDelay(0);
                display.setTransformation(next);
            }
            if (turned) display.setRotation(yaw, 0);
        }
        moveBoxes(model, poses);
    }

    // ---- 히트박스 ----
    private void spawnBoxes(Shown model, String text, List<MobRig.Pose> poses) {
        for (MobRig.Hitbox part : model.rig.hitboxes()) {
            Interaction box = model.entity.getWorld().spawn(place(model, part, poses), Interaction.class, created -> {
                created.setPersistent(false);
                created.setInteractionWidth(part.width());
                created.setInteractionHeight(part.height());
                created.setResponsive(true);
                created.getPersistentDataContainer().set(DISPLAY, PersistentDataType.STRING, text);
                created.getPersistentDataContainer().set(HITBOX, PersistentDataType.STRING, part.name());
            });
            model.boxes.add(box);
            boxes.put(box.getUniqueId(), model);
        }
    }

    private void moveBoxes(Shown model, List<MobRig.Pose> poses) {
        for (int i = 0; i < model.boxes.size(); i++) {
            Interaction box = model.boxes.get(i);
            Location next = place(model, model.rig.hitboxes().get(i), poses);
            if (box.getLocation().distanceSquared(next) > 0.0004) SnowScheduler.of(plugin).teleport(box, next);
        }
    }

    /** Interaction의 위치는 상자 바닥의 한가운데임 */
    private static Location place(Shown model, MobRig.Hitbox part, List<MobRig.Pose> poses) {
        Location location = model.entity.getLocation();
        Vector3f offset = part.offset(poses).rotateY((float) Math.toRadians(-location.getYaw()));
        location.add(offset.x, offset.y - part.height() / 2, offset.z);
        location.setPitch(0);
        return location;
    }

    /** 히트박스를 때리면 같은 공격을 몹에게 넘김. 무기, 인챈트, 치명타가 그대로 적용됨 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttackBox(EntityDamageByEntityEvent event) {
        Shown model = boxes.get(event.getEntity().getUniqueId());
        if (model == null) return;
        event.setCancelled(true);
        if (event.getDamager() instanceof Player player && !player.equals(model.entity)) {
            hit(model, event.getEntity(), () -> player.attack(model.entity));
        }
    }

    /** 화살은 몹에게 직접 피해를 주고, 나머지 발사체는 히트박스를 통과해 몹 자체에 맞게 함 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProjectile(ProjectileHitEvent event) {
        Shown model = event.getHitEntity() == null ? null : boxes.get(event.getHitEntity().getUniqueId());
        if (model == null) return;
        event.setCancelled(true);
        if (!(event.getEntity() instanceof AbstractArrow arrow) || arrow instanceof Trident || model.entity.equals(arrow.getShooter())
                || !(model.entity instanceof LivingEntity living)) return;
        double damage = Math.ceil(arrow.getVelocity().length() * arrow.getDamage());
        if (arrow.isCritical()) damage += ThreadLocalRandom.current().nextInt((int) (damage / 2) + 2);
        double amount = damage;
        DamageSource.Builder source = DamageSource.builder(DamageType.ARROW).withDirectEntity(arrow);
        if (arrow.getShooter() instanceof Entity shooter) source.withCausingEntity(shooter);
        hit(model, event.getHitEntity(), () -> living.damage(amount, source.build()));
        if (arrow.getFireTicks() > 0) living.setFireTicks(Math.max(living.getFireTicks(), 100));
        arrow.remove();
    }

    private static void hit(Shown model, Entity box, Runnable attack) {
        int index = 0;
        while (index < model.boxes.size() && !model.boxes.get(index).getUniqueId().equals(box.getUniqueId())) index++;
        if (index == model.boxes.size()) return;
        model.hit = model.rig.hitboxes().get(index);
        try {
            attack.run();
        } finally {
            model.hit = null;
        }
    }

    /** 몹의 판정 상자가 히트박스를 감싸면 공격이 몹에 먼저 닿으므로, 시선이나 화살이 지나는 길로 부위를 찾음 */
    private static MobRig.Hitbox aimed(Shown model, EntityDamageByEntityEvent event) {
        Location from;
        Vector direction;
        if (event.getDamager() instanceof Player player && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
            from = player.getEyeLocation();
            direction = from.getDirection();
        } else if (event.getDamager() instanceof AbstractArrow arrow && arrow.getVelocity().lengthSquared() > 1e-6) {
            direction = arrow.getVelocity().normalize();
            from = arrow.getLocation().subtract(direction.clone().multiply(REACH / 2));
        } else {
            return null;
        }
        MobRig.Hitbox best = null;
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < model.boxes.size(); i++) {
            RayTraceResult hit = model.boxes.get(i).getBoundingBox().rayTrace(from.toVector(), direction, REACH);
            double distance = hit == null ? Double.MAX_VALUE : hit.getHitPosition().distanceSquared(from.toVector());
            if (distance >= nearest) continue;
            nearest = distance;
            best = model.rig.hitboxes().get(i);
        }
        return best;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPartDamage(EntityDamageByEntityEvent event) {
        Shown model = shown.get(event.getEntity().getUniqueId());
        MobRig.Hitbox part = model == null ? null : model.hit != null ? model.hit : aimed(model, event);
        if (part == null) return;
        MobPartDamageEvent custom = new MobPartDamageEvent(event.getEntity(), event.getDamager(), part.name(), event.getDamage() * part.multiplier());
        Bukkit.getPluginManager().callEvent(custom);
        if (custom.isCancelled()) event.setCancelled(true);
        else event.setDamage(custom.getDamage());
    }

    /** 투명한 몹에는 바닐라의 피격 효과가 보이지 않으므로 모델의 색을 바꿈 */
    private void paint(Shown model, Color color) {
        for (int i = 0; i < model.displays.size(); i++) {
            ItemDisplay display = model.displays.get(i);
            if (display != null) display.setItemStack(pack.mobItem(model.rig.bones().get(i).item(), color));
        }
    }

    /** 서버에 든 라이브러리로 계산과 비교가 되는지 확인함 */
    public static void selfTest() {
        MobRig.Bone bone = new MobRig.Bone("check", -1, new double[] {8, 8, 8}, new double[] {10, 20, 30}, null, 2);
        Transformation value = transformation(new MobRig(List.of(bone), Map.of(), List.of()).pose(null, 0).getFirst(), 1);
        if (!close(value, value)) throw new IllegalStateException("위치 계산 결과가 올바르지 않습니다");
    }

    private static Transformation transformation(MobRig.Pose pose, float height) {
        return new Transformation(new Vector3f(pose.translation()).sub(0, height, 0), pose.rotation(), pose.scale(), new Quaternionf());
    }

    /** 눈에 보이지 않는 차이는 보내지 않음 */
    private static boolean close(Transformation a, Transformation b) {
        return a.getTranslation().distance(b.getTranslation()) < 0.002f && a.getScale().distance(b.getScale()) < 0.002f
                && Math.abs(dot(a.getLeftRotation(), b.getLeftRotation())) > 0.999995f;
    }

    /** Quaternionf.dot은 서버에 든 JOML 버전에 따라 매개변수 타입이 달라 직접 계산함 */
    private static float dot(Quaternionf a, Quaternionf b) {
        return a.x * b.x + a.y * b.y + a.z * b.z + a.w * b.w;
    }

    private void remove(UUID entity) {
        waiting.remove(entity);
        Shown old = shown.remove(entity);
        if (old != null) discard(old);
    }

    private void discard(Shown model) {
        for (ItemDisplay display : model.displays) if (display != null) display.remove();
        removeBoxes(model);
    }

    private void removeBoxes(Shown model) {
        for (Interaction box : model.boxes) {
            boxes.remove(box.getUniqueId());
            box.remove();
        }
        model.boxes.clear();
    }

    // ---- 수명 ----
    void start() {
        if (pack.isFolia()) return; // 다른 리전의 엔티티를 여기서 만질 수 없음. 로드 이벤트로 처리됨
        for (World world : Bukkit.getWorlds()) world.getEntities().forEach(this::restore);
    }

    /** 팩을 다시 만든 뒤 모델이 바뀌었거나 새로 생긴 몹을 다시 그림 */
    void refresh() {
        List<Entity> entities = new ArrayList<>(waiting.values());
        for (Shown model : shown.values()) entities.add(model.entity);
        for (Entity entity : entities) {
            SnowScheduler.of(plugin).entity(entity).run(() -> {
                String id = entity.getPersistentDataContainer().get(MODEL, PersistentDataType.STRING);
                Shown current = shown.get(entity.getUniqueId());
                MobRig rig = id == null ? null : pack.mobRig(pack.parse(id));
                if (rig != null && (current == null || current.rig != rig)) show(entity);
            });
        }
    }

    void stop() {
        List<Shown> all = new ArrayList<>(shown.values());
        all.addAll(dying);
        for (Shown model : all) {
            try {
                SnowScheduler.of(plugin).runOwned(model.entity, () -> discard(model));
            } catch (RuntimeException ignored) {
                // 종료 중에는 예약이 거부될 수 있음. 저장되지 않는 엔티티라 남지 않음
            }
        }
        shown.clear();
        dying.clear();
    }

    private void restore(Entity entity) {
        if (entity.getPersistentDataContainer().has(DISPLAY, PersistentDataType.STRING)) {
            if (!boxes.containsKey(entity.getUniqueId())
                    && shown.values().stream().noneMatch(model -> entity instanceof ItemDisplay display && model.displays.contains(display))) entity.remove();
            return;
        }
        if (!shown.containsKey(entity.getUniqueId())) show(entity);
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
        for (Entity entity : event.getEntities()) {
            shown.remove(entity.getUniqueId());
            waiting.remove(entity.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) { play(event.getDamager(), "attack"); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        Shown model = shown.get(event.getEntity().getUniqueId());
        if (model == null) return;
        if (model.hurt <= 0) paint(model, HURT);
        model.hurt = HURT_TICKS;
        if (model.requested == null && model.rig.animations().containsKey("hurt")) play(event.getEntity(), "hurt");
    }

    /** 활이나 마법처럼 쏘는 순간의 움직임 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Entity shooter && !play(shooter, "shoot")) play(shooter, "attack");
    }

    /** 사망 애니메이션이 있으면 몹이 사라진 뒤에도 끝까지 보여 줌 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        UUID id = event.getEntity().getUniqueId();
        waiting.remove(id);
        Shown model = shown.remove(id);
        if (model == null) return;
        if (!model.rig.animations().containsKey("death")) {
            discard(model);
            return;
        }
        removeBoxes(model);
        model.ticks = 0;
        model.dying = true;
        dying.add(model);
    }
}
