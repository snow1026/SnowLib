package io.github.lumpq.snowlib.ai;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 몹의 행동 규칙입니다. 순찰하다가, 발견하면 쫓고, 놓치면 찾아보고, 위험하면 도망치는 흐름을 메서드 몇 개로 정합니다.
 *
 * <pre>{@code
 * MobBrain.builder()
 *         .patrol(8)                 // 처음 자리에서 8칸 안을 돌아다님
 *         .detect(16).angle(120)     // 앞 120도, 16칸 안의 플레이어를 발견
 *         .chase(1.2)                // 조금 빠르게 쫓음
 *         .attack(5, Duration.ofSeconds(1))
 *         .flee(30, 1.4)             // 체력이 30%보다 적으면 도망
 *         .leash(32)                 // 처음 자리에서 32칸보다 멀어지면 포기하고 돌아감
 *         .help(12)                  // 12칸 안의 같은 몹도 함께 공격
 *         .apply(plugin, zombie);
 * }</pre>
 *
 * <p>규칙을 넣으면 바닐라의 이동과 대상 찾기는 멈추고, 물에 뜨기처럼 이동하지 않는 행동은 남습니다. 주민, 피글린, 워든처럼
 * 다른 방식으로 생각하는 몹은 바닐라의 움직임이 섞일 수 있습니다. 규칙은 몹에 저장되지 않으므로 청크가 다시 올라오면 다시 넣어야
 * 합니다. {@code content/mobs}의 yml에 {@code brain}으로 적으면 자동으로 다시 들어갑니다.
 *
 * @param sense 발견하는 방법
 * @param fight 쫓고 공격하는 방법; 싸우지 않으면 {@code null}
 * @param roam 순찰하는 방법; 제자리에 있으면 {@code null}
 * @param flee 도망치는 때; 도망치지 않으면 {@code null}
 * @param follow 따라다닐 대상; 없으면 {@code null}
 * @param leash 처음 자리에서 벗어날 수 있는 거리; 0이면 제한 없음
 * @param help 함께 싸울 같은 몹을 부르는 거리; 0이면 부르지 않음
 * @param retaliate 맞으면 되받아치는지 여부
 * @param healOnReturn 포기하고 돌아가면 체력을 모두 채우는지 여부
 * @param behaviors 직접 더한 행동
 * @param enter 상태가 시작될 때 할 일
 */
@SuppressWarnings("unused")
public record MobBrain(Sense sense, Fight fight, Roam roam, Flee flee, Follow follow, double leash, double help, boolean retaliate, boolean healOnReturn,
                       List<Behavior> behaviors, Map<String, List<Consumer<Mind>>> enter) {
    /**
     * 발견하는 방법입니다.
     *
     * @param range 거리; 0이면 스스로 찾지 않음
     * @param angle 시야각(도); 360이면 뒤도 봄
     * @param walls 벽 너머도 알아차리는지 여부
     * @param sneak 웅크린 대상에게 적용할 거리 비율
     * @param memory 보이지 않게 된 대상을 기억하는 시간
     * @param targets 노릴 대상
     */
    public record Sense(double range, double angle, boolean walls, double sneak, Duration memory, Predicate<LivingEntity> targets) {}

    /**
     * 쫓고 공격하는 방법입니다.
     *
     * @param speed 쫓는 빠르기
     * @param reach 공격이 닿는 거리(몸과 몸 사이)
     * @param every 공격 간격
     * @param keep 이보다 가까우면 물러남; 0이면 물러나지 않음
     * @param attack 공격 방법; {@code null}이면 바닐라의 근접 공격
     */
    public record Fight(double speed, double reach, Duration every, double keep, BiConsumer<Mind, LivingEntity> attack) {}

    /**
     * 순찰하는 방법입니다.
     *
     * @param radius 처음 자리에서 돌아다닐 거리
     * @param route 차례로 들를 곳; 비어 있으면 무작위로 돌아다님
     * @param speed 빠르기
     * @param pause 도착해서 쉬는 시간; 실제로는 절반에서 1.5배 사이
     */
    public record Roam(double radius, List<Location> route, double speed, Duration pause) {}

    /**
     * 도망치는 때입니다.
     *
     * @param below 체력(%)이 이보다 적으면 도망; 100이면 다치지 않아도 피함
     * @param range 이 거리 안에 위협이 있을 때만 도망
     * @param speed 빠르기
     */
    public record Flee(double below, double range, double speed) {}

    /**
     * 따라다니는 방법입니다.
     *
     * @param who 따라다닐 엔티티; {@code null}을 돌려주면 따라가지 않음
     * @param near 이 거리까지 다가가면 멈춤
     * @param far 이보다 멀어지면 순간이동
     * @param speed 빠르기
     */
    public record Follow(Supplier<? extends Entity> who, double near, double far, double speed) {}

    /**
     * 규칙을 만들기 시작합니다.
     *
     * @return 빌더
     */
    public static Builder builder() { return new Builder(); }

    /**
     * 자리를 지키는 몹입니다. 주변을 돌아다니다 플레이어를 쫓고, 멀어지면 돌아갑니다.
     *
     * @param radius 돌아다니는 거리; 이 거리의 두 배까지 발견하고 세 배까지 쫓음
     * @return 더 고칠 수 있는 빌더
     */
    public static Builder guard(double radius) { return builder().patrol(radius).detect(radius * 2).chase(1.2).leash(radius * 3).help(radius); }

    /**
     * 플레이어가 다가오면 도망치는 몹입니다.
     *
     * @param range 도망치기 시작하는 거리
     * @return 더 고칠 수 있는 빌더
     */
    public static Builder coward(double range) { return builder().patrol(8).detect(range).flee(100, 1.5).fleeRange(range).retaliate(false); }

    /**
     * 주인을 따라다니며 주인의 적과 싸우는 몹입니다. 주인이 때린 대상이나 주인을 때린 대상을 공격합니다.
     *
     * @param owner 주인
     * @return 더 고칠 수 있는 빌더
     */
    public static Builder companion(LivingEntity owner) { return builder().follow(owner, 3, 24).chase(1.3).guarding(owner); }

    /**
     * 활처럼 화살을 쏘는 공격을 만듭니다.
     *
     * @param damage 피해
     * @param speed 화살의 빠르기; 1.6이 스켈레톤과 비슷함
     * @return {@link Builder#attack(double, Duration, BiConsumer)}에 넣을 공격
     */
    public static BiConsumer<Mind, LivingEntity> arrow(double damage, double speed) {
        return (mind, target) -> {
            Location eye = mind.mob().getEyeLocation();
            Vector to = target.getEyeLocation().subtract(0, 0.3, 0).toVector().subtract(eye.toVector());
            if (to.lengthSquared() < 1e-4) return;
            double far = Math.hypot(to.getX(), to.getZ());
            to.setY(to.getY() + far * far * 0.025 / (speed * speed)); // 날아가는 동안 떨어지는 만큼 위로
            Arrow arrow = mind.mob().launchProjectile(Arrow.class, to.normalize().multiply(speed));
            arrow.setDamage(damage / speed); // 바닐라는 빠르기를 곱해 피해를 계산함
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        };
    }

    /**
     * 몹에 넣습니다. 몹을 소유한 스레드에서 호출하세요.
     *
     * @param plugin 소유 플러그인
     * @param mob 몹
     * @return 몹의 생각
     */
    public Mind apply(Plugin plugin, Mob mob) { return SnowProvider.get().brains().attach(plugin, mob, this); }

    /** {@link MobBrain}을 만드는 빌더입니다. */
    public static final class Builder {
        private double range;
        private double angle = 360;
        private boolean walls;
        private double sneak = 0.5;
        private Duration memory = Duration.ofSeconds(4);
        private Predicate<LivingEntity> targets = Player.class::isInstance;
        private boolean fights;
        private double chaseSpeed = 1.2;
        private double reach = 0.8;
        private Duration every = Duration.ofSeconds(1);
        private double keep;
        private BiConsumer<Mind, LivingEntity> attack;
        private double radius;
        private List<Location> route = List.of();
        private double walkSpeed = 0.8;
        private Duration pause = Duration.ofSeconds(3);
        private double fleeBelow;
        private double fleeRange = 16;
        private double fleeSpeed = 1.4;
        private Follow follow;
        private double leash;
        private double help;
        private Boolean retaliate;
        private boolean healOnReturn;
        private final List<Behavior> behaviors = new ArrayList<>();
        private final Map<String, List<Consumer<Mind>>> enter = new LinkedHashMap<>();

        private Builder() {}

        // ---- 순찰 ----
        /**
         * 처음 자리에서 이 거리 안을 돌아다닙니다.
         *
         * @param blocks 거리
         * @return 이 빌더
         */
        public Builder patrol(double blocks) {
            radius = blocks;
            return this;
        }

        /**
         * 정한 곳을 차례로 돕니다. 마지막 다음에는 처음으로 돌아갑니다.
         *
         * @param points 들를 곳
         * @return 이 빌더
         */
        public Builder route(Location... points) { return route(List.of(points)); }

        /**
         * 정한 곳을 차례로 돕니다.
         *
         * @param points 들를 곳
         * @return 이 빌더
         */
        public Builder route(List<Location> points) {
            route = points.stream().map(Location::clone).toList();
            return this;
        }

        /**
         * 순찰하는 빠르기와 쉬는 시간을 정합니다.
         *
         * @param speed 빠르기; 기본값 0.8
         * @param rest 도착해서 쉬는 시간; 기본값 3초
         * @return 이 빌더
         */
        public Builder walk(double speed, Duration rest) {
            walkSpeed = speed;
            pause = rest;
            return this;
        }

        // ---- 발견 ----
        /**
         * 이 거리 안의 대상을 발견합니다.
         *
         * @param blocks 거리
         * @return 이 빌더
         */
        public Builder detect(double blocks) {
            range = blocks;
            return this;
        }

        /**
         * 앞쪽의 이 각도 안에 있는 대상만 발견합니다. 뒤로 숨어서 다가갈 수 있게 됩니다.
         *
         * @param degrees 시야각; 기본값 360
         * @return 이 빌더
         */
        public Builder angle(double degrees) {
            angle = degrees;
            return this;
        }

        /**
         * 벽 너머의 대상도 발견합니다.
         *
         * @return 이 빌더
         */
        public Builder throughWalls() {
            walls = true;
            return this;
        }

        /**
         * 웅크린 대상을 발견하는 거리의 비율을 정합니다.
         *
         * @param ratio 비율; 기본값 0.5, 1이면 웅크려도 똑같이 발견
         * @return 이 빌더
         */
        public Builder sneak(double ratio) {
            sneak = ratio;
            return this;
        }

        /**
         * 대상이 보이지 않아도 계속 쫓는 시간을 정합니다. 지나면 마지막으로 본 곳을 찾아봅니다.
         *
         * @param time 시간; 기본값 4초
         * @return 이 빌더
         */
        public Builder remember(Duration time) {
            memory = time;
            return this;
        }

        /**
         * 노릴 대상을 정합니다. 기본값은 플레이어이며, 크리에이티브와 관전 모드는 언제나 빠집니다.
         *
         * @param filter 노릴 대상이면 {@code true}
         * @return 이 빌더
         */
        public Builder targets(Predicate<LivingEntity> filter) {
            targets = filter;
            return this;
        }

        // ---- 전투 ----
        /**
         * 발견한 대상을 쫓아가 공격합니다.
         *
         * @param speed 쫓는 빠르기; 1이 보통 걸음
         * @return 이 빌더
         */
        public Builder chase(double speed) {
            fights = true;
            chaseSpeed = speed;
            return this;
        }

        /**
         * 근접 공격의 피해와 간격을 정합니다.
         *
         * @param damage 피해
         * @param interval 간격
         * @return 이 빌더
         */
        public Builder attack(double damage, Duration interval) {
            return attack(reach, interval, (mind, target) -> {
                mind.mob().swingMainHand();
                SnowProvider.get().combat().strike(target, damage, mind.mob());
            });
        }

        /**
         * 공격 방법을 직접 정합니다.
         *
         * @param blocks 공격이 닿는 거리(몸과 몸 사이)
         * @param interval 간격
         * @param action 공격; {@code null}이면 바닐라의 근접 공격
         * @return 이 빌더
         */
        public Builder attack(double blocks, Duration interval, BiConsumer<Mind, LivingEntity> action) {
            fights = true;
            reach = blocks;
            every = interval;
            attack = action;
            return this;
        }

        /**
         * 대상이 이보다 가까우면 물러납니다. 멀리서 공격하는 몹에 씁니다.
         *
         * @param blocks 거리
         * @return 이 빌더
         */
        public Builder keepDistance(double blocks) {
            keep = blocks;
            return this;
        }

        /**
         * 맞으면 되받아칠지 정합니다.
         *
         * @param value 되받아치면 {@code true}; 기본값은 싸우는 몹이면 {@code true}
         * @return 이 빌더
         */
        public Builder retaliate(boolean value) {
            retaliate = value;
            return this;
        }

        /**
         * 대상을 발견하거나 맞았을 때 이 거리 안의 같은 몹도 함께 공격하게 합니다.
         *
         * @param blocks 거리
         * @return 이 빌더
         */
        public Builder help(double blocks) {
            help = blocks;
            return this;
        }

        // ---- 도망과 돌아가기 ----
        /**
         * 체력이 적으면 도망칩니다.
         *
         * @param percent 체력(%); 100이면 다치지 않아도 피함
         * @param speed 빠르기
         * @return 이 빌더
         */
        public Builder flee(double percent, double speed) {
            fleeBelow = percent;
            fleeSpeed = speed;
            return this;
        }

        /**
         * 이 거리 안에 위협이 있을 때만 도망치게 합니다.
         *
         * @param blocks 거리; 기본값 16
         * @return 이 빌더
         */
        public Builder fleeRange(double blocks) {
            fleeRange = blocks;
            return this;
        }

        /**
         * 처음 자리에서 이보다 멀어지면 추격을 포기하고 돌아갑니다.
         *
         * @param blocks 거리
         * @return 이 빌더
         */
        public Builder leash(double blocks) {
            leash = blocks;
            return this;
        }

        /**
         * 포기하고 돌아가면 체력을 모두 채웁니다. 멀리 끌고 가서 잡는 것을 막습니다.
         *
         * @return 이 빌더
         */
        public Builder healOnReturn() {
            healOnReturn = true;
            return this;
        }

        // ---- 따라다니기 ----
        /**
         * 엔티티를 따라다닙니다.
         *
         * @param entity 따라다닐 엔티티
         * @param near 이 거리까지 다가가면 멈춤
         * @param far 이보다 멀어지면 순간이동
         * @return 이 빌더
         */
        public Builder follow(Entity entity, double near, double far) {
            follow = new Follow(() -> entity.isValid() ? entity : null, near, far, 1.2);
            return this;
        }

        /**
         * 이 엔티티와 싸우는 상대를 공격합니다.
         *
         * @param owner 지킬 엔티티
         * @return 이 빌더
         */
        public Builder guarding(LivingEntity owner) {
            range = Math.max(range, 16);
            return targets(entity -> entity != owner && (entity.equals(io.github.lumpq.snowlib.combat.Combat.lastAttacker(owner)) || owner.equals(io.github.lumpq.snowlib.combat.Combat.lastAttacker(entity)))).sneak(1);
        }

        // ---- 확장 ----
        /**
         * 직접 만든 행동을 더합니다.
         *
         * @param value 행동
         * @return 이 빌더
         */
        public Builder behavior(Behavior value) {
            behaviors.add(value);
            return this;
        }

        /**
         * 상태가 시작될 때 할 일을 더합니다.
         *
         * @param state 상태 이름; 예: {@code chase}
         * @param action 할 일
         * @return 이 빌더
         */
        public Builder onEnter(String state, Consumer<Mind> action) {
            enter.computeIfAbsent(state, key -> new ArrayList<>()).add(action);
            return this;
        }

        /**
         * 규칙을 완성합니다. 여러 몹에 함께 쓸 수 있습니다.
         *
         * @return 규칙
         * @throws IllegalArgumentException 값이 서로 맞지 않는 경우
         */
        public MobBrain build() {
            if (range < 0 || angle <= 0 || reach < 0 || radius < 0 || leash < 0 || help < 0) throw new IllegalArgumentException("거리와 각도는 0보다 커야 합니다.");
            if (fights && every.toMillis() < 50) throw new IllegalArgumentException("공격 간격은 0.05초 이상이어야 합니다.");
            if (keep > reach) throw new IllegalArgumentException("물러나는 거리(" + keep + ")가 공격 거리(" + reach + ")보다 멀면 공격할 수 없습니다.");
            if (leash > 0 && radius > leash) throw new IllegalArgumentException("순찰 거리(" + radius + ")가 돌아가는 거리(" + leash + ")보다 멉니다.");
            Map<String, List<Consumer<Mind>>> copy = new LinkedHashMap<>();
            enter.forEach((state, actions) -> copy.put(state, List.copyOf(actions)));
            return new MobBrain(new Sense(range, angle, walls, sneak, memory, targets), fights ? new Fight(chaseSpeed, reach, every, keep, attack) : null,
                    radius > 0 || !route.isEmpty() ? new Roam(radius, route, walkSpeed, pause) : null, fleeBelow > 0 ? new Flee(fleeBelow, fleeRange, fleeSpeed) : null,
                    follow, leash, help, retaliate != null ? retaliate : fights, healOnReturn, List.copyOf(behaviors), Map.copyOf(copy));
        }

        /**
         * 규칙을 완성해 몹에 넣습니다.
         *
         * @param plugin 소유 플러그인
         * @param mob 몹
         * @return 몹의 생각
         */
        public Mind apply(Plugin plugin, Mob mob) { return build().apply(plugin, mob); }
    }

    /**
     * 노릴 수 있는 상태인지 확인합니다.
     *
     * @param entity 엔티티
     * @return 살아 있고, 플레이어라면 서바이벌이나 모험 모드면 {@code true}
     */
    public static boolean vulnerable(LivingEntity entity) {
        return !entity.isDead() && !entity.isInvulnerable() && !(entity instanceof Player player && (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR));
    }

    /**
     * 이름으로 노릴 대상을 정합니다. yml의 {@code targets}와 같습니다.
     *
     * @param names {@code players}, {@code monsters}, {@code animals}, {@code all}이나 {@code villager} 같은 엔티티 종류
     * @return 하나라도 맞으면 참인 조건
     */
    public static Predicate<LivingEntity> targets(String... names) {
        Predicate<LivingEntity> result = entity -> false;
        for (String name : names) {
            String key = name.toLowerCase(java.util.Locale.ROOT).replace("minecraft:", "");
            result = result.or(switch (key) {
                case "players", "player" -> Player.class::isInstance;
                case "monsters" -> Monster.class::isInstance;
                case "animals" -> Animals.class::isInstance;
                case "all" -> entity -> true;
                default -> {
                    org.bukkit.NamespacedKey type = org.bukkit.NamespacedKey.fromString(key);
                    if (type == null || org.bukkit.Registry.ENTITY_TYPE.get(type) == null) throw new IllegalArgumentException("알 수 없는 대상 '" + name + "'. players, monsters, animals, all이나 엔티티 종류를 적으세요.");
                    yield entity -> entity.getType().getKey().equals(type);
                }
            });
        }
        return result;
    }
}
