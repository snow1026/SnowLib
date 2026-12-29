package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.content.Npc;
import io.github.lumpq.snowlib.system.EffectContext;
import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.system.Settings;
import io.github.lumpq.snowlib.system.TargetType;
import io.github.lumpq.snowlib.system.Targeter;
import io.github.lumpq.snowlib.world.Sight;
import org.bukkit.GameMode;
import io.github.lumpq.snowlib.hook.Protection;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.Predicate;

/** 효과의 대상을 고름 */
final class Targeting {
    static final NamespacedKey OWNER = Objects.requireNonNull(NamespacedKey.fromString("snowlib:owner"));

    enum Filter { ENEMIES, ALLIES, PLAYERS, MOBS, ALL }

    enum Sort { NONE, NEAREST, FARTHEST, LOWEST_HEALTH, RANDOM }

    /** 모든 종류에 함께 적을 수 있는 설정 */
    record Options(Filter filter, Sort sort, Formula limit, boolean throughWalls) {
        static Options of(Settings s, Filter filter, Sort sort, String limit, boolean walls) {
            return new Options(choose(s.text("filter", null), Filter.class, filter), choose(s.text("sort", null), Sort.class, sort), s.number("limit", limit), s.flag("through-walls", walls));
        }
    }

    private final Systems systems;
    final Extensions<TargetType> types = new Extensions<>("대상");

    Targeting(Systems systems) {
        this.systems = systems;
        builtin("self", s -> ctx -> ctx.caster() == null ? List.of() : List.of(ctx.at(ctx.caster())));
        builtin("current", s -> List::of);
        builtin("looking", s -> {
            Options options = Options.of(s, Filter.ENEMIES, Sort.NONE, "1", false);
            Formula range = s.number("range", "16");
            return ctx -> {
                LivingEntity found = looking(ctx.caster(), ctx.number(range), entity -> accepts(options.filter(), ctx.caster(), entity));
                return found == null ? List.of() : List.of(ctx.at(found));
            };
        });
        builtin("cursor", s -> {
            Formula range = s.number("range", "16");
            return ctx -> ctx.caster() == null ? List.of(ctx) : List.of(ctx.at(cursor(ctx.caster(), ctx.number(range))));
        });
        builtin("location", s -> ctx -> List.of(ctx.at(ctx.location())));
        builtin("radius", s -> {
            Options options = Options.of(s, Filter.ENEMIES, Sort.NONE, "0", true);
            Formula radius = s.number("radius", "5");
            return ctx -> choose(ctx, options, near(ctx.location(), ctx.number(radius)));
        });
        builtin("ring", s -> {
            Options options = Options.of(s, Filter.ENEMIES, Sort.NONE, "0", true);
            Formula radius = s.number("radius", "5");
            Formula inner = s.number("inner", "2");
            return ctx -> {
                List<LivingEntity> found = near(ctx.location(), ctx.number(radius));
                found.removeAll(near(ctx.location(), ctx.number(inner)));
                return choose(ctx, options, found);
            };
        });
        builtin("attacker", s -> ctx -> { // 시전자를 마지막으로 때린 엔티티
            LivingEntity found = ctx.caster() == null ? null : Combat.lastAttacker(ctx.caster());
            return found == null || !found.getWorld().equals(ctx.caster().getWorld()) ? List.of() : List.of(ctx.at(found));
        });
        builtin("area", s -> {
            Options options = Options.of(s, Filter.ENEMIES, Sort.NONE, "0", true);
            Formula range = s.number("range", "16");
            Formula radius = s.number("radius", "4");
            return ctx -> {
                EffectContext center = ctx.caster() == null ? ctx : ctx.at(cursor(ctx.caster(), ctx.number(range)));
                return choose(center, options, near(center.location(), ctx.number(radius)));
            };
        });
        builtin("cone", s -> {
            Options options = Options.of(s, Filter.ENEMIES, Sort.NONE, "0", false);
            Formula range = s.number("range", "5");
            Formula angle = s.number("angle", "90");
            return ctx -> {
                if (ctx.caster() == null) return List.of();
                Vector look = flat(ctx.caster().getLocation().getDirection());
                double half = Math.toRadians(ctx.number(angle) / 2);
                List<LivingEntity> found = near(ctx.caster().getLocation(), ctx.number(range));
                found.removeIf(entity -> {
                    Vector to = flat(entity.getLocation().toVector().subtract(ctx.caster().getLocation().toVector()));
                    return to.lengthSquared() > 0.5 && to.angle(look) > half;
                });
                return choose(ctx, options, found);
            };
        });
        builtin("line", s -> {
            Options options = Options.of(s, Filter.ENEMIES, Sort.NEAREST, "0", false);
            Formula range = s.number("range", "10");
            Formula width = s.number("width", "1");
            return ctx -> {
                if (ctx.caster() == null) return List.of();
                Location eye = ctx.caster().getEyeLocation();
                double length = ctx.number(range);
                double half = ctx.number(width) / 2;
                List<LivingEntity> found = near(eye, length);
                found.removeIf(entity -> entity.getBoundingBox().expand(half).rayTrace(eye.toVector(), eye.getDirection(), length) == null);
                return choose(ctx, options, found);
            };
        });
        builtin("nearest", s -> {
            Options options = Options.of(s, Filter.ENEMIES, Sort.NEAREST, "1", true);
            Formula range = s.number("range", "16");
            return ctx -> choose(ctx, options, near(ctx.location(), ctx.number(range)));
        });
        builtin("chain", s -> {
            Filter filter = choose(s.text("filter", null), Filter.class, Filter.ENEMIES);
            Formula range = s.number("range", "16");
            Formula jumps = s.number("jumps", "3");
            Formula spread = s.number("spread", "6");
            return ctx -> {
                LivingEntity next = ctx.target() != null && ctx.target() != ctx.caster() ? ctx.target()
                        : looking(ctx.caster(), ctx.number(range), entity -> accepts(filter, ctx.caster(), entity));
                Set<LivingEntity> hit = new LinkedHashSet<>();
                for (int left = (int) ctx.number(jumps); next != null && hit.add(next) && left > 0; left--) {
                    LivingEntity from = next;
                    next = near(from.getLocation(), ctx.number(spread)).stream().filter(entity -> !hit.contains(entity) && accepts(filter, ctx.caster(), entity))
                            .min(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(from.getLocation()))).orElse(null);
                }
                return hit.stream().map(ctx::at).toList();
            };
        });
        builtin("group", s -> {
            String group = s.required("group");
            Formula range = s.number("range", "32");
            return ctx -> {
                if (!(ctx.caster() instanceof Player player)) return List.of();
                double max = ctx.number(range);
                List<EffectContext> result = new ArrayList<>();
                for (Player member : systems.groups().company(group, player)) {
                    if (member.getWorld().equals(player.getWorld()) && member.getLocation().distance(player.getLocation()) <= max) result.add(ctx.at(member));
                }
                return result;
            };
        });
    }

    private void builtin(String name, TargetType type) { types.put(null, name, type); }

    /** {type: cone, range: 5}나 이름만 적은 글, 코드로 만든 Targeter */
    Targeter compile(Object raw) {
        if (raw instanceof Targeter targeter) return targeter;
        if (raw instanceof String name) return create(name, Systems.section(Map.of()));
        ConfigurationSection section = Systems.section(raw);
        if (section == null) throw new IllegalArgumentException("target은 {type: radius, radius: 5} 형식이어야 합니다: " + raw);
        return create(section.getString("type", "radius"), section);
    }

    Targeter create(String name, ConfigurationSection section) {
        try {
            return types.need(name).create(new SettingsImpl(systems, section));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("target '" + name + "': " + e.getMessage());
        }
    }

    static <E extends Enum<E>> E choose(String text, Class<E> type, E def) {
        if (text == null) return def;
        for (E value : type.getEnumConstants()) if (value.name().equalsIgnoreCase(text.replace('-', '_'))) return value;
        throw new IllegalArgumentException("'" + text + "' 대신 " + String.join(", ", Arrays.stream(type.getEnumConstants())
                .map(value -> value.name().toLowerCase(Locale.ROOT).replace('_', '-')).toList()) + " 중에서 고르세요.");
    }

    // ---- 고르기 ----
    private List<EffectContext> choose(EffectContext ctx, Options options, List<LivingEntity> found) {
        LivingEntity caster = ctx.caster();
        found.removeIf(entity -> !accepts(options.filter(), caster, entity) || !options.throughWalls() && caster != null && entity != caster && !Sight.clear(caster, entity));
        Location center = ctx.location();
        switch (options.sort()) {
            case NEAREST -> found.sort(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(center)));
            case FARTHEST -> found.sort(Comparator.comparingDouble(entity -> -entity.getLocation().distanceSquared(center)));
            case LOWEST_HEALTH -> found.sort(Comparator.comparingDouble(LivingEntity::getHealth));
            case RANDOM -> Collections.shuffle(found);
            default -> {}
        }
        int limit = (int) ctx.number(options.limit());
        return (limit > 0 ? found.stream().limit(limit) : found.stream()).map(ctx::at).toList();
    }

    /** 고를 수 있는 생물. 바뀔 수 있는 목록 */
    static List<LivingEntity> near(Location center, double radius) {
        List<LivingEntity> result = new ArrayList<>();
        for (Entity entity : Objects.requireNonNull(center.getWorld()).getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living) || !selectable(living)) continue;
            double reach = radius + living.getWidth() / 2;
            Location at = living.getLocation();
            double dy = Math.max(0, Math.max(at.getY() - center.getY(), center.getY() - at.getY() - living.getHeight())); // 키가 큰 몹은 몸통까지의 높이로 잼
            if (Math.pow(at.getX() - center.getX(), 2) + dy * dy + Math.pow(at.getZ() - center.getZ(), 2) <= reach * reach) result.add(living);
        }
        return result;
    }

    static boolean selectable(LivingEntity entity) {
        return entity.isValid() && !entity.isDead() && !(entity instanceof ArmorStand) && Npc.of(entity) == null && !(entity instanceof Player player && player.getGameMode() == GameMode.SPECTATOR);
    }

    boolean accepts(Filter filter, LivingEntity caster, LivingEntity entity) {
        return switch (filter) {
            case ALL -> true;
            case PLAYERS -> entity instanceof Player;
            case MOBS -> !(entity instanceof Player);
            case ENEMIES -> enemies(caster, entity);
            case ALLIES -> caster != null && !enemies(caster, entity) && (entity == caster || (entity instanceof Player) == (caster instanceof Player) || leader(entity) != null);
        };
    }

    boolean enemies(LivingEntity caster, LivingEntity entity) {
        if (caster == null) return true;
        if (caster == entity) return false;
        UUID first = leader(caster);
        UUID second = leader(entity);
        if (first != null && first.equals(second)) return false;
        if (first == null) return second != null; // 몹의 적은 플레이어와 플레이어가 소환한 몹
        if (second == null) return true;
        if (!caster.getWorld().getPVP() || systems.groups().allied(first, second)) return false;
        // 기절이나 밀치기처럼 피해가 없는 효과도 pvp를 막은 땅에서는 걸리지 않게 함
        Player attacker = caster instanceof Player player ? player : Bukkit.getPlayer(first);
        Player victim = entity instanceof Player player ? player : Bukkit.getPlayer(second);
        return attacker == null || victim == null || Protection.canAttack(attacker, victim);
    }

    /** 플레이어 자신이나, 길들이거나 소환한 플레이어. 야생 몹이면 null */
    static UUID leader(LivingEntity entity) {
        if (entity instanceof Player) return entity.getUniqueId();
        if (entity instanceof Tameable pet && pet.getOwner() != null) return pet.getOwner().getUniqueId();
        String owner = entity.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING);
        return owner == null ? null : UUID.fromString(owner);
    }

    static LivingEntity looking(LivingEntity caster, double range, Predicate<LivingEntity> filter) {
        if (caster == null) return null;
        if (caster instanceof Mob mob && mob.getTarget() != null) {
            LivingEntity target = mob.getTarget();
            return target.getWorld().equals(caster.getWorld()) && target.getLocation().distance(caster.getLocation()) <= range ? target : null;
        }
        Location eye = caster.getEyeLocation();
        World world = caster.getWorld();
        RayTraceResult wall = Sight.ray(eye, eye.getDirection(), range);
        double reach = wall == null ? range : wall.getHitPosition().distance(eye.toVector());
        RayTraceResult hit = reach < 0.1 ? null : Sight.entity(eye, eye.getDirection(), reach, 0.4,
                entity -> entity != caster && entity instanceof LivingEntity living && selectable(living) && filter.test(living));
        return hit == null ? null : (LivingEntity) hit.getHitEntity();
    }

    static Location cursor(LivingEntity caster, double range) {
        if (caster instanceof Mob mob && mob.getTarget() != null) return mob.getTarget().getLocation();
        Location eye = caster.getEyeLocation();
        RayTraceResult hit = Sight.ray(eye, eye.getDirection(), Math.max(0.1, range));
        Location at = hit != null ? hit.getHitPosition().toLocation(caster.getWorld()) : eye.clone().add(eye.getDirection().multiply(range));
        if (hit == null) { // 허공이면 아래의 바닥
            RayTraceResult ground = Sight.ray(at, new Vector(0, -1, 0), range);
            if (ground != null) at = ground.getHitPosition().toLocation(caster.getWorld());
        }
        at.setYaw(eye.getYaw());
        return at;
    }

    static Vector flat(Vector vector) {
        Vector result = vector.clone().setY(0);
        return result.lengthSquared() < 1e-6 ? new Vector(0, 0, 0.001) : result;
    }

    static double maxHealth(LivingEntity entity) {
        AttributeInstance max = Systems.snow().lookup().attribute("max_health").map(entity::getAttribute).orElse(null);
        return max == null ? 20 : max.getValue();
    }
}
