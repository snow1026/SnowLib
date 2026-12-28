package io.github.lumpq.snowlib.combat;

import io.github.lumpq.snowlib.content.Npc;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 주변의 생물을 조건으로 고릅니다. 모양, 편, 순서, 인원을 차례로 이어 적습니다.
 *
 * <pre>{@code
 * Find.from(player).cone(5, 90).enemies().visible().nearest().limit(3)
 *         .forEach(enemy -> Combat.damage(player, enemy, 8));
 *
 * LivingEntity target = Find.from(player).looking(20).enemies().first();
 * List<LivingEntity> hurt = Find.around(altar, 10).players().where(p -> Combat.healthRatio(p) < 0.5).list();
 * }</pre>
 *
 * <p>죽은 엔티티, 갑옷 거치대, 라이브러리의 NPC, 관전자는 고르지 않습니다. 기준 엔티티는 고르지 않으며, 포함하려면 {@link #includeSelf()}를 부르세요.
 */
public final class Find {
    private final LivingEntity self;
    private final Location center;
    private double reach = 5;
    private Predicate<LivingEntity> shape;
    private Predicate<LivingEntity> filter = entity -> true;
    private Comparator<LivingEntity> order;
    private boolean random;
    private boolean withSelf;
    private int limit = Integer.MAX_VALUE;

    private Find(LivingEntity self, Location center) {
        this.self = self;
        this.center = center;
    }

    /**
     * 엔티티를 기준으로 찾습니다. 모양을 정하지 않으면 반지름 5입니다.
     *
     * @param entity 기준 엔티티
     * @return 새 검색
     */
    public static Find from(LivingEntity entity) { return new Find(entity, entity.getLocation()); }

    /**
     * 위치를 중심으로 찾습니다.
     *
     * @param center 중심
     * @param radius 반지름
     * @return 새 검색
     */
    public static Find around(Location center, double radius) { return new Find(null, center.clone()).radius(radius); }

    // ---- 모양 ----
    /**
     * 중심에서 반지름 안을 찾습니다.
     *
     * @param radius 반지름
     * @return 이 검색
     */
    public Find radius(double radius) { return shape(radius, entity -> distance(entity) <= radius); }

    /**
     * 안쪽은 비우고 고리 안을 찾습니다.
     *
     * @param inner 안쪽 반지름
     * @param outer 바깥 반지름
     * @return 이 검색
     */
    public Find ring(double inner, double outer) { return shape(outer, entity -> distance(entity) <= outer && distance(entity) >= inner); }

    /**
     * 보는 방향의 부채꼴 안을 찾습니다. 위아래 시선은 무시합니다.
     *
     * @param range 거리
     * @param degrees 전체 각도
     * @return 이 검색
     */
    public Find cone(double range, double degrees) {
        Vector look = flat(center.getDirection());
        return shape(range, entity -> {
            if (distance(entity) > range) return false;
            Vector to = flat(entity.getLocation().toVector().subtract(center.toVector()));
            return to.lengthSquared() < 0.5 || to.angle(look) <= Math.toRadians(degrees / 2);
        });
    }

    /**
     * 보는 방향의 직선 위를 찾습니다. 위아래 시선을 따릅니다.
     *
     * @param range 거리
     * @param width 굵기
     * @return 이 검색
     */
    public Find line(double range, double width) {
        Location eye = eye();
        return shape(range + 2, entity -> range > 0 && (entity.getBoundingBox().expand(width / 2).contains(eye.toVector())
                || entity.getBoundingBox().expand(width / 2).rayTrace(eye.toVector(), eye.getDirection(), range) != null));
    }

    /**
     * 바라보고 있는 것만 찾습니다. 벽에 가려진 것은 고르지 않습니다.
     *
     * @param range 거리
     * @return 이 검색
     */
    public Find looking(double range) {
        Location eye = eye();
        RayTraceResult wall = world().rayTraceBlocks(eye, eye.getDirection(), Math.max(0.1, range), FluidCollisionMode.NEVER, true);
        return line(wall == null ? range : wall.getHitPosition().distance(eye.toVector()), 0.6).nearest().limit(1);
    }

    /**
     * 가로세로와 높이가 다른 상자 안을 찾습니다.
     *
     * @param width 중심에서 옆으로의 거리
     * @param height 중심에서 위아래로의 거리
     * @return 이 검색
     */
    public Find box(double width, double height) {
        return shape(Math.max(width, height) * 1.5, entity -> entity.getBoundingBox().overlaps(new org.bukkit.util.BoundingBox(center.getX() - width, center.getY() - height, center.getZ() - width,
                center.getX() + width, center.getY() + height, center.getZ() + width)));
    }

    private Find shape(double range, Predicate<LivingEntity> value) {
        reach = range;
        shape = value;
        return this;
    }

    private Location eye() { return self != null ? self.getEyeLocation() : center; }

    private World world() { return Objects.requireNonNull(center.getWorld()); }

    private static Vector flat(Vector vector) {
        vector.setY(0);
        return vector.lengthSquared() < 1e-6 ? new Vector(0, 0, 0.001) : vector;
    }

    /** 중심에서 몸의 가장자리까지의 거리. 키가 크면 몸통에서 잼 */
    private double distance(LivingEntity entity) {
        Location at = entity.getLocation();
        double dy = Math.max(0, Math.max(at.getY() - center.getY(), center.getY() - at.getY() - entity.getHeight()));
        double dx = at.getX() - center.getX();
        double dz = at.getZ() - center.getZ();
        double side = Math.max(0, Math.sqrt(dx * dx + dz * dz) - entity.getWidth() / 2);
        return Math.sqrt(side * side + dy * dy);
    }

    // ---- 조건 ----
    /**
     * 적만 고릅니다. 기준 엔티티가 없으면 모두 적으로 봅니다.
     *
     * @return 이 검색
     */
    public Find enemies() { return where(entity -> self == null || Combat.enemies(self, entity)); }

    /**
     * 같은 편만 고릅니다. 플레이어라면 적이 아닌 플레이어와 소환수, 몹이라면 다른 몹입니다.
     *
     * @return 이 검색
     */
    public Find allies() { return where(entity -> self != null && !Combat.enemies(self, entity)); }

    /**
     * 플레이어만 고릅니다.
     *
     * @return 이 검색
     */
    public Find players() { return where(entity -> entity instanceof Player); }

    /**
     * 플레이어가 아닌 생물만 고릅니다.
     *
     * @return 이 검색
     */
    public Find mobs() { return where(entity -> !(entity instanceof Player)); }

    /**
     * 조건을 더합니다. 여러 번 부르면 모두 맞아야 합니다.
     *
     * @param condition 고를 조건
     * @return 이 검색
     */
    public Find where(Predicate<LivingEntity> condition) {
        filter = filter.and(condition);
        return this;
    }

    /**
     * 정한 엔티티는 고르지 않습니다.
     *
     * @param entities 뺄 엔티티
     * @return 이 검색
     */
    public Find except(Entity... entities) { return where(entity -> !List.of(entities).contains(entity)); }

    /**
     * 기준 엔티티도 고를 수 있게 합니다.
     *
     * @return 이 검색
     */
    public Find includeSelf() {
        withSelf = true;
        return this;
    }

    /**
     * 벽에 가려지지 않은 것만 고릅니다.
     *
     * @return 이 검색
     */
    public Find visible() {
        return where(entity -> {
            if (self != null) return entity == self || self.hasLineOfSight(entity);
            Vector to = entity.getEyeLocation().toVector().subtract(center.toVector());
            return to.lengthSquared() < 1e-6 || world().rayTraceBlocks(center, to, to.length(), FluidCollisionMode.NEVER, true) == null;
        });
    }

    // ---- 순서와 인원 ----
    /**
     * 가까운 순서로 놓습니다.
     *
     * @return 이 검색
     */
    public Find nearest() { return sort(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(center))); }

    /**
     * 먼 순서로 놓습니다.
     *
     * @return 이 검색
     */
    public Find farthest() { return sort(Comparator.comparingDouble(entity -> -entity.getLocation().distanceSquared(center))); }

    /**
     * 체력의 비율이 낮은 순서로 놓습니다.
     *
     * @return 이 검색
     */
    public Find weakest() { return sort(Comparator.comparingDouble(Combat::healthRatio)); }

    /**
     * 직접 순서를 정합니다.
     *
     * @param comparator 순서
     * @return 이 검색
     */
    public Find sort(Comparator<LivingEntity> comparator) {
        order = comparator;
        random = false;
        return this;
    }

    /**
     * 무작위 순서로 놓습니다.
     *
     * @return 이 검색
     */
    public Find random() {
        random = true;
        return this;
    }

    /**
     * 고를 최대 인원을 정합니다.
     *
     * @param count 최대 인원
     * @return 이 검색
     */
    public Find limit(int count) {
        limit = count;
        return this;
    }

    // ---- 결과 ----
    /**
     * 지금 맞는 생물을 모두 찾습니다.
     *
     * @return 바꿀 수 있는 새 목록
     */
    public List<LivingEntity> list() {
        if (shape == null) radius(reach);
        List<LivingEntity> found = new ArrayList<>();
        for (Entity entity : world().getNearbyEntities(center, reach + 1, reach + 1, reach + 1)) {
            if (entity instanceof LivingEntity living && (living != self || withSelf) && selectable(living) && shape.test(living) && filter.test(living)) found.add(living);
        }
        if (random) Collections.shuffle(found);
        else if (order != null) found.sort(order);
        return found.size() <= limit ? found : new ArrayList<>(found.subList(0, Math.max(0, limit)));
    }

    /**
     * 고를 수 있는 생물인지 확인합니다.
     *
     * @param entity 엔티티
     * @return 살아 있고 갑옷 거치대, NPC, 관전자가 아니면 {@code true}
     */
    public static boolean selectable(LivingEntity entity) {
        return entity.isValid() && !entity.isDead() && !(entity instanceof ArmorStand) && !(entity instanceof Player player && player.getGameMode() == GameMode.SPECTATOR) && Npc.of(entity) == null;
    }

    /**
     * 첫 번째를 찾습니다.
     *
     * @return 찾은 생물; 없으면 {@code null}
     */
    public LivingEntity first() {
        List<LivingEntity> found = list();
        return found.isEmpty() ? null : found.getFirst();
    }

    /**
     * 찾은 생물마다 실행합니다.
     *
     * @param action 할 일
     */
    public void forEach(Consumer<LivingEntity> action) { list().forEach(action); }

    /**
     * 찾은 수를 셉니다.
     *
     * @return 찾은 수
     */
    public int count() { return list().size(); }

    /**
     * 가까운 다음 대상으로 차례로 옮겨 갑니다. 연쇄 번개에 씁니다.
     *
     * @param first 처음 대상
     * @param jumps 옮겨 갈 횟수
     * @param spread 다음 대상까지의 최대 거리
     * @param allowed 옮겨 갈 수 있는 대상
     * @return 처음 대상부터 맞은 순서
     */
    public static List<LivingEntity> chain(LivingEntity first, int jumps, double spread, Predicate<LivingEntity> allowed) {
        List<LivingEntity> hit = new ArrayList<>(List.of(first));
        for (int i = 0; i < jumps; i++) {
            LivingEntity next = from(hit.getLast()).radius(spread).where(entity -> !hit.contains(entity) && allowed.test(entity)).nearest().first();
            if (next == null) break;
            hit.add(next);
        }
        return hit;
    }

    /**
     * 바라보는 블록을 찾습니다.
     *
     * @param entity 보는 엔티티
     * @param range 거리
     * @return 블록; 없으면 {@code null}
     */
    public static Block block(LivingEntity entity, double range) {
        RayTraceResult hit = entity.getWorld().rayTraceBlocks(entity.getEyeLocation(), entity.getEyeLocation().getDirection(), range, FluidCollisionMode.NEVER, true);
        return hit == null ? null : hit.getHitBlock();
    }

    /**
     * 바라보는 바닥을 찾습니다. 허공을 보면 그 아래의 바닥입니다. 원하는 곳에 쓰는 기술에 씁니다.
     *
     * @param entity 보는 엔티티
     * @param range 거리
     * @return 바닥의 위치
     */
    public static Location ground(LivingEntity entity, double range) {
        Location eye = entity.getEyeLocation();
        World world = entity.getWorld();
        RayTraceResult hit = world.rayTraceBlocks(eye, eye.getDirection(), Math.max(0.1, range), FluidCollisionMode.NEVER, true);
        Location at = hit != null ? hit.getHitPosition().toLocation(world) : eye.clone().add(eye.getDirection().multiply(range));
        // 벽의 옆면을 보면 벽 밖으로 조금 물러난 뒤 내려감
        if (hit != null && hit.getHitBlockFace() != null) at.add(hit.getHitBlockFace().getDirection().multiply(0.1));
        RayTraceResult floor = world.rayTraceBlocks(at, new Vector(0, -1, 0), 64, FluidCollisionMode.NEVER, true);
        Location result = floor != null ? floor.getHitPosition().toLocation(world) : at;
        result.setYaw(eye.getYaw());
        return result;
    }
}
