package io.github.lumpq.snowlib.core.ai;

import io.github.lumpq.snowlib.ai.Mount;
import io.github.lumpq.snowlib.ai.RiderInput;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.hook.Protection;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** 탄 플레이어의 이동 키를 읽어 틱마다 탈것을 밀어 줌 */
final class Mounts {
    private final class Ride {
        final Plugin owner;
        final LivingEntity entity;
        final Player player;
        final Mount.Settings settings;
        final boolean gravity;
        final boolean aware;
        final Double step;
        boolean jumped;

        Ride(Plugin owner, LivingEntity entity, Player player, Mount.Settings settings) {
            this.owner = owner;
            this.entity = entity;
            this.player = player;
            this.settings = settings;
            gravity = entity.hasGravity();
            aware = entity instanceof Mob mob && mob.isAware();
            AttributeInstance height = step(entity);
            step = height == null ? null : height.getBaseValue();
        }

        void begin() {
            if (entity instanceof Mob mob && aware) SnowImpl.get().adapter().freeze(mob);
            if (step != null) step(entity).setBaseValue(settings.step());
            if (settings.fly()) entity.setGravity(false);
        }

        void tick(SnowTask task) {
            if (rides.get(entity.getUniqueId()) != this || !entity.isValid() || !player.isOnline() || !entity.getPassengers().contains(player) || !owner.isEnabled()) {
                task.cancel();
                end();
                return;
            }
            RiderInput input = SnowImpl.get().adapter().input(player);
            if (input.jump() && !jumped && settings.onJump() != null) run(() -> settings.onJump().accept(player));
            if (SnowImpl.get().combat().prevented(entity, "move")) entity.setVelocity(new Vector(0, Math.min(0, entity.getVelocity().getY()), 0));
            else move(input);
            jumped = input.jump();
            if (settings.onTick() != null) run(() -> settings.onTick().accept(player, input));
        }

        private void run(Runnable task) {
            try {
                task.run();
            } catch (RuntimeException e) {
                owner.getLogger().log(Level.WARNING, "탈것의 동작에서 오류가 났습니다.", e);
            }
        }

        private void move(RiderInput input) {
            Location view = player.getLocation();
            entity.setRotation(view.getYaw(), entity.getLocation().getPitch());
            double speed = settings.speed() * (input.sprint() ? settings.sprint() : 1);
            boolean water = entity.isInWater();
            boolean free = settings.fly() || settings.swim() && water;
            Vector forward = view.getDirection();
            if (!free) forward.setY(0);
            if (forward.lengthSquared() > 1e-6) forward.normalize();
            double yaw = Math.toRadians(view.getYaw());
            Vector way = forward.multiply(input.forward() < 0 ? input.forward() * 0.5 : input.forward()).add(new Vector(Math.cos(yaw), 0, Math.sin(yaw)).multiply(input.side()));
            if (way.lengthSquared() > 1) way.normalize();
            way.multiply(speed);
            if (free) {
                if (input.jump()) way.setY(way.getY() + speed * 0.7);
            } else if (water) {
                way.setY(input.jump() ? 0.25 : 0.04); // 떠 있음
            } else if (input.jump() && settings.jump() > 0 && entity.isOnGround()) {
                way.setY(0.42 * Math.sqrt(settings.jump()));
            } else {
                way.setY(entity.getVelocity().getY());
            }
            entity.setVelocity(way);
            if (settings.fly()) {
                entity.setFallDistance(0);
                player.setFallDistance(0);
            }
        }

        void end() {
            if (!rides.remove(entity.getUniqueId(), this)) return;
            if (entity.isValid()) {
                if (step != null) step(entity).setBaseValue(step);
                entity.setGravity(gravity);
                if (aware && entity instanceof Mob mob && !SnowImpl.get().combat().prevented(mob, "move") && !SnowImpl.get().systems().holding(mob)) mob.setAware(true);
                entity.setFallDistance(0);
            }
            player.setFallDistance(0); // 날던 것에서 내려도 바로 다치지 않게 함
            if (settings.onEnd() != null) run(() -> settings.onEnd().accept(player));
        }
    }

    private final Plugin plugin;
    private final Map<UUID, Ride> rides = new ConcurrentHashMap<>();

    Mounts(Plugin plugin) {
        this.plugin = plugin;
    }

    private static AttributeInstance step(LivingEntity entity) { return SnowImpl.get().lookup().attribute("step_height").map(entity::getAttribute).orElse(null); }

    boolean ridden(LivingEntity entity) { return rides.containsKey(entity.getUniqueId()); }

    boolean ride(Plugin owner, LivingEntity entity, Player player, Mount.Settings settings) {
        if (ridden(entity) || entity.equals(player) || !entity.isValid() || player.isDead() || !Protection.allows(player, entity.getLocation(), Protection.Action.RIDE)) return false;
        if (player.isInsideVehicle()) player.leaveVehicle();
        Ride ride = new Ride(owner, entity, player, settings);
        if (!entity.addPassenger(player)) return false;
        rides.put(entity.getUniqueId(), ride);
        ride.begin();
        SnowScheduler.of(plugin).entity(entity).runTimer(1, 1, ride::tick);
        return true;
    }

    void leave(Player player) {
        for (Ride ride : rides.values()) {
            if (!ride.player.equals(player)) continue;
            player.leaveVehicle();
            ride.end();
        }
    }

    /** @param owner null이면 모두 */
    void release(Plugin owner) {
        for (Ride ride : rides.values()) {
            if (owner != null && ride.owner != owner) continue;
            try {
                ride.end();
            } catch (RuntimeException ignored) {
                // Folia에서 끄는 중에는 다른 지역의 엔티티를 다룰 수 없음
            }
        }
    }
}
