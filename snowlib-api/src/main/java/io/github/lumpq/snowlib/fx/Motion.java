package io.github.lumpq.snowlib.fx;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.function.DoubleSupplier;

/**
 * 엔티티를 밀고, 당기고, 띄우고, 길을 따라 옮깁니다.
 *
 * <pre>{@code
 * Motion.push(target, player.getLocation(), 1.2, 0.4);        // 밀어내기
 * Motion.pull(target, player.getLocation(), 1.0);             // 끌어오기
 * Motion.leap(player, targetLocation, 3);                       // 3블록 높이로 정확히 뛰기
 * }</pre>
 *
 * <p>엔티티를 다룰 수 있는 스레드에서 부르세요.
 */
public final class Motion {
    /** 살아 있는 엔티티가 매 틱 받는 중력 */
    private static final double GRAVITY = 0.08;
    /** 매 틱 남는 세로 속도의 비율 */
    private static final double DRAG = 0.98;
    /** 공중에서 매 틱 남는 가로 속도의 비율 */
    private static final double AIR = 0.91;

    private Motion() {}

    /**
     * 한 점에서 멀어지게 밉니다.
     *
     * @param entity 밀 엔티티
     * @param from 밀어내는 중심
     * @param strength 가로 속도
     * @param up 위로 띄우는 속도
     */
    public static void push(Entity entity, Location from, double strength, double up) {
        Vector away = entity.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (away.lengthSquared() < 1e-4) away = from.getDirection().setY(0);
        if (away.lengthSquared() < 1e-4) away = new Vector(0, 0, 1);
        entity.setVelocity(away.normalize().multiply(strength).setY(up));
    }

    /**
     * 한 점으로 끌어당깁니다. 가까우면 지나치지 않게 약해집니다.
     *
     * @param entity 끌 엔티티
     * @param to 끌어올 위치
     * @param strength 최대 속도
     */
    public static void pull(Entity entity, Location to, double strength) {
        Vector step = to.toVector().subtract(entity.getLocation().toVector());
        double distance = step.length();
        if (distance < 0.3) return;
        entity.setVelocity(step.normalize().multiply(Math.min(strength, distance * 0.4)).add(new Vector(0, 0.15, 0)));
    }

    /**
     * 위로 띄웁니다.
     *
     * @param entity 띄울 엔티티
     * @param height 올라갈 높이(블록)
     */
    public static void lift(Entity entity, double height) { entity.setVelocity(entity.getVelocity().setY(rise(height))); }

    /** 정한 높이까지 올라가는 처음 속도 */
    static double rise(double height) {
        double low = 0;
        double high = 10;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2;
            if (peak(middle) < height) low = middle;
            else high = middle;
        }
        return high;
    }

    private static double peak(double speed) {
        double y = 0;
        while (speed > 0) {
            y += speed;
            speed = (speed - GRAVITY) * DRAG;
        }
        return y;
    }

    /** 처음 속도로 던졌을 때 내려오면서 그 높이를 지나는 틱 */
    private static int flight(double speed, double dy) {
        double y = 0;
        int ticks = 0;
        while (ticks < 400 && (speed > 0 || y > dy)) {
            y += speed;
            speed = (speed - GRAVITY) * DRAG;
            ticks++;
        }
        return ticks;
    }

    /**
     * 공중에 있는 엔티티가 정한 위치에 떨어지도록 하는 속도를 계산합니다. 바닥에서 뛰면 첫 틱에 마찰을 받으므로 {@link #leap}을 쓰세요.
     *
     * @param from 시작 위치
     * @param to 떨어질 위치
     * @param height 두 위치 중 높은 곳보다 더 솟을 높이
     * @return 처음 속도
     */
    public static Vector leapVelocity(Location from, Location to, double height) { return leapVelocity(from, to, height, AIR); }

    /** @param first 첫 틱에 남는 가로 속도의 비율 */
    private static Vector leapVelocity(Location from, Location to, double height, double first) {
        double dy = to.getY() - from.getY();
        double up = rise(Math.max(0.1, Math.max(0, dy) + height));
        int ticks = Math.max(1, flight(up, dy));
        double reach = 1 + first * (1 - Math.pow(AIR, ticks - 1)) / (1 - AIR); // 속도 1로 갈 수 있는 거리
        return new Vector((to.getX() - from.getX()) / reach, up, (to.getZ() - from.getZ()) / reach);
    }

    /**
     * 정한 위치로 포물선을 그리며 뛰게 합니다. 살아 있는 엔티티에 맞춘 계산이며, 도중에 부딪히면 닿지 못합니다.
     *
     * @param entity 뛸 엔티티
     * @param to 떨어질 위치
     * @param height 더 솟을 높이
     */
    public static void leap(Entity entity, Location to, double height) {
        Location from = entity.getLocation();
        double floor = entity.isOnGround() ? from.clone().subtract(0, 0.2, 0).getBlock().getType().getSlipperiness() : 1; // 얼음은 미끄러워서 덜 줄어듦
        entity.setVelocity(leapVelocity(from, to, height, AIR * floor));
    }

    /**
     * 길을 따라 옮깁니다. 물리를 무시하므로 벽을 통과합니다.
     *
     * @param plugin 소유 플러그인
     * @param entity 옮길 엔티티
     * @param curve 길
     * @param time 걸리는 시간
     * @param easing 빠르기의 변화
     * @return 멈출 수 있는 작업
     */
    public static SnowTask along(Plugin plugin, Entity entity, Curve curve, Duration time, Easing easing) {
        SnowScheduler scheduler = SnowScheduler.of(plugin);
        return scheduler.entity(entity).during(time, 1, progress -> {
            entity.setVelocity(new Vector());
            entity.setFallDistance(0);
            scheduler.teleport(entity, curve.at(easing.at(progress)));
        }, () -> {});
    }

    /**
     * 중심 엔티티의 주위를 돌게 합니다. 소환한 검이나 정령에 씁니다.
     *
     * @param plugin 소유 플러그인
     * @param entity 돌 엔티티
     * @param center 중심 엔티티
     * @param radius 반지름
     * @param height 중심의 발에서의 높이
     * @param period 한 바퀴 도는 시간
     * @param offset 처음 각도(도). 여러 개를 고르게 놓을 때 씀
     * @return 멈출 수 있는 작업. 둘 중 하나가 사라지면 스스로 멈춤
     */
    public static SnowTask orbit(Plugin plugin, Entity entity, Entity center, double radius, double height, Duration period, double offset) {
        double[] ticks = {0};
        double full = Math.max(1, period.toMillis() / 50.0);
        SnowScheduler scheduler = SnowScheduler.of(plugin);
        return scheduler.entity(entity).runTimer(1, 1, task -> {
            if (!entity.isValid() || !center.isValid()) {
                task.cancel();
                return;
            }
            double angle = Math.toRadians(offset) + Math.PI * 2 * ticks[0]++ / full;
            Location at = center.getLocation().add(Math.sin(angle) * radius, height, Math.cos(angle) * radius);
            at.setYaw((float) -Math.toDegrees(angle));
            at.setPitch(0);
            scheduler.teleport(entity, at);
        });
    }

    /**
     * 떨어지지 않게 띄워 둡니다.
     *
     * @param plugin 소유 플러그인
     * @param entity 띄울 엔티티
     * @param time 띄울 시간
     * @param speed 위아래 속도를 정할 함수. 0이면 제자리
     * @return 멈출 수 있는 작업
     */
    public static SnowTask hover(Plugin plugin, Entity entity, Duration time, DoubleSupplier speed) {
        return SnowScheduler.of(plugin).entity(entity).during(time, 1, progress -> {
            entity.setVelocity(entity.getVelocity().setY(speed.getAsDouble()));
            entity.setFallDistance(0);
        }, () -> {});
    }
}
