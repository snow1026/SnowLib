package io.github.lumpq.snowlib.combat;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.fx.Brush;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.system.Damage;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 전투에 자주 쓰는 동작을 한 줄로 실행합니다. yml이나 항목을 정의하지 않아도 됩니다.
 *
 * <pre>{@code
 * Combat.damage(player, target, 12);
 * Combat.control(target, Control.STUN, Duration.ofSeconds(2), player);
 * Combat.shield(player, 20, Duration.ofSeconds(8));
 * Combat.modify(target, Modifier.TAKEN, 25, Duration.ofSeconds(5));       // 받는 피해 25% 증가
 * Combat.overTime(plugin, target, 5, Duration.ofSeconds(1), () -> Combat.damage(player, target, 2));
 * }</pre>
 *
 * <p>대상을 고르려면 {@link Find}, 날아가는 공격은 {@link Shot}, 장판은 {@link Zone}, 미리 보이는 범위 공격은 {@link Telegraph}를 쓰세요.
 * 엔티티를 다룰 수 있는 스레드에서 부르세요.
 */
public final class Combat {
    private Combat() {}

    private static SnowCombat service() { return SnowProvider.get().combat(); }

    // ---- 피해와 회복 ----
    /**
     * 피해를 줍니다. 능력치와 피해 단계를 정의했으면 함께 계산하고, 무적 시간은 무시합니다.
     *
     * @param attacker 공격자; 없으면 {@code null}
     * @param target 대상
     * @param amount 피해
     * @return 실제로 준 피해
     */
    public static double damage(LivingEntity attacker, LivingEntity target, double amount) { return Damage.of(amount).attacker(attacker).deal(target); }

    /**
     * 갑옷, 저항, 보호막을 모두 무시하고 체력을 직접 줄입니다. 죽으면 공격자가 처치한 것으로 셉니다.
     *
     * @param attacker 공격자; 없으면 {@code null}
     * @param target 대상
     * @param amount 줄일 체력
     */
    public static void trueDamage(LivingEntity attacker, LivingEntity target, double amount) {
        if (amount <= 0 || target.isDead() || service().isProtected(target)) return;
        if (target.getHealth() > amount) {
            target.setHealth(target.getHealth() - amount);
            target.playHurtAnimation(0);
            return;
        }
        // 처치한 사람과 전리품이 기록되도록 마지막은 보통 공격으로 끝냄
        target.setAbsorptionAmount(0);
        target.setHealth(Math.min(target.getHealth(), 0.01));
        target.setNoDamageTicks(0);
        if (attacker != null && attacker != target) target.damage(1000, attacker);
        else target.damage(1000);
    }

    /**
     * 체력을 회복합니다. {@link Control#WOUND}와 {@link Modifier#HEALING}을 따릅니다.
     *
     * @param target 대상
     * @param amount 회복할 양
     * @return 실제로 회복한 양
     */
    public static double heal(LivingEntity target, double amount) {
        if (amount <= 0 || target.isDead() || controlled(target, Control.WOUND)) return 0;
        double before = target.getHealth();
        double next = Math.clamp(before + amount * Math.max(0, 1 + modifier(target, Modifier.HEALING) / 100), 0, maxHealth(target));
        if (next > before) target.setHealth(next);
        return Math.max(0, next - before);
    }

    /**
     * 최대 체력을 읽습니다. 서버 버전마다 다른 속성 이름을 대신 처리합니다.
     *
     * @param entity 엔티티
     * @return 최대 체력
     */
    public static double maxHealth(LivingEntity entity) {
        AttributeInstance max = SnowProvider.get().lookup().attribute("max_health").map(entity::getAttribute).orElse(null);
        return max == null ? 20 : max.getValue();
    }

    /**
     * 체력의 비율을 읽습니다.
     *
     * @param entity 엔티티
     * @return 0~1
     */
    public static double healthRatio(LivingEntity entity) { return entity.isDead() ? 0 : Math.clamp(entity.getHealth() / Math.max(0.01, maxHealth(entity)), 0, 1); }

    /**
     * 체력이 정한 비율보다 적으면 바로 처치합니다.
     *
     * @param attacker 공격자
     * @param target 대상
     * @param percent 기준 체력(퍼센트)
     * @return 처치했으면 {@code true}
     */
    public static boolean execute(LivingEntity attacker, LivingEntity target, double percent) {
        if (target.isDead() || healthRatio(target) * 100 > percent || service().isProtected(target)) return false;
        trueDamage(attacker, target, target.getHealth());
        return target.isDead();
    }

    /**
     * 대상이 살아 있는 동안 간격마다 되풀이합니다. 지속 피해나 지속 회복에 씁니다.
     *
     * @param plugin 소유 플러그인
     * @param target 대상
     * @param times 횟수
     * @param every 간격. 첫 번째도 간격만큼 기다린 뒤 실행
     * @param action 할 일
     * @return 도중에 멈출 수 있는 작업
     */
    public static SnowTask overTime(Plugin plugin, LivingEntity target, int times, Duration every, Runnable action) {
        long period = Math.max(1, every.toMillis() / 50);
        int[] left = {times};
        return SnowScheduler.of(plugin).entity(target).runTimer(period, period, task -> {
            if (left[0]-- <= 0 || !target.isValid() || target.isDead()) {
                task.cancel();
                return;
            }
            action.run();
            if (left[0] <= 0) task.cancel();
        });
    }

    // ---- 상태 ----
    /**
     * 행동을 빼앗습니다. 이미 걸려 있으면 더 긴 시간으로 바뀝니다.
     *
     * @param target 대상
     * @param control 효과
     * @param time 지속 시간
     * @param source 건 엔티티; 없으면 {@code null}
     * @return 걸렸으면 {@code true}; 무적이거나 {@link ControlEvent}가 취소되면 {@code false}
     */
    public static boolean control(LivingEntity target, Control control, Duration time, LivingEntity source) { return service().control(target, control, time, source); }

    /**
     * 빼앗은 행동을 모두 돌려줍니다.
     *
     * @param target 대상
     */
    public static void cleanse(LivingEntity target) { service().release(target, null); }

    /**
     * 효과 하나를 풉니다.
     *
     * @param target 대상
     * @param control 풀 효과
     */
    public static void release(LivingEntity target, Control control) { service().release(target, control); }

    /**
     * 효과가 걸려 있는지 확인합니다.
     *
     * @param target 대상
     * @param control 효과
     * @return 걸려 있으면 {@code true}
     */
    public static boolean controlled(LivingEntity target, Control control) { return !service().remaining(target, control).isZero(); }

    /**
     * 효과의 남은 시간을 구합니다.
     *
     * @param target 대상
     * @param control 효과
     * @return 남은 시간; 걸려 있지 않으면 0
     */
    public static Duration remaining(LivingEntity target, Control control) { return service().remaining(target, control); }

    /**
     * 피해를 대신 받는 보호막을 줍니다. 다시 주면 새 값으로 바뀝니다.
     *
     * @param target 대상
     * @param amount 막을 피해
     * @param time 지속 시간
     */
    public static void shield(LivingEntity target, double amount, Duration time) { service().shield(target, "", amount, time); }

    /**
     * 출처가 다른 보호막을 따로 줍니다. 먼저 끝나는 것부터 줄어듭니다.
     *
     * @param target 대상
     * @param key 출처
     * @param amount 막을 피해
     * @param time 지속 시간
     */
    public static void shield(LivingEntity target, String key, double amount, Duration time) { service().shield(target, key, amount, time); }

    /**
     * 남은 보호막을 읽습니다.
     *
     * @param target 대상
     * @return 막을 수 있는 피해
     */
    public static double shield(LivingEntity target) { return service().shield(target); }

    /**
     * 전투 수치를 잠시 바꿉니다. 다시 걸면 새 값으로 바뀝니다.
     *
     * @param target 대상
     * @param modifier 바꿀 수치
     * @param percent 더할 퍼센트. 음수면 줄임
     * @param time 지속 시간
     */
    public static void modify(LivingEntity target, Modifier modifier, double percent, Duration time) { service().modify(target, modifier, "", percent, time); }

    /**
     * 출처가 다른 수치를 따로 겁니다. 출처가 다르면 더해집니다.
     *
     * @param target 대상
     * @param modifier 바꿀 수치
     * @param key 출처
     * @param percent 더할 퍼센트
     * @param time 지속 시간
     */
    public static void modify(LivingEntity target, Modifier modifier, String key, double percent, Duration time) { service().modify(target, modifier, key, percent, time); }

    /**
     * 걸린 수치를 모두 더합니다.
     *
     * @param target 대상
     * @param modifier 수치
     * @return 퍼센트
     */
    public static double modifier(LivingEntity target, Modifier modifier) { return service().modifier(target, modifier); }

    /**
     * 잠시 무적으로 만듭니다. 구르기나 등장 연출에 씁니다.
     *
     * @param target 대상
     * @param time 지속 시간
     */
    public static void protect(LivingEntity target, Duration time) { service().protect(target, time); }

    /**
     * 무적인지 확인합니다.
     *
     * @param target 대상
     * @return {@link #protect}로 무적이면 {@code true}
     */
    public static boolean isProtected(LivingEntity target) { return service().isProtected(target); }

    // ---- 기록 ----
    /**
     * 최근에 싸웠는지 확인합니다. 전투 중에 순간이동이나 접속 종료를 막을 때 씁니다.
     *
     * @param entity 엔티티
     * @param window 전투로 볼 시간
     * @return 그 시간 안에 피해를 주거나 받았으면 {@code true}
     */
    public static boolean inFight(LivingEntity entity, Duration window) { return service().sinceFight(entity).compareTo(window) < 0; }

    /**
     * 마지막으로 공격한 엔티티를 찾습니다.
     *
     * @param victim 맞은 엔티티
     * @return 공격자; 없거나 사라졌으면 {@code null}
     */
    public static LivingEntity lastAttacker(LivingEntity victim) { return service().lastAttacker(victim); }

    /**
     * 이어서 때린 횟수를 읽습니다.
     *
     * @param attacker 공격자
     * @param window 다음 타격까지 허용할 시간
     * @return 이어진 횟수
     */
    public static int combo(LivingEntity attacker, Duration window) { return service().combo(attacker, window); }

    /**
     * 공격자마다 준 피해를 읽습니다. 보스를 잡은 보상을 나눌 때 씁니다.
     *
     * @param victim 맞은 엔티티
     * @return 많이 준 순서의 피해량
     */
    public static Map<UUID, Double> contributions(LivingEntity victim) { return service().contributions(victim); }

    /**
     * 몹의 적대감 표를 가져옵니다.
     *
     * @param mob 몹
     * @return 적대감 표
     */
    public static Threat threat(Mob mob) { return service().threat(mob); }

    /**
     * 적인지 확인합니다. 같은 그룹, 소환수, PVP 설정을 따릅니다.
     *
     * @param entity 기준 엔티티
     * @param other 확인할 엔티티
     * @return 적이면 {@code true}
     */
    public static boolean enemies(LivingEntity entity, LivingEntity other) { return service().enemies(entity, other); }

    // ---- 위치 ----
    /**
     * 뒤에서 공격하는지 확인합니다.
     *
     * @param attacker 공격자
     * @param target 대상
     * @return 대상의 등 뒤 120도 안에 있으면 {@code true}
     */
    public static boolean behind(LivingEntity attacker, LivingEntity target) {
        Vector look = target.getLocation().getDirection().setY(0);
        Vector to = attacker.getLocation().toVector().subtract(target.getLocation().toVector()).setY(0);
        return look.lengthSquared() > 1e-6 && to.lengthSquared() > 1e-6 && look.angle(to) > Math.toRadians(120);
    }

    /**
     * 서로 마주 보고 있는지 확인합니다. 방패 막기나 시선 공격에 씁니다.
     *
     * @param entity 보는 엔티티
     * @param target 확인할 위치
     * @param degrees 정면으로 볼 전체 각도
     * @return 그 각도 안에 있으면 {@code true}
     */
    public static boolean facing(LivingEntity entity, Location target, double degrees) {
        Vector to = target.toVector().subtract(entity.getEyeLocation().toVector());
        return to.lengthSquared() < 1e-6 || entity.getEyeLocation().getDirection().angle(to) <= Math.toRadians(degrees / 2);
    }

    // ---- 바로 쓰는 공격 ----
    /**
     * 앞을 부채꼴로 벱니다. 자국은 비스듬히 그려집니다.
     *
     * @param caster 공격자
     * @param range 거리
     * @param degrees 각도
     * @param brush 자국을 그릴 붓; {@code null}이면 그리지 않음
     * @param hit 맞은 적마다 할 일
     * @return 맞은 적
     */
    public static List<LivingEntity> slash(LivingEntity caster, double range, double degrees, Brush brush, Consumer<LivingEntity> hit) {
        if (brush != null) brush.draw(io.github.lumpq.snowlib.fx.Shape.arc(range * 0.8, degrees, Math.max(8, (int) (range * degrees / 12))).rotateZ(20), caster.getEyeLocation().subtract(0, 0.4, 0));
        List<LivingEntity> found = Find.from(caster).cone(range, degrees).enemies().visible().list();
        found.forEach(hit);
        return found;
    }

    /**
     * 보는 방향으로 광선을 쏩니다. 벽에 막히고, 경로의 적을 모두 맞힙니다.
     *
     * @param caster 공격자
     * @param range 거리
     * @param width 굵기
     * @param brush 광선을 그릴 붓; {@code null}이면 그리지 않음
     * @param hit 맞은 적마다 할 일
     * @return 광선이 끝난 위치
     */
    public static Location beam(LivingEntity caster, double range, double width, Brush brush, Consumer<LivingEntity> hit) {
        Location eye = caster.getEyeLocation();
        RayTraceResult wall = caster.getWorld().rayTraceBlocks(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true);
        double reach = wall == null ? range : wall.getHitPosition().distance(eye.toVector());
        Location end = eye.clone().add(eye.getDirection().multiply(reach));
        if (brush != null) brush.line(eye.clone().subtract(0, 0.3, 0), end, 0.3);
        Find.from(caster).line(reach, width).enemies().nearest().forEach(hit);
        return end;
    }

    /**
     * 플레이어가 치명타가 되는 자세로 공격하는지 확인합니다. 바닐라처럼 떨어지는 중이어야 합니다.
     *
     * @param player 플레이어
     * @return 떨어지는 중이고 달리거나 물속, 사다리에 있지 않으면 {@code true}
     */
    @SuppressWarnings("deprecation")
    public static boolean falling(Player player) { return player.getFallDistance() > 0 && !player.isOnGround() && !player.isSprinting() && !player.isInWater() && !player.isClimbing() && player.getVehicle() == null; }
}
