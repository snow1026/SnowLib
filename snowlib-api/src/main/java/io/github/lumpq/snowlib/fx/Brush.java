package io.github.lumpq.snowlib.fx;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * 파티클로 점, 선, 모양을 그리는 붓입니다.
 *
 * <pre>{@code
 * Brush fire = Brush.of(Particle.FLAME).speed(0.02);
 * fire.draw(Shape.circle(3, 40), player.getLocation());
 * fire.line(from, to, 0.3);
 *
 * Brush.dust("#66ccff", 1.2).animate(plugin, Shape.helix(1, 3, 3, 90), location, Duration.ofSeconds(1)); // 차례로 나타남
 * }</pre>
 *
 * <p>설정 메서드는 새 붓을 반환하고 원래 붓은 바뀌지 않으므로, 하나를 만들어 두고 나누어 써도 됩니다.
 */
public final class Brush {
    private final Particle particle;
    private final Object data;
    private final int count;
    private final double spread;
    private final double speed;
    private final Collection<? extends Player> viewers;

    private Brush(Particle particle, Object data, int count, double spread, double speed, Collection<? extends Player> viewers) {
        this.particle = particle;
        this.data = data;
        this.count = count;
        this.spread = spread;
        this.speed = speed;
        this.viewers = viewers;
    }

    // ---- 만들기 ----
    /**
     * 파티클로 붓을 만듭니다.
     *
     * @param particle 파티클. 색이나 블록이 필요한 종류는 {@link #data(Object)}로 값을 정해야 함
     * @return 새 붓
     */
    public static Brush of(Particle particle) { return new Brush(particle, null, 1, 0, 0, null); }

    /**
     * 색이 있는 먼지 붓입니다.
     *
     * @param hex {@code #RRGGBB} 색
     * @param size 0.01~4의 크기
     * @return 새 붓
     */
    public static Brush dust(String hex, double size) { return of(Particle.DUST).data(new Particle.DustOptions(color(hex), (float) size)); }

    /**
     * 색이 서서히 바뀌는 먼지 붓입니다.
     *
     * @param from 처음 색. {@code #RRGGBB}
     * @param to 나중 색
     * @param size 0.01~4의 크기
     * @return 새 붓
     */
    public static Brush dust(String from, String to, double size) {
        return of(Particle.DUST_COLOR_TRANSITION).data(new Particle.DustTransition(color(from), color(to), (float) size));
    }

    /**
     * 블록 조각 붓입니다.
     *
     * @param block 블록
     * @return 새 붓
     */
    public static Brush block(Material block) { return of(Particle.BLOCK).data(block.createBlockData()); }

    /**
     * 아이템 조각 붓입니다.
     *
     * @param item 아이템
     * @return 새 붓
     */
    public static Brush item(ItemStack item) { return of(Particle.ITEM).data(item.clone()); }

    /** #RRGGBB */
    static Color color(String hex) {
        if (!hex.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("색은 #RRGGBB 형식입니다: " + hex);
        return Color.fromRGB(Integer.parseInt(hex.substring(1), 16));
    }

    // ---- 설정 ----
    /**
     * 파티클에 필요한 값을 정합니다.
     *
     * @param value 색, 블록 같은 값
     * @return 새 붓
     */
    public Brush data(Object value) { return new Brush(particle, value, count, spread, speed, viewers); }

    /**
     * 점마다 나오는 개수를 정합니다. 기본값은 1입니다.
     *
     * @param value 개수
     * @return 새 붓
     */
    public Brush count(int value) { return new Brush(particle, data, value, spread, speed, viewers); }

    /**
     * 점 주변으로 퍼지는 정도를 정합니다.
     *
     * @param blocks 퍼지는 폭
     * @return 새 붓
     */
    public Brush spread(double blocks) { return new Brush(particle, data, count, blocks, speed, viewers); }

    /**
     * 파티클이 움직이는 빠르기를 정합니다.
     *
     * @param value 빠르기. 0이면 제자리
     * @return 새 붓
     */
    public Brush speed(double value) { return new Brush(particle, data, count, spread, value, viewers); }

    /**
     * 정한 플레이어에게만 보여 줍니다.
     *
     * @param players 볼 플레이어. 나중에 바뀌는 목록을 넘겨도 됨
     * @return 새 붓
     */
    public Brush to(Collection<? extends Player> players) { return new Brush(particle, data, count, spread, speed, players); }

    /**
     * 정한 플레이어에게만 보여 줍니다.
     *
     * @param players 볼 플레이어
     * @return 새 붓
     */
    public Brush to(Player... players) { return to(List.of(players)); }

    // ---- 그리기 ----
    /**
     * 한 점을 그립니다.
     *
     * @param at 위치
     */
    public void point(Location at) {
        World world = Objects.requireNonNull(at.getWorld());
        if (viewers == null) {
            world.spawnParticle(particle, at, count, spread, spread, spread, speed, data);
            return;
        }
        for (Player viewer : viewers) if (viewer.getWorld().equals(world)) viewer.spawnParticle(particle, at, count, spread, spread, spread, speed, data);
    }

    /**
     * 여러 점을 그립니다.
     *
     * @param points 위치들
     */
    public void points(Collection<Location> points) { points.forEach(this::point); }

    /**
     * 모양을 위치가 보는 방향에 맞춰 그립니다.
     *
     * @param shape 모양
     * @param at 중심
     */
    public void draw(Shape shape, Location at) { points(shape.at(at)); }

    /**
     * 모양을 바닥에 평평하게 그립니다. 좌우 방향만 따릅니다.
     *
     * @param shape 모양
     * @param at 중심
     */
    public void flat(Shape shape, Location at) { points(shape.flat(at)); }

    /**
     * 두 위치를 잇는 선을 그립니다.
     *
     * @param from 시작
     * @param to 끝
     * @param spacing 점 사이의 간격
     */
    public void line(Location from, Location to, double spacing) { curve(Curve.line(from, to), spacing); }

    /**
     * 길을 따라 그립니다.
     *
     * @param curve 길
     * @param spacing 점 사이의 간격
     */
    public void curve(Curve curve, double spacing) { points(curve.points(Math.clamp((int) Math.ceil(curve.length() / Math.max(0.05, spacing)) + 1, 2, 2000))); }

    // ---- 움직임 ----
    /**
     * 모양의 점을 순서대로 조금씩 그려 나갑니다.
     *
     * @param plugin 소유 플러그인
     * @param shape 모양
     * @param at 중심
     * @param time 다 그리는 데 걸리는 시간
     * @return 멈출 수 있는 작업
     */
    public SnowTask animate(Plugin plugin, Shape shape, Location at, Duration time) {
        List<Location> points = shape.at(at);
        int[] drawn = {0};
        return SnowScheduler.of(plugin).region(at).during(time, 1, progress -> {
            int until = (int) Math.ceil(points.size() * progress);
            for (; drawn[0] < until; drawn[0]++) point(points.get(drawn[0]));
        }, () -> {});
    }

    /**
     * 엔티티를 따라다니며 모양을 계속 그립니다. 날개, 오라, 발밑의 원에 씁니다.
     *
     * @param plugin 소유 플러그인
     * @param shape 모양
     * @param entity 따라갈 엔티티
     * @param time 그릴 시간; {@code null}이면 취소할 때까지
     * @param turn 한 번 그릴 때마다 돌릴 각도. 0이면 돌지 않음
     * @return 멈출 수 있는 작업
     */
    public SnowTask follow(Plugin plugin, Shape shape, Entity entity, Duration time, double turn) {
        long limit = time == null ? Long.MAX_VALUE : Math.max(1, time.toMillis() / 50);
        long[] passed = {0};
        return SnowScheduler.of(plugin).entity(entity).runTimer(1, 3, task -> {
            if (!entity.isValid() || passed[0] >= limit) {
                task.cancel();
                return;
            }
            flat(turn == 0 ? shape : shape.rotateY(turn * passed[0] / 3), entity.getLocation());
            passed[0] += 3;
        });
    }
}
