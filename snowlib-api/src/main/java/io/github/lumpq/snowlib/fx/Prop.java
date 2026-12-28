package io.github.lumpq.snowlib.fx;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.Objects;

/**
 * 공중에 떠 있는 아이템, 블록, 글을 부드럽게 움직이는 소품입니다. Display 엔티티의 보간을 대신 다룹니다.
 *
 * <pre>{@code
 * Prop sword = Prop.item(plugin, location, new ItemStack(Material.DIAMOND_SWORD)).scale(1.5);
 * sword.turn(0, 180, 0, Duration.ofSeconds(1));       // 1초 동안 돌기
 * sword.moveTo(target, Duration.ofMillis(400));
 * sword.vanish(Duration.ofMillis(300));                // 작아지며 사라짐
 * }</pre>
 *
 * <p>서버에 저장되지 않으므로 서버를 다시 켜면 사라집니다. 계속 남아야 하는 장식에는 가구나 홀로그램을 쓰세요.
 */
public final class Prop {
    private final Plugin plugin;
    private final Display display;
    private final Quaternionf rotation = new Quaternionf();
    private final Vector3f offset = new Vector3f();
    private final Vector3f size = new Vector3f(1);
    private final boolean block;

    private Prop(Plugin plugin, Display display) {
        this.plugin = plugin;
        this.display = display;
        this.block = display instanceof BlockDisplay;
        apply(0);
    }

    /**
     * 아이템을 띄웁니다.
     *
     * @param plugin 소유 플러그인
     * @param at 위치
     * @param item 보여 줄 아이템
     * @return 새 소품
     */
    public static Prop item(Plugin plugin, Location at, ItemStack item) { return new Prop(plugin, spawn(at, ItemDisplay.class, entity -> entity.setItemStack(item))); }

    /**
     * 블록을 띄웁니다. 블록의 가운데가 위치에 옵니다.
     *
     * @param plugin 소유 플러그인
     * @param at 위치
     * @param data 보여 줄 블록
     * @return 새 소품
     */
    public static Prop block(Plugin plugin, Location at, BlockData data) { return new Prop(plugin, spawn(at, BlockDisplay.class, entity -> entity.setBlock(data))); }

    /**
     * 글을 띄웁니다. 항상 보는 사람을 향합니다.
     *
     * @param plugin 소유 플러그인
     * @param at 위치
     * @param mini MiniMessage 글
     * @return 새 소품
     */
    public static Prop text(Plugin plugin, Location at, String mini) {
        return new Prop(plugin, spawn(at, TextDisplay.class, entity -> {
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setBackgroundColor(Color.fromARGB(0));
            entity.setShadowed(true);
            entity.setText(SnowText.of(mini).legacy());
        }));
    }

    private static <T extends Display> T spawn(Location at, Class<T> type, java.util.function.Consumer<T> setup) {
        return Objects.requireNonNull(at.getWorld()).spawn(at, type, entity -> {
            entity.setPersistent(false);
            setup.accept(entity);
        });
    }

    /**
     * 실제 엔티티를 반환합니다. 밝기나 보이는 거리처럼 여기에 없는 설정을 바꿀 때 씁니다.
     *
     * @return Display 엔티티
     */
    public Display entity() { return display; }

    // ---- 모양 ----
    /**
     * 크기를 바로 바꿉니다.
     *
     * @param value 배율
     * @return 이 소품
     */
    public Prop scale(double value) { return scale(value, Duration.ZERO); }

    /**
     * 크기를 서서히 바꿉니다.
     *
     * @param value 배율
     * @param time 걸리는 시간
     * @return 이 소품
     */
    public Prop scale(double value, Duration time) {
        size.set((float) value);
        return apply(ticks(time));
    }

    /**
     * 가로, 세로, 앞뒤 크기를 따로 바꿉니다.
     *
     * @param x 가로 배율
     * @param y 세로 배율
     * @param z 앞뒤 배율
     * @param time 걸리는 시간
     * @return 이 소품
     */
    public Prop scale(double x, double y, double z, Duration time) {
        size.set((float) x, (float) y, (float) z);
        return apply(ticks(time));
    }

    /**
     * 지금 각도에서 더 돌립니다. 한 번에 180도 이상 돌리면 가까운 쪽으로 돌므로 나누어 부르세요.
     *
     * @param x 앞뒤 각도
     * @param y 좌우 각도
     * @param z 옆으로 기우는 각도
     * @param time 걸리는 시간
     * @return 이 소품
     */
    public Prop turn(double x, double y, double z, Duration time) {
        rotation.rotateXYZ((float) Math.toRadians(x), (float) Math.toRadians(y), (float) Math.toRadians(z));
        return apply(ticks(time));
    }

    /**
     * 엔티티는 그대로 두고 보이는 위치만 옮깁니다.
     *
     * @param x 가로
     * @param y 세로
     * @param z 앞뒤
     * @param time 걸리는 시간
     * @return 이 소품
     */
    public Prop offset(double x, double y, double z, Duration time) {
        offset.set((float) x, (float) y, (float) z);
        return apply(ticks(time));
    }

    /**
     * 빛나는 테두리를 켭니다.
     *
     * @param hex {@code #RRGGBB} 색
     * @return 이 소품
     */
    public Prop glow(String hex) {
        display.setGlowing(true);
        display.setGlowColorOverride(Brush.color(hex));
        return this;
    }

    /**
     * 어두운 곳에서도 밝게 보이게 합니다.
     *
     * @return 이 소품
     */
    public Prop bright() {
        display.setBrightness(new Display.Brightness(15, 15));
        return this;
    }

    private static int ticks(Duration time) { return (int) Math.max(0, time.toMillis() / 50); }

    private Prop apply(int ticks) {
        Vector3f move = new Vector3f(offset);
        if (block) move.add(new Vector3f(size).mul(-0.5f).rotate(rotation)); // 블록은 모서리가 기준이라 가운데로 옮김
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(new Transformation(move, new Quaternionf(rotation), new Vector3f(size), new Quaternionf()));
        return this;
    }

    // ---- 움직임 ----
    /**
     * 다른 위치로 부드럽게 옮깁니다.
     *
     * @param to 도착할 위치
     * @param time 걸리는 시간. 최대 59틱까지 부드럽게 이어짐
     * @return 이 소품
     */
    public Prop moveTo(Location to, Duration time) {
        display.setTeleportDuration(Math.min(59, ticks(time)));
        SnowScheduler.of(plugin).teleport(display, to);
        return this;
    }

    /**
     * 길을 따라 옮깁니다.
     *
     * @param curve 길
     * @param time 걸리는 시간
     * @param easing 빠르기의 변화
     * @return 멈출 수 있는 작업
     */
    public SnowTask along(Curve curve, Duration time, Easing easing) {
        display.setTeleportDuration(2);
        return Motion.along(plugin, display, curve, time, easing);
    }

    /**
     * 계속 돌립니다.
     *
     * @param period 한 바퀴 도는 시간
     * @return 멈출 수 있는 작업
     */
    public SnowTask spin(Duration period) {
        int step = Math.max(1, ticks(period) / 4);
        return SnowScheduler.of(plugin).entity(display).runTimer(2, step, task -> {
            if (display.isValid()) turn(0, 90, 0, Duration.ofMillis(step * 50L));
            else task.cancel();
        });
    }

    /**
     * 엔티티의 주위를 돌게 합니다.
     *
     * @param center 중심 엔티티
     * @param radius 반지름
     * @param height 높이
     * @param period 한 바퀴 도는 시간
     * @param offset 처음 각도(도)
     * @return 멈출 수 있는 작업
     */
    public SnowTask orbit(Entity center, double radius, double height, Duration period, double offset) {
        display.setTeleportDuration(2);
        return Motion.orbit(plugin, display, center, radius, height, period, offset);
    }

    /**
     * 시간이 지나면 없앱니다.
     *
     * @param time 남아 있을 시간
     * @return 이 소품
     */
    public Prop expire(Duration time) {
        SnowScheduler.of(plugin).entity(display).runLater(Math.max(1, ticks(time)), display::remove);
        return this;
    }

    /**
     * 작아지면서 사라집니다.
     *
     * @param time 걸리는 시간
     */
    public void vanish(Duration time) { scale(0, time).expire(time); }

    /** 바로 없앱니다. */
    public void remove() { display.remove(); }
}
