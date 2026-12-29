package io.github.lumpq.snowlib.core.ai;

import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.ai.Behavior;
import io.github.lumpq.snowlib.ai.Mind;
import io.github.lumpq.snowlib.ai.MobBrain;
import io.github.lumpq.snowlib.ai.MobStateEvent;
import io.github.lumpq.snowlib.ai.Mount;
import io.github.lumpq.snowlib.ai.SnowBrains;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Find;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.platform.MobWalker;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.util.SnowTime;
import io.github.lumpq.snowlib.world.Sight;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/** 규칙을 넣은 몹마다 짧은 주기로 행동 하나를 고르고 실행함 */
public final class BrainsImpl implements SnowBrains, Listener {
    private static final int PERIOD = 4;

    private final Plugin plugin;
    private final Map<UUID, MindImpl> minds = new ConcurrentHashMap<>();
    private final MobWalker walker;
    private final Mounts mounts;

    public BrainsImpl(Plugin plugin, MobWalker walker) {
        this.plugin = plugin;
        this.walker = walker;
        this.mounts = new Mounts(plugin);
    }

    @Override
    public boolean ride(Plugin owner, LivingEntity entity, Player player, Mount.Settings settings) { return mounts.ride(owner, entity, player, settings); }

    @Override
    public boolean ridden(LivingEntity entity) { return mounts.ridden(entity); }

    public void start() { Bukkit.getPluginManager().registerEvents(this, plugin); }

    public void stop() {
        mounts.release(null);
        minds.values().forEach(MindImpl::quietRemove);
    }

    public void release(Plugin owner) {
        mounts.release(owner);
        for (MindImpl mind : minds.values()) if (mind.owner == owner) mind.quietRemove();
    }

    @Override
    public Mind attach(Plugin owner, Mob mob, MobBrain brain) {
        MindImpl old = minds.get(mob.getUniqueId());
        if (old != null) old.remove();
        MindImpl mind = new MindImpl(owner, mob, brain);
        minds.put(mob.getUniqueId(), mind);
        walker.take(mob);
        SnowScheduler.of(plugin).entity(mob).runTimer(ThreadLocalRandom.current().nextInt(1, PERIOD + 1), PERIOD, mind::tick);
        return mind;
    }

    @Override
    public Mind of(Mob mob) {
        MindImpl mind = minds.get(mob.getUniqueId());
        return mind != null && mind.mob.equals(mob) ? mind : null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageByEntityEvent event) {
        MindImpl mind = minds.get(event.getEntity().getUniqueId());
        if (mind == null || event.getFinalDamage() <= 0) return;
        Entity source = event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : event.getDamager();
        if (source instanceof LivingEntity attacker && attacker != mind.mob) mind.hurt(attacker);
    }

    /** 바닐라는 혼자 탄 탈것을 플레이어와 함께 저장하므로, 멈춘 채로 남지 않게 먼저 내림 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) { mounts.leave(event.getPlayer()); }

    // ---- 자리 찾기 ----
    /** 위아래로 가까운, 서 있을 수 있는 자리. 불러오지 않은 청크는 건너뜀. 없으면 null */
    static Location ground(Location at) {
        World world = Objects.requireNonNull(at.getWorld());
        if (!world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return null;
        for (int i = 0; i <= 10; i++) {
            int y = at.getBlockY() + (i % 2 == 0 ? -i / 2 : i / 2 + 1);
            Block feet = world.getBlockAt(at.getBlockX(), y, at.getBlockZ());
            if (Sight.open(feet) && !feet.isLiquid() && Sight.open(world.getBlockAt(at.getBlockX(), y + 1, at.getBlockZ())) && !Sight.open(world.getBlockAt(at.getBlockX(), y - 1, at.getBlockZ()))) {
                return new Location(world, at.getBlockX() + 0.5, y, at.getBlockZ() + 0.5);
            }
        }
        return null;
    }

    private static double health(LivingEntity entity) { return entity.getHealth() / Math.max(1, Combat.maxHealth(entity)) * 100; }

    private static String kind(Mob mob) {
        CustomMob custom = CustomMob.of(mob);
        return custom != null ? custom.id() : mob.getType().name();
    }

    private final class MindImpl implements Mind {
        final Plugin owner;
        final Mob mob;
        private final MobBrain brain;
        private final List<Behavior> behaviors = new ArrayList<>();
        private final Map<String, Object> memory = new ConcurrentHashMap<>();
        private Location home;
        private Behavior now;
        private long since = SnowTime.now();
        private long tick;
        private long seenAt; // 대상을 마지막으로 본 때
        private Location lastSeen;
        private Location searching;
        private boolean returning;
        private LivingEntity attacker;
        private long attackedAt;
        private long nextAttack;
        // 이미 가고 있는 길
        private Location goal;
        private double pace;
        private long planned;

        MindImpl(Plugin owner, Mob mob, MobBrain brain) {
            this.owner = owner;
            this.mob = mob;
            this.brain = brain;
            this.home = mob.getLocation();
            behaviors.addAll(brain.behaviors());
            if (brain.flee() != null) behaviors.add(new FleeAway());
            behaviors.add(new GoHome());
            if (brain.fight() != null) behaviors.add(new Chase());
            behaviors.add(new Search());
            if (brain.follow() != null) behaviors.add(new Tag());
            if (brain.roam() != null) behaviors.add(new Patrol());
            behaviors.sort(Comparator.comparingInt(Behavior::priority).reversed());
        }

        // ---- 생각 ----
        void tick(SnowTask task) {
            if (minds.get(mob.getUniqueId()) != this || !mob.isValid() || mob.isDead()) {
                task.cancel();
                minds.remove(mob.getUniqueId(), this);
                return;
            }
            tick += PERIOD;
            if (mounts.ridden(mob)) { // 탄 사람이 움직임
                goal = null;
                return;
            }
            if (SnowImpl.get().combat().prevented(mob, "move") || SnowImpl.get().systems().holding(mob)) { // 기절하거나 묶임
                if (goal != null) stop();
                return;
            }
            try (Perf.Span ignored = PerfImpl.on() ? PerfImpl.span("brain", kind(mob)) : null) {
                think();
            } catch (RuntimeException e) {
                owner.getLogger().log(Level.WARNING, "몹의 행동에서 오류가 나 규칙을 뺍니다: " + kind(mob), e);
                remove();
            }
        }

        private void think() {
            LivingEntity target = target();
            if (target != null) {
                if (tracks(target)) {
                    seenAt = SnowTime.now();
                    lastSeen = target.getLocation();
                } else if (SnowTime.now() - seenAt > brain.sense().memory().toMillis()) {
                    searching = lastSeen;
                    target(null);
                }
                double leash = brain.leash();
                if (leash > 0 && !near(home(), leash)) {
                    target(null);
                    searching = null;
                    returning = true;
                }
            } else if (tick % (PERIOD * 2) == 0 && !returning && brain.fight() != null && !weak()) {
                LivingEntity found = spot();
                if (found != null) notice(found, true);
            }
            boolean wasReturning = returning;
            Behavior next = choose();
            if (next == null && returning != wasReturning) next = choose(); // 찾다가 포기하면 바로 돌아가기 시작함
            if (next != now) change(next);
            if (now != null) now.tick(this);
        }

        private Behavior choose() {
            for (Behavior behavior : behaviors) if (behavior.wants(this)) return behavior;
            return null;
        }

        private void change(Behavior next) {
            String from = state();
            if (now != null) now.stop(this);
            stop();
            now = next;
            since = SnowTime.now();
            if (next != null) next.start(this);
            Bukkit.getPluginManager().callEvent(new MobStateEvent(this, from, state()));
            brain.enter().getOrDefault(state(), List.of()).forEach(action -> action.accept(this));
        }

        /** 가까운 순서로 처음 보이는 대상 */
        private LivingEntity spot() {
            double range = brain.sense().range();
            if (range <= 0) return null;
            return Find.from(mob).radius(range).where(entity -> MobBrain.vulnerable(entity) && brain.sense().targets().test(entity) && sees(entity)).nearest().first();
        }

        /** 이미 쫓는 대상을 계속 알 수 있는지. 처음 발견할 때보다 너그러움 */
        private boolean tracks(LivingEntity target) { return near(target.getLocation(), Math.max(brain.sense().range(), 16) * 1.5) && (brain.sense().walls() || Sight.clear(mob, target)); }

        private boolean weak() { return brain.flee() != null && health(mob) <= brain.flee().below(); }

        /** @param tell 같은 몹에게도 알릴지 */
        private void notice(LivingEntity target, boolean tell) {
            target(target);
            if (!tell || brain.help() <= 0) return;
            for (Entity entity : mob.getNearbyEntities(brain.help(), brain.help(), brain.help())) {
                MindImpl other = minds.get(entity.getUniqueId());
                if (other == null || !kind(other.mob).equals(kind(mob))) continue;
                SnowScheduler.of(plugin).runOwned(other.mob, () -> {
                    if (other.target() == null && !other.returning && !other.weak() && other.brain.fight() != null) other.notice(target, false);
                });
            }
        }

        void hurt(LivingEntity by) {
            attacker = by;
            attackedAt = SnowTime.now();
            if (!brain.retaliate() || returning || weak() || target() != null || !MobBrain.vulnerable(by) || !Find.selectable(by)) return;
            if (by instanceof Mob other && kind(other).equals(kind(mob))) return; // 같은 편이 잘못 맞힘
            notice(by, true);
        }

        // ---- 공개 메서드 ----
        @Override public Mob mob() { return mob; }

        @Override public Plugin plugin() { return owner; }

        @Override public MobBrain brain() { return brain; }

        @Override public String state() { return now == null ? "idle" : now.name(); }

        @Override public Duration time() { return Duration.ofMillis(SnowTime.now() - since); }

        @Override public Map<String, Object> memory() { return memory; }

        @Override
        public LivingEntity target() {
            LivingEntity target = mob.getTarget();
            if (target == null) return null;
            if (MobBrain.vulnerable(target) && target.isValid() && target.getWorld().equals(mob.getWorld())) return target;
            mob.setTarget(null);
            return null;
        }

        @Override
        public void target(LivingEntity target) {
            mob.setTarget(target);
            if (target == null) return;
            seenAt = SnowTime.now();
            lastSeen = target.getLocation();
            searching = null;
        }

        @Override
        public Location home() {
            Entity leader = leader();
            return leader != null ? leader.getLocation() : home.clone();
        }

        @Override public void home(Location value) { home = value.clone(); }

        private Entity leader() { return brain.follow() == null ? null : brain.follow().who().get(); }

        @Override
        public boolean walk(Location to, double speed) {
            if (goal != null && Objects.equals(goal.getWorld(), to.getWorld()) && pace == speed && walker.walking(mob) && (goal.distanceSquared(to) < 0.5 || tick - planned < 10)) return true;
            goal = to.clone();
            pace = speed;
            planned = tick;
            return walker.walk(mob, to, speed);
        }

        @Override public boolean walking() { return walker.walking(mob); }

        @Override
        public void stop() {
            goal = null;
            walker.stop(mob);
        }

        @Override public void look(Location at) { walker.look(mob, at); }

        @Override
        public boolean sees(LivingEntity entity) {
            MobBrain.Sense sense = brain.sense();
            double range = sense.range() * (entity instanceof Player player && player.isSneaking() ? sense.sneak() : 1);
            if (!near(entity.getLocation(), range)) return false;
            if (sense.angle() < 360 && distance(entity) > 1 && !Combat.facing(mob, entity.getLocation(), sense.angle())) return false;
            return sense.walls() || Sight.clear(mob, entity);
        }

        private boolean near(Location at, double range) {
            return mob.getWorld().equals(at.getWorld()) && mob.getLocation().distanceSquared(at) <= range * range;
        }

        @Override
        public double distance(LivingEntity entity) {
            if (!entity.getWorld().equals(mob.getWorld())) return Double.MAX_VALUE;
            BoundingBox a = mob.getBoundingBox();
            BoundingBox b = entity.getBoundingBox();
            double x = Math.max(0, Math.max(a.getMinX() - b.getMaxX(), b.getMinX() - a.getMaxX()));
            double y = Math.max(0, Math.max(a.getMinY() - b.getMaxY(), b.getMinY() - a.getMaxY()));
            double z = Math.max(0, Math.max(a.getMinZ() - b.getMaxZ(), b.getMinZ() - a.getMaxZ()));
            return Math.sqrt(x * x + y * y + z * z);
        }

        @Override
        public boolean away(Location from, double speed) {
            Vector direction = mob.getLocation().toVector().subtract(from.toVector()).setY(0);
            if (direction.lengthSquared() < 1e-4) direction = new Vector(ThreadLocalRandom.current().nextDouble() - 0.5, 0, 0.5);
            direction.normalize().multiply(8);
            for (int degrees : new int[] {0, 35, -35, 70, -70, 110, -110}) { // 곧장 갈 수 없으면 점점 옆으로
                Location to = ground(mob.getLocation().add(direction.clone().rotateAroundY(Math.toRadians(degrees))));
                if (to != null && walk(to, speed)) return true;
            }
            return false;
        }

        @Override
        public void remove() {
            if (!minds.remove(mob.getUniqueId(), this)) return;
            walker.stop(mob);
            walker.release(mob);
        }

        /** 끄는 중에는 Folia에서 다른 지역의 엔티티를 다룰 수 없음 */
        void quietRemove() {
            try {
                remove();
            } catch (RuntimeException ignored) {
                // 서버가 꺼지는 중이거나 이미 사라진 몹
            }
        }

        // ---- 기본 행동 ----
        private abstract class Base implements Behavior {
            private final String name;
            private final int priority;

            Base(String name, int priority) {
                this.name = name;
                this.priority = priority;
            }

            @Override public String name() { return name; }

            @Override public int priority() { return priority; }
        }

        private final class FleeAway extends Base {
            private LivingEntity threat;

            FleeAway() { super("flee", 100); }

            @Override
            public boolean wants(Mind mind) {
                if (!weak()) return false;
                double range = brain.flee().range();
                if (threat != null && MobBrain.vulnerable(threat) && threat.isValid() && near(threat.getLocation(), range)) return true;
                threat = null;
                LivingEntity target = target();
                if (target != null && near(target.getLocation(), range)) threat = target;
                else if (attacker != null && attacker.isValid() && MobBrain.vulnerable(attacker) && SnowTime.now() - attackedAt < 10_000 && near(attacker.getLocation(), range)) threat = attacker;
                else if (tick % (PERIOD * 2) == 0) threat = spot();
                return threat != null;
            }

            @Override public void start(Mind mind) { mob.setTarget(null); }

            @Override
            public void tick(Mind mind) {
                if (!walking() || tick - planned > 30) {
                    goal = null;
                    away(threat.getLocation(), brain.flee().speed());
                }
            }
        }

        private final class GoHome extends Base {
            GoHome() { super("return", 80); }

            @Override public boolean wants(Mind mind) { return returning; }

            @Override
            public void tick(Mind mind) {
                Location to = home();
                boolean arrived = near(to, brain.follow() != null ? brain.follow().near() + 2 : 2);
                if (!arrived && time().toSeconds() >= 15 || !mob.getWorld().equals(to.getWorld())) { // 돌아갈 길이 막힘
                    SnowScheduler.of(plugin).teleport(mob, to);
                    arrived = true;
                }
                if (arrived) {
                    returning = false;
                    if (brain.healOnReturn()) mob.setHealth(Combat.maxHealth(mob));
                    return;
                }
                walk(to, brain.fight() == null ? 1.2 : brain.fight().speed());
            }
        }

        private final class Chase extends Base {
            Chase() { super("chase", 60); }

            @Override public boolean wants(Mind mind) { return !weak() && target() != null; }

            @Override
            public void tick(Mind mind) {
                LivingEntity target = target();
                if (target == null) return;
                MobBrain.Fight fight = brain.fight();
                double distance = distance(target);
                boolean clear = Sight.clear(mob, target);
                if (fight.keep() > 0 && clear && distance < fight.keep()) {
                    if (!walking() || tick - planned > 20) {
                        goal = null;
                        away(target.getLocation(), fight.speed());
                    }
                } else if (clear && distance <= Math.max(0.2, fight.reach())) {
                    if (goal != null) mind.stop();
                    look(target.getEyeLocation());
                } else {
                    walk(target.getLocation(), fight.speed());
                }
                if (clear && distance <= fight.reach() && SnowTime.now() >= nextAttack && !SnowImpl.get().combat().prevented(mob, "attack")) {
                    nextAttack = SnowTime.now() + fight.every().toMillis();
                    if (fight.attack() != null) fight.attack().accept(mind, target);
                    else strike(target);
                }
            }

            private void strike(LivingEntity target) {
                AttributeInstance damage = SnowImpl.get().lookup().attribute("attack_damage").map(mob::getAttribute).orElse(null);
                mob.swingMainHand();
                if (damage != null) SnowImpl.get().adapter().attack(mob, target);
                else SnowImpl.get().adapter().strike(target, 2, mob); // 소처럼 공격력이 없는 몹은 바닐라 공격을 쓸 수 없음
            }
        }

        private final class Search extends Base {
            private long lookedAt;

            Search() { super("search", 40); }

            @Override
            public boolean wants(Mind mind) {
                if (searching == null) return false;
                if (target() == null && (time().toSeconds() < 8 || now != this)) return true;
                searching = null;
                // 순찰하는 몹은 그대로 순찰하면서 돌아감
                if (target() == null && brain.roam() == null && brain.follow() == null) returning = true;
                return false;
            }

            @Override
            public void tick(Mind mind) {
                if (!near(searching, 1.8) && time().toSeconds() < 5 && walk(searching, brain.fight() == null ? 1 : brain.fight().speed())) return;
                if (tick - lookedAt < 16) return;
                lookedAt = tick;
                double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                look(mob.getEyeLocation().add(Math.cos(angle) * 5, 0, Math.sin(angle) * 5)); // 두리번거림
            }
        }

        private final class Tag extends Base {
            Tag() { super("follow", 30); }

            @Override
            public boolean wants(Mind mind) {
                Entity leader = leader();
                return leader != null && (!near(leader.getLocation(), brain.follow().near() + 1) || now == this && !near(leader.getLocation(), brain.follow().near()));
            }

            @Override
            public void tick(Mind mind) {
                Location to = Objects.requireNonNull(leader()).getLocation();
                if (near(to, brain.follow().far())) walk(to, brain.follow().speed());
                else SnowScheduler.of(plugin).teleport(mob, Objects.requireNonNullElse(ground(to.clone().subtract(to.getDirection().setY(0).multiply(2))), to));
            }
        }

        private final class Patrol extends Base {
            private int index;
            private Location to;
            private long restUntil;

            Patrol() { super("patrol", 10); }

            @Override public boolean wants(Mind mind) { return true; }

            @Override
            public void tick(Mind mind) {
                if (SnowTime.now() < restUntil) return;
                MobBrain.Roam roam = brain.roam();
                if (to != null && walking() && time().toSeconds() < 600) return;
                if (to != null) { // 도착했거나 막힘
                    if (!roam.route().isEmpty() && near(to, 2)) index++;
                    to = null;
                    restUntil = SnowTime.now() + (long) (roam.pause().toMillis() * ThreadLocalRandom.current().nextDouble(0.5, 1.5));
                    return;
                }
                to = roam.route().isEmpty() ? around(roam.radius()) : roam.route().get(index % roam.route().size()).clone();
                if (to != null && to.getWorld() == null) to.setWorld(mob.getWorld()); // yml에 적은 길
                if (to == null || !walk(to, roam.speed())) {
                    to = null;
                    restUntil = SnowTime.now() + 1000;
                }
            }

            private Location around(double radius) {
                double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                double distance = radius * Math.sqrt(ThreadLocalRandom.current().nextDouble());
                return ground(home().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance));
            }
        }
    }
}
