package io.github.lumpq.snowlib.flow;

import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleConsumer;

/**
 * 잠시 집중해야 끝나는 행동입니다. 시전, 채집, 귀환, 상자 열기에 씁니다.
 *
 * <pre>{@code
 * Channel.of(plugin, player, Duration.ofSeconds(3))
 *         .title("<aqua>귀환 중")
 *         .breakOnMove(0.5)
 *         .breakOnDamage()
 *         .onDone(() -> player.teleport(home))
 *         .onBreak(() -> SnowText.of("<red>취소되었습니다").send(player))
 *         .start();
 * }</pre>
 *
 * <p>한 엔티티는 한 번에 하나만 할 수 있고, 새로 시작하면 이전 행동이 끊깁니다. 기절하거나 침묵하면 항상 끊깁니다.
 */
public final class Channel {
    private static final Map<UUID, Channel> RUNNING = new ConcurrentHashMap<>();

    private final Plugin plugin;
    private final LivingEntity entity;
    private final long total;
    private String title;
    private double leash = -1;
    private boolean damage;
    private DoubleConsumer tick = progress -> {};
    private Runnable done = () -> {};
    private Runnable broken = () -> {};
    private Location from;
    private double health;
    private long passed;
    private SnowTask task;

    private Channel(Plugin plugin, LivingEntity entity, Duration time) {
        this.plugin = plugin;
        this.entity = entity;
        this.total = Math.max(1, time.toMillis() / 50);
    }

    /**
     * 집중할 행동을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param entity 행동할 엔티티
     * @param time 걸리는 시간
     * @return 시작 전의 행동
     */
    public static Channel of(Plugin plugin, LivingEntity entity, Duration time) { return new Channel(plugin, entity, time); }

    /**
     * 액션바에 이름과 진행 막대를 보여 줍니다.
     *
     * @param mini MiniMessage 이름
     * @return 이 행동
     */
    public Channel title(String mini) {
        title = mini;
        return this;
    }

    /**
     * 시작한 자리에서 멀어지면 끊습니다.
     *
     * @param distance 움직여도 되는 거리
     * @return 이 행동
     */
    public Channel breakOnMove(double distance) {
        leash = distance;
        return this;
    }

    /**
     * 체력이 줄면 끊습니다.
     *
     * @return 이 행동
     */
    public Channel breakOnDamage() {
        damage = true;
        return this;
    }

    /**
     * 진행되는 동안 2틱마다 실행합니다.
     *
     * @param action 0~1의 진행도를 받을 작업
     * @return 이 행동
     */
    public Channel onTick(DoubleConsumer action) {
        tick = action;
        return this;
    }

    /**
     * 끝까지 집중하면 실행합니다.
     *
     * @param action 실행할 작업
     * @return 이 행동
     */
    public Channel onDone(Runnable action) {
        done = action;
        return this;
    }

    /**
     * 도중에 끊기면 실행합니다.
     *
     * @param action 실행할 작업
     * @return 이 행동
     */
    public Channel onBreak(Runnable action) {
        broken = action;
        return this;
    }

    /**
     * 시작합니다.
     *
     * @return 이 행동
     */
    public Channel start() {
        Channel old = RUNNING.put(entity.getUniqueId(), this);
        if (old != null) old.end(false);
        from = entity.getLocation();
        health = entity.getHealth();
        task = SnowScheduler.of(plugin).entity(entity).runTimer(1, 2, current -> {
            passed += 2;
            boolean moved = leash >= 0 && (!entity.getWorld().equals(from.getWorld()) || entity.getLocation().distance(from) > leash);
            if (!entity.isValid() || entity.isDead() || moved || damage && entity.getHealth() < health - 0.01 || Combat.controlled(entity, Control.STUN) || Combat.controlled(entity, Control.SILENCE)) {
                end(false);
                return;
            }
            health = entity.getHealth();
            double progress = Math.min(1, (double) passed / total);
            if (title != null && entity instanceof Player player) SnowText.of(title + " <reset><aqua>" + SnowText.bar(progress, 20, "|", "") + "<dark_gray>" + SnowText.bar(1 - progress, 20, "|", "")).actionBar(player);
            tick.accept(progress);
            if (passed >= total) end(true);
        });
        return this;
    }

    private void end(boolean finished) {
        if (task == null || task.isCancelled()) return;
        task.cancel();
        RUNNING.remove(entity.getUniqueId(), this);
        (finished ? done : broken).run();
    }

    /** 직접 끊습니다. */
    public void cancel() { end(false); }

    /**
     * 엔티티가 집중하고 있는 행동을 찾습니다.
     *
     * @param entity 확인할 엔티티
     * @return 진행 중인 행동; 없으면 {@code null}
     */
    public static Channel of(LivingEntity entity) {
        Channel found = RUNNING.get(entity.getUniqueId());
        return found == null || found.task == null || found.task.isCancelled() ? null : found; // 소유 플러그인이 꺼지면 작업만 취소됨
    }
}
