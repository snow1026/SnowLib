package io.github.lumpq.snowlib.core.ai;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.ai.Mind;
import io.github.lumpq.snowlib.ai.MobBrain;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.system.Ability;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.DoubleSupplier;

/** 몹 yml의 brain을 규칙으로 바꿈 */
public final class BrainLoader {
    private static final Set<String> KEYS = Set.of("preset", "patrol", "route", "walk", "rest", "detect", "angle", "walls", "sneak", "remember", "targets", "chase", "attack",
            "keep-distance", "flee", "leash", "heal-on-return", "help", "retaliate", "states");
    private static final Set<String> ATTACK = Set.of("damage", "reach", "every", "arrow", "cast", "run");
    private static final Set<String> FLEE = Set.of("below", "speed", "range");

    private BrainLoader() {}

    /** brain이 없으면 null */
    public static MobBrain parse(ConfigurationSection mob) {
        if (!mob.contains("brain")) return null;
        if (mob.get("brain") instanceof MobBrain coded) return coded;
        ConfigurationSection s = mob.getConfigurationSection("brain");
        if (s == null) return preset(mob.getString("brain", "")).build();
        Yaml.known(s, "brain", KEYS);
        MobBrain.Builder brain = s.contains("preset") ? preset(s.getString("preset", "")) : MobBrain.builder();
        if (s.contains("patrol")) brain.patrol(number(s, "patrol", 0));
        if (s.contains("route")) brain.route(route(s));
        if (s.contains("walk") || s.contains("rest")) brain.walk(number(s, "walk", 0.8), time(s, "rest", 60));
        if (s.contains("detect")) brain.detect(number(s, "detect", 0));
        if (s.contains("angle")) brain.angle(number(s, "angle", 360));
        if (s.getBoolean("walls")) brain.throughWalls();
        if (s.contains("sneak")) brain.sneak(Yaml.percent(s, "sneak", 50) / 100);
        if (s.contains("remember")) brain.remember(time(s, "remember", 80));
        if (s.contains("targets")) brain.targets(MobBrain.targets(Yaml.lines(s, "targets").toArray(String[]::new)));
        if (s.contains("chase")) brain.chase(number(s, "chase", 1.2));
        if (s.contains("attack")) attack(brain, s);
        if (s.contains("keep-distance")) brain.keepDistance(number(s, "keep-distance", 0));
        ConfigurationSection flee = s.getConfigurationSection("flee");
        if (flee != null) {
            Yaml.known(flee, "flee", FLEE);
            brain.flee(Yaml.percent(flee, "below", 30), number(flee, "speed", 1.4));
            if (flee.contains("range")) brain.fleeRange(number(flee, "range", 16));
        } else if (s.contains("flee")) brain.flee(Yaml.percent(s, "flee", 30), 1.4);
        if (s.contains("leash")) brain.leash(number(s, "leash", 0));
        if (s.getBoolean("heal-on-return")) brain.healOnReturn();
        if (s.contains("help")) brain.help(number(s, "help", 0));
        if (s.contains("retaliate")) brain.retaliate(s.getBoolean("retaliate"));
        ConfigurationSection states = s.getConfigurationSection("states");
        if (states != null) {
            Yaml.known(states, "states", Set.of("idle", "patrol", "chase", "search", "flee", "return", "follow"));
            for (String state : states.getKeys(false)) {
                List<String> lines = Yaml.lines(states, state);
                brain.onEnter(state, mind -> run(mind, mind.target(), lines));
            }
        }
        return brain.build();
    }

    private static MobBrain.Builder preset(String text) {
        String[] part = text.trim().split("\\s+");
        double value;
        try {
            value = part.length > 1 ? Double.parseDouble(part[1]) : 8;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("brain의 거리는 숫자여야 합니다: " + part[1]);
        }
        return switch (part[0]) {
            case "guard" -> MobBrain.guard(value);
            case "coward" -> MobBrain.coward(value);
            default -> throw new IllegalArgumentException("brain에는 'guard 거리', 'coward 거리'나 하위 설정을 적으세요: " + text);
        };
    }

    private static void attack(MobBrain.Builder brain, ConfigurationSection s) {
        ConfigurationSection attack = s.getConfigurationSection("attack");
        if (attack == null) {
            brain.attack(number(s, "attack", 1), Duration.ofSeconds(1));
            return;
        }
        fight(brain, attack, null);
    }

    /** @param power 공격할 때마다 계산할 피해; null이면 yml의 숫자를 그대로 씀 */
    public static void fight(MobBrain.Builder brain, ConfigurationSection attack, DoubleSupplier power) {
        Yaml.known(attack, "attack", ATTACK);
        boolean arrow = attack.contains("arrow");
        String cast = attack.getString("cast");
        List<String> run = Yaml.lines(attack, "run");
        double fixed = power == null ? number(attack, "damage", 3) : 0;
        DoubleSupplier damage = power != null ? power : attack.contains("damage") || arrow ? () -> fixed : null;
        boolean special = arrow || cast != null || !run.isEmpty();
        BiConsumer<Mind, LivingEntity> action = null;
        double speed = number(attack, "arrow", 1.6);
        if (arrow) action = (mind, target) -> MobBrain.arrow(damage.getAsDouble(), speed).accept(mind, target);
        else if (damage != null) {
            action = (mind, target) -> {
                mind.mob().swingMainHand();
                SnowImpl.get().adapter().strike(target, damage.getAsDouble(), mind.mob());
            };
        }
        if (cast != null) action = join(action, (mind, target) -> Ability.fromId(cast).cast(mind.mob(), target, CustomMob.levelOf(mind.mob())));
        if (!run.isEmpty()) action = join(action, (mind, target) -> run(mind, target, run));
        brain.attack(number(attack, "reach", special ? 10 : 0.8), time(attack, "every", 20), action);
    }

    private static BiConsumer<Mind, LivingEntity> join(BiConsumer<Mind, LivingEntity> first, BiConsumer<Mind, LivingEntity> second) { return first == null ? second : first.andThen(second); }

    private static void run(Mind mind, LivingEntity target, List<String> lines) {
        SnowRegistry.actions().run(lines, new ActionContext(target instanceof Player player ? player : null, mind.plugin(), null, mind.mob()));
    }

    /** 월드는 몹이 있는 곳을 따름 */
    private static List<Location> route(ConfigurationSection s) {
        List<Location> result = new ArrayList<>();
        for (Object entry : s.getList("route", List.of())) {
            if (!(entry instanceof List<?> point) || point.size() != 3 || !point.stream().allMatch(Number.class::isInstance)) throw new IllegalArgumentException("route는 [[x, y, z], [x, y, z]] 형식이어야 합니다.");
            result.add(new Location(null, ((Number) point.get(0)).doubleValue(), ((Number) point.get(1)).doubleValue(), ((Number) point.get(2)).doubleValue()));
        }
        if (result.size() < 2) throw new IllegalArgumentException("route에 두 곳 이상 적으세요.");
        return result;
    }

    private static double number(ConfigurationSection s, String key, double def) {
        Object value = s.get(key);
        if (value == null) return def;
        if (value instanceof Number number && number.doubleValue() >= 0) return number.doubleValue();
        throw new IllegalArgumentException(key + "은(는) 0 이상의 숫자여야 합니다: " + value);
    }

    private static Duration time(ConfigurationSection s, String key, int def) { return Duration.ofMillis(Yaml.ticks(s, key, def) * 50L); }
}
