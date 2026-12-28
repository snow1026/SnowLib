package io.github.lumpq.snowlib.combat;

import io.github.lumpq.snowlib.fx.Brush;
import io.github.lumpq.snowlib.fx.Prop;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 직접 움직임을 정하는 투사체입니다. 바닐라 투사체와 달리 빠르기, 유도, 관통, 튕김을 마음대로 정할 수 있습니다.
 *
 * <pre>{@code
 * Shot.from(player).speed(25).range(30).homing(3).pierce(2)
 *         .trail(Brush.of(Particle.FLAME))
 *         .onHit((shot, enemy) -> Combat.damage(player, enemy, 8))
 *         .onEnd(shot -> shot.at().getWorld().createExplosion(shot.at(), 0))
 *         .launch(plugin);
 * }</pre>
 *
 * <p>설정한 뒤 여러 번 {@link #launch(Plugin)}해도 되고, 쏠 때마다 따로 날아갑니다.
 */
public final class Shot {
    private final LivingEntity caster;
    private Location from;
    private Vector direction;
    private double speed = 20;
    private double range = 20;
    private double size = 0.5;
    private double gravity;
    private double homing;
    private double seek = 10;
    private int pierce;
    private int bounce;
    private int count = 1;
    private double spread = 15;
    private boolean ghost;
    private Brush trail;
    private ItemStack item;
    private Predicate<LivingEntity> targets;
    private BiConsumer<Flight, LivingEntity> hit = (flight, entity) -> {};
    private BiConsumer<Flight, Block> block = (flight, wall) -> {};
    private Consumer<Flight> tick = flight -> {};
    private Consumer<Flight> end = flight -> {};

    private Shot(LivingEntity caster, Location from) {
        this.caster = caster;
        this.from = from;
        this.targets = entity -> caster == null || entity != caster && Combat.enemies(caster, entity);
    }

    /**
     * 엔티티의 눈높이에서 쏩니다. 몹은 노리는 대상을 향해 쏩니다.
     *
     * @param caster 쏘는 엔티티. 기본으로 이 엔티티의 적만 맞음
     * @return 새 투사체
     */
    public static Shot from(LivingEntity caster) { return new Shot(caster, null); }

    /**
     * 정한 위치에서 그 위치가 보는 방향으로 쏩니다. 함정이나 포탑에 씁니다.
     *
     * @param caster 쏜 것으로 볼 엔티티; 없으면 {@code null}이고 모든 생물이 맞음
     * @param from 시작 위치
     * @return 새 투사체
     */
    public static Shot from(LivingEntity caster, Location from) { return new Shot(caster, from.clone()); }

    // ---- 설정 ----
    /**
     * 빠르기를 정합니다. 기본값은 20입니다.
     *
     * @param blocksPerSecond 1초에 움직일 거리
     * @return 이 투사체
     */
    public Shot speed(double blocksPerSecond) {
        speed = blocksPerSecond;
        return this;
    }

    /**
     * 날아갈 최대 거리를 정합니다. 기본값은 20입니다.
     *
     * @param blocks 거리
     * @return 이 투사체
     */
    public Shot range(double blocks) {
        range = blocks;
        return this;
    }

    /**
     * 맞는 범위를 정합니다. 기본값은 0.5입니다.
     *
     * @param radius 반지름
     * @return 이 투사체
     */
    public Shot size(double radius) {
        size = radius;
        return this;
    }

    /**
     * 아래로 떨어지게 합니다.
     *
     * @param blocksPerSecond2 1초마다 늘어나는 낙하 속도. 화살은 약 20
     * @return 이 투사체
     */
    public Shot gravity(double blocksPerSecond2) {
        gravity = blocksPerSecond2;
        return this;
    }

    /**
     * 가까운 적을 따라가게 합니다.
     *
     * @param strength 꺾는 정도. 1은 완만하고 10은 거의 바로 따라감
     * @return 이 투사체
     */
    public Shot homing(double strength) {
        homing = strength;
        return this;
    }

    /**
     * 유도할 적을 찾는 거리를 정합니다. 기본값은 10입니다.
     *
     * @param radius 찾을 반지름
     * @return 이 투사체
     */
    public Shot seek(double radius) {
        seek = radius;
        return this;
    }

    /**
     * 맞은 뒤에도 계속 날아가게 합니다.
     *
     * @param more 더 뚫고 지나갈 적의 수
     * @return 이 투사체
     */
    public Shot pierce(int more) {
        pierce = more;
        return this;
    }

    /**
     * 블록에 튕기게 합니다.
     *
     * @param times 튕길 횟수
     * @return 이 투사체
     */
    public Shot bounce(int times) {
        bounce = times;
        return this;
    }

    /**
     * 블록을 통과하게 합니다.
     *
     * @return 이 투사체
     */
    public Shot ghost() {
        ghost = true;
        return this;
    }

    /**
     * 한 번에 여러 발을 부채꼴로 쏩니다.
     *
     * @param shots 발 수
     * @param degrees 발 사이의 각도
     * @return 이 투사체
     */
    public Shot spread(int shots, double degrees) {
        count = Math.clamp(shots, 1, 128);
        spread = degrees;
        return this;
    }

    /**
     * 쏘는 방향을 직접 정합니다.
     *
     * @param value 방향
     * @return 이 투사체
     */
    public Shot direction(Vector value) {
        direction = value.clone();
        return this;
    }

    /**
     * 정한 위치를 향해 쏩니다.
     *
     * @param target 노릴 위치
     * @return 이 투사체
     */
    public Shot toward(Location target) { return direction(target.toVector().subtract(start().toVector())); }

    /**
     * 지나간 자리에 그릴 붓을 정합니다.
     *
     * @param brush 붓
     * @return 이 투사체
     */
    public Shot trail(Brush brush) {
        trail = brush;
        return this;
    }

    /**
     * 날아가는 아이템 모양을 정합니다.
     *
     * @param value 아이템
     * @return 이 투사체
     */
    public Shot item(ItemStack value) {
        item = value.clone();
        return this;
    }

    /**
     * 맞을 대상을 정합니다. 정하지 않으면 쏜 엔티티의 적입니다.
     *
     * @param filter 맞을 조건
     * @return 이 투사체
     */
    public Shot targets(Predicate<LivingEntity> filter) {
        targets = filter;
        return this;
    }

    /**
     * 생물에 맞을 때마다 실행합니다. 같은 생물은 한 번만 맞습니다.
     *
     * @param action 할 일
     * @return 이 투사체
     */
    public Shot onHit(BiConsumer<Flight, LivingEntity> action) {
        hit = action;
        return this;
    }

    /**
     * 블록에 닿을 때 실행합니다. 튕길 때마다도 실행합니다.
     *
     * @param action 할 일
     * @return 이 투사체
     */
    public Shot onBlock(BiConsumer<Flight, Block> action) {
        block = action;
        return this;
    }

    /**
     * 날아가는 동안 매 틱 실행합니다.
     *
     * @param action 할 일
     * @return 이 투사체
     */
    public Shot onTick(Consumer<Flight> action) {
        tick = action;
        return this;
    }

    /**
     * 어떤 이유로든 끝날 때 한 번 실행합니다.
     *
     * @param action 할 일
     * @return 이 투사체
     */
    public Shot onEnd(Consumer<Flight> action) {
        end = action;
        return this;
    }

    // ---- 발사 ----
    private Location start() { return from != null ? from.clone() : Objects.requireNonNull(caster).getEyeLocation().subtract(0, 0.2, 0); }

    /**
     * 쏩니다.
     *
     * @param plugin 소유 플러그인
     */
    public void launch(Plugin plugin) {
        Location start = start();
        Vector aim = direction != null ? direction.clone() : from == null && caster instanceof Mob mob && mob.getTarget() != null && mob.getTarget().getWorld().equals(mob.getWorld())
                ? mob.getTarget().getEyeLocation().toVector().subtract(start.toVector()) : start.getDirection();
        if (aim.lengthSquared() < 1e-9) aim = start.getDirection();
        aim.normalize();
        for (int i = 0; i < count; i++) {
            Flight flight = new Flight(plugin, start.clone(), aim.clone().rotateAroundY(Math.toRadians((i - (count - 1) / 2.0) * spread)).multiply(speed / 20), i);
            SnowScheduler.of(plugin).region(start).runLater(1, flight::step);
        }
    }

    /** 날아가고 있는 한 발입니다. */
    public final class Flight {
        private final Plugin plugin;
        private final Location at;
        private final int index;
        private final Prop prop;
        private final Set<UUID> touched = new HashSet<>();
        private Vector velocity;
        private double left = range;
        private int pierced = pierce;
        private int bounced = bounce;
        private int age;
        private boolean over;

        private Flight(Plugin plugin, Location at, Vector velocity, int index) {
            this.plugin = plugin;
            this.at = at;
            this.velocity = velocity;
            this.index = index;
            this.prop = item == null ? null : Prop.item(plugin, at, item);
            if (prop != null) prop.entity().setTeleportDuration(1);
        }

        /** {@return 쏜 엔티티; 없으면 {@code null}} */
        public LivingEntity caster() { return caster; }

        /** {@return 지금 위치} */
        public Location at() { return at.clone(); }

        /** {@return 한 틱에 움직이는 방향과 거리} */
        public Vector velocity() { return velocity.clone(); }

        /**
         * 방향과 빠르기를 바꿉니다.
         *
         * @param value 한 틱에 움직일 방향과 거리
         */
        public void velocity(Vector value) { velocity = value.clone(); }

        /** {@return 여러 발 중 몇 번째인지. 0부터 셈} */
        public int index() { return index; }

        /** {@return 날아간 시간} */
        public Duration age() { return Duration.ofMillis(age * 50L); }

        /** {@return 날아간 거리} */
        public double travelled() { return range - left; }

        /** 이번 틱에 끝냅니다. */
        public void stop() { over = true; }

        private void step() {
            World world = Objects.requireNonNull(at.getWorld());
            if (caster != null && !caster.isValid()) { // 나갔거나 죽음
                finish(false);
                return;
            }
            age++;
            if (homing > 0) steer();
            if (gravity != 0) velocity.setY(velocity.getY() - gravity / 400);
            double rest = Math.min(velocity.length(), left);
            if (rest < 1e-3) over = true;
            for (int guard = 0; rest > 1e-3 && !over && guard < 8; guard++) {
                Vector way = velocity.clone().normalize();
                RayTraceResult wall = ghost ? null : world.rayTraceBlocks(at, way, rest, FluidCollisionMode.NEVER, true);
                double reach = wall == null ? rest : wall.getHitPosition().distance(at.toVector());
                touch(way, reach);
                if (over) break;
                left -= reach;
                rest -= reach;
                at.add(way.clone().multiply(wall == null ? reach : Math.max(0, reach - 0.05)));
                if (wall == null) break;
                block.accept(this, wall.getHitBlock());
                if (bounced-- <= 0 || wall.getHitBlockFace() == null) {
                    over = true;
                } else {
                    Vector face = wall.getHitBlockFace().getDirection();
                    velocity.subtract(face.multiply(2 * velocity.dot(face)));
                }
            }
            if (left <= 1e-3) over = true;
            tick.accept(this);
            if (trail != null) trail.point(at);
            if (prop != null) {
                Location shown = at.clone();
                if (velocity.lengthSquared() > 1e-9) shown.setDirection(velocity);
                SnowScheduler.of(plugin).teleport(prop.entity(), shown);
            }
            if (over) finish(true);
            else SnowScheduler.of(plugin).region(at).runLater(1, this::step);
        }

        /** 지나가는 길에 닿는 생물을 가까운 순서로 맞힘 */
        private void touch(Vector way, double reach) {
            Location middle = at.clone().add(way.clone().multiply(reach / 2));
            Vector start = at.toVector();
            for (LivingEntity entity : Find.around(middle, reach / 2 + size + 2).where(entity -> !touched.contains(entity.getUniqueId()) && targets.test(entity))
                    .where(entity -> {
                        var box = entity.getBoundingBox().expand(size);
                        return box.contains(start) || reach > 0 && box.rayTrace(start, way, reach) != null;
                    }).sort(java.util.Comparator.comparingDouble(entity -> entity.getLocation().toVector().distanceSquared(start))).list()) {
                touched.add(entity.getUniqueId());
                hit.accept(this, entity);
                if (over) return;
                if (pierced-- <= 0) {
                    double along = Math.clamp(entity.getBoundingBox().getCenter().subtract(start).dot(way), 0, reach);
                    at.add(way.clone().multiply(along));
                    over = true;
                    return;
                }
            }
        }

        private void steer() {
            LivingEntity target = Find.around(at, seek).where(entity -> !touched.contains(entity.getUniqueId()) && targets.test(entity)).nearest().first();
            if (target == null) return;
            Vector to = target.getBoundingBox().getCenter().subtract(at.toVector());
            if (to.lengthSquared() < 1e-6 || velocity.lengthSquared() < 1e-9) return;
            double pace = velocity.length();
            velocity = velocity.normalize().add(to.normalize().multiply(homing / 20)).normalize().multiply(pace);
        }

        private void finish(boolean notify) {
            if (prop != null) prop.remove();
            if (notify) end.accept(this);
        }
    }
}
