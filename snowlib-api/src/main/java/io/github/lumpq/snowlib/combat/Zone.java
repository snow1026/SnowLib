package io.github.lumpq.snowlib.combat;

import io.github.lumpq.snowlib.fx.Brush;
import io.github.lumpq.snowlib.fx.Shape;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 바닥에 남아 안에 있는 생물에게 영향을 주는 범위입니다. 독 늪, 치유의 샘, 따라다니는 오라에 씁니다.
 *
 * <pre>{@code
 * Zone.at(player, target.getLocation()).radius(4).time(Duration.ofSeconds(6)).every(Duration.ofSeconds(1))
 *         .brush(Brush.dust("#66ff66", 1))
 *         .onEnter(enemy -> Combat.modify(enemy, Modifier.TAKEN, 20, Duration.ofSeconds(6)))
 *         .onTick(enemy -> Combat.damage(player, enemy, 2))
 *         .start(plugin);
 * }</pre>
 */
public final class Zone {
    private final LivingEntity caster;
    private Location center;
    private LivingEntity follow;
    private double radius = 3;
    private long life = 100;
    private long period = 20;
    private Brush brush;
    private Shape shape;
    private Predicate<LivingEntity> targets;
    private Consumer<LivingEntity> enter = entity -> {};
    private Consumer<LivingEntity> tick = entity -> {};
    private Consumer<LivingEntity> leave = entity -> {};
    private Consumer<Location> end = at -> {};
    private boolean stopped;

    private Zone(LivingEntity caster, Location center) {
        this.caster = caster;
        this.center = center.clone();
        this.targets = entity -> caster == null || Combat.enemies(caster, entity);
    }

    /**
     * 범위를 만듭니다. 기본값은 반지름 3, 5초 동안, 1초 간격입니다.
     *
     * @param caster 만든 엔티티. 기본으로 이 엔티티의 적에게만 영향을 줌; 없으면 {@code null}이고 모두에게 영향을 줌
     * @param center 중심
     * @return 새 범위
     */
    public static Zone at(LivingEntity caster, Location center) { return new Zone(caster, center); }

    /**
     * 만든 엔티티를 따라다니는 범위를 만듭니다. 그 엔티티가 사라지면 함께 끝납니다.
     *
     * @param caster 따라다닐 엔티티
     * @return 새 범위
     */
    public static Zone around(LivingEntity caster) {
        Zone zone = new Zone(caster, caster.getLocation());
        zone.follow = caster;
        return zone;
    }

    /**
     * 반지름을 정합니다.
     *
     * @param value 반지름
     * @return 이 범위
     */
    public Zone radius(double value) {
        radius = value;
        return this;
    }

    /**
     * 남아 있을 시간을 정합니다.
     *
     * @param value 시간
     * @return 이 범위
     */
    public Zone time(Duration value) {
        life = Math.max(1, value.toMillis() / 50);
        return this;
    }

    /**
     * {@link #onTick}의 간격을 정합니다.
     *
     * @param value 간격
     * @return 이 범위
     */
    public Zone every(Duration value) {
        period = Math.max(1, value.toMillis() / 50);
        return this;
    }

    /**
     * 테두리를 그릴 붓을 정합니다.
     *
     * @param value 붓
     * @return 이 범위
     */
    public Zone brush(Brush value) { return brush(value, null); }

    /**
     * 테두리 대신 그릴 모양까지 정합니다.
     *
     * @param value 붓
     * @param drawing 바닥에 그릴 모양; {@code null}이면 원
     * @return 이 범위
     */
    public Zone brush(Brush value, Shape drawing) {
        brush = value;
        shape = drawing;
        return this;
    }

    /**
     * 영향을 받을 대상을 정합니다.
     *
     * @param filter 조건
     * @return 이 범위
     */
    public Zone targets(Predicate<LivingEntity> filter) {
        targets = filter;
        return this;
    }

    /**
     * 처음 들어왔을 때 실행합니다. 나갔다 들어오면 다시 실행합니다.
     *
     * @param action 할 일
     * @return 이 범위
     */
    public Zone onEnter(Consumer<LivingEntity> action) {
        enter = action;
        return this;
    }

    /**
     * 안에 있는 대상마다 간격에 맞춰 실행합니다. 첫 번째는 시작하자마자 실행합니다.
     *
     * @param action 할 일
     * @return 이 범위
     */
    public Zone onTick(Consumer<LivingEntity> action) {
        tick = action;
        return this;
    }

    /**
     * 나가거나 범위가 끝날 때 안에 있던 대상마다 실행합니다.
     *
     * @param action 할 일
     * @return 이 범위
     */
    public Zone onLeave(Consumer<LivingEntity> action) {
        leave = action;
        return this;
    }

    /**
     * 끝날 때 한 번 실행합니다.
     *
     * @param action 마지막 중심을 받을 작업
     * @return 이 범위
     */
    public Zone onEnd(Consumer<Location> action) {
        end = action;
        return this;
    }

    /**
     * 시작합니다. 한 번만 부르세요.
     *
     * @param plugin 소유 플러그인
     * @return 이 범위
     */
    public Zone start(Plugin plugin) {
        Shape ring = shape != null ? shape : Shape.circle(radius, Math.clamp((int) (radius * 14), 12, 160));
        SnowScheduler.of(plugin).region(center).runLater(1, () -> step(plugin, ring, new HashMap<>(), 0));
        return this;
    }

    private void step(Plugin plugin, Shape ring, Map<UUID, LivingEntity> inside, long passed) {
        if (follow != null) {
            if (follow.isValid()) center = follow.getLocation();
            else stopped = true;
        }
        if (stopped || passed >= life) {
            inside.values().forEach(leave);
            end.accept(center.clone());
            return;
        }
        if (brush != null && passed % 5 == 0) brush.flat(ring, center.clone().add(0, 0.1, 0));
        List<LivingEntity> found = Find.around(center, radius).where(targets).list();
        inside.values().removeIf(entity -> {
            if (found.contains(entity)) return false;
            leave.accept(entity);
            return true;
        });
        for (LivingEntity entity : found) {
            if (inside.put(entity.getUniqueId(), entity) == null) enter.accept(entity);
            if (passed % period == 0) tick.accept(entity);
        }
        SnowScheduler.of(plugin).region(center).runLater(1, () -> step(plugin, ring, inside, passed + 1));
    }

    /** 다음 틱에 끝냅니다. */
    public void stop() { stopped = true; }
}
