package io.github.lumpq.snowlib.core.ai;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.platform.MobWalker;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.world.PathFinder;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Mob;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 길찾기 API가 없는 서버(Spigot)용. 직접 길을 찾아 한 칸씩 밀어 줌 */
public final class SteerWalker implements MobWalker {
    private static final class Trip {
        final List<Location> path;
        final double speed;
        int next = 1;
        int stuck;

        Trip(List<Location> path, double speed) {
            this.path = path;
            this.speed = speed;
        }
    }

    private final Map<UUID, Trip> trips = new ConcurrentHashMap<>();
    private final Set<UUID> taken = ConcurrentHashMap.newKeySet();

    @Override
    public void take(Mob mob) {
        if (mob.isAware()) {
            SnowImpl.get().adapter().freeze(mob);
            taken.add(mob.getUniqueId());
        }
    }

    @Override
    public void release(Mob mob) {
        trips.remove(mob.getUniqueId());
        if (taken.remove(mob.getUniqueId())) mob.setAware(true);
    }

    @Override
    public boolean walk(Mob mob, Location to, double speed) {
        List<Location> path = PathFinder.create().limit(500).search(mob.getLocation(), to);
        if (path.size() < 2) {
            trips.remove(mob.getUniqueId());
            return false;
        }
        Trip trip = new Trip(path, speed);
        if (trips.put(mob.getUniqueId(), trip) == null) SnowScheduler.of(SnowImpl.get().library()).entity(mob).runTimer(1, 1, task -> step(mob, task));
        return true;
    }

    private void step(Mob mob, SnowTask task) {
        Trip trip = trips.get(mob.getUniqueId());
        if (trip == null || !mob.isValid()) {
            trips.remove(mob.getUniqueId());
            task.cancel();
            return;
        }
        Location at = mob.getLocation();
        Location next = trip.path.get(trip.next);
        Vector to = next.toVector().subtract(at.toVector());
        double rise = to.getY();
        to.setY(0);
        if (to.lengthSquared() < 0.16) {
            trip.stuck = 0;
            if (++trip.next >= trip.path.size()) stop(mob);
            return;
        }
        if (++trip.stuck > 60) { // 밀려나거나 막힘
            stop(mob);
            return;
        }
        AttributeInstance speed = SnowImpl.get().lookup().attribute("movement_speed").map(mob::getAttribute).orElse(null);
        double step = Math.min((speed == null ? 0.25 : speed.getValue()) * 0.5 * trip.speed, 0.8);
        Vector velocity = to.normalize().multiply(step);
        velocity.setY(rise > 0.5 && mob.isOnGround() ? 0.42 : mob.getVelocity().getY());
        mob.setVelocity(velocity);
        turn(mob, velocity);
    }

    private static void turn(Mob mob, Vector direction) {
        Location view = mob.getLocation().setDirection(direction);
        mob.setRotation(view.getYaw(), view.getPitch());
    }

    @Override
    public boolean walking(Mob mob) { return trips.containsKey(mob.getUniqueId()); }

    @Override
    public void stop(Mob mob) { trips.remove(mob.getUniqueId()); }

    @Override
    public void look(Mob mob, Location at) {
        Vector to = at.toVector().subtract(mob.getEyeLocation().toVector());
        if (to.lengthSquared() > 1e-6) turn(mob, to);
    }
}
