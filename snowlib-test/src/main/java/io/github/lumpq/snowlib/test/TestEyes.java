package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.world.Sight;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Objects;
import java.util.function.Predicate;

/** 가짜 서버에 없는 시야 계산. 블록은 모두 꽉 찬 정육면체로 봄 */
final class TestEyes implements Sight.Eyes {
    @Override
    public boolean clear(LivingEntity from, Entity to) {
        if (!from.getWorld().equals(to.getWorld())) return false;
        Location eye = from.getEyeLocation();
        Vector way = (to instanceof LivingEntity living ? living.getEyeLocation() : to.getLocation()).toVector().subtract(eye.toVector());
        return way.lengthSquared() < 1e-6 || ray(eye, way, way.length()) == null;
    }

    @Override
    public RayTraceResult ray(Location from, Vector direction, double range) {
        Vector step = direction.clone().normalize().multiply(0.05);
        Location at = from.clone();
        for (double gone = 0; gone <= range; gone += 0.05) {
            Block block = at.getBlock();
            if (!open(block)) return new RayTraceResult(at.toVector(), block, null);
            at.add(step);
        }
        return null;
    }

    @Override
    public RayTraceResult entity(Location from, Vector direction, double range, double size, Predicate<Entity> filter) {
        RayTraceResult nearest = null;
        double least = Double.MAX_VALUE;
        for (Entity entity : Objects.requireNonNull(from.getWorld()).getEntities()) {
            RayTraceResult hit = filter.test(entity) ? entity.getBoundingBox().expand(size).rayTrace(from.toVector(), direction, range) : null;
            double distance = hit == null ? Double.MAX_VALUE : hit.getHitPosition().distance(from.toVector());
            if (distance >= least) continue;
            least = distance;
            nearest = new RayTraceResult(hit.getHitPosition(), entity);
        }
        return nearest;
    }

    @Override public boolean open(Block block) { return !block.getType().isSolid(); }

    @Override public double height(Block block) { return open(block) ? 0 : 1; }
}
