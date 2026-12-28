package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.core.platform.MobWalker;
import io.github.lumpq.snowlib.world.PathFinder;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Mob;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 물리 계산 없이 찾은 길을 따라 틱마다 옮김 */
final class TestWalker implements MobWalker {
    private static final class Trip {
        final Mob mob;
        final List<Location> path;
        final double speed;
        int next = 1;

        Trip(Mob mob, List<Location> path, double speed) {
            this.mob = mob;
            this.path = path;
            this.speed = speed;
        }
    }

    private final Map<Mob, Trip> trips = new HashMap<>();

    void tick() {
        for (Trip trip : List.copyOf(trips.values())) {
            if (!trip.mob.isValid() || trip.mob.isDead()) {
                trips.remove(trip.mob);
                continue;
            }
            AttributeInstance speed = trip.mob.getAttribute(Attribute.MOVEMENT_SPEED);
            double left = (speed == null ? 0.25 : speed.getValue()) * 0.5 * trip.speed;
            Location at = trip.mob.getLocation();
            while (left > 0 && trip.next < trip.path.size()) {
                Vector to = trip.path.get(trip.next).toVector().subtract(at.toVector());
                double distance = to.length();
                if (distance <= left) {
                    at = trip.path.get(trip.next++).clone().setDirection(at.getDirection());
                    left -= distance;
                } else {
                    at.add(to.multiply(left / distance));
                    if (to.clone().setY(0).lengthSquared() > 1e-9) at.setDirection(to.clone().setY(0));
                    left = 0;
                }
            }
            trip.mob.teleport(at);
            if (trip.next >= trip.path.size()) trips.remove(trip.mob, trip);
        }
    }

    @Override public void take(Mob mob) {}

    @Override public void release(Mob mob) { trips.remove(mob); }

    @Override
    public boolean walk(Mob mob, Location to, double speed) {
        List<Location> path = PathFinder.find(mob.getLocation(), to, 2000);
        if (path.isEmpty()) return false;
        if (path.size() < 2) trips.remove(mob);
        else trips.put(mob, new Trip(mob, path, speed));
        return true;
    }

    @Override public boolean walking(Mob mob) { return trips.containsKey(mob); }

    @Override public void stop(Mob mob) { trips.remove(mob); }

    @Override
    public void look(Mob mob, Location at) {
        Vector to = at.toVector().subtract(mob.getEyeLocation().toVector());
        if (to.lengthSquared() < 1e-9) return;
        Location view = mob.getLocation().setDirection(to);
        mob.setRotation(view.getYaw(), view.getPitch());
    }
}
