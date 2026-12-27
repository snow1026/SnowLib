package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.EffectContext;
import io.github.lumpq.snowlib.system.Formula;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** 효과를 실행할 때의 상황 */
record Cast(LivingEntity caster, LivingEntity target, Location location, Plugin owner, Map<String, Double> values) implements EffectContext {
    Cast {
        Objects.requireNonNull(location);
    }

    static Cast of(LivingEntity caster, LivingEntity target, Plugin owner, Map<String, Double> values) {
        return new Cast(caster, target, (target != null ? target : caster).getLocation(), owner, values);
    }

    @Override
    public Location location() { return location.clone(); }

    @Override
    public double number(Formula formula) { return formula.eval(caster != null ? caster : target, target, values); }

    @Override
    public EffectContext at(LivingEntity entity) { return new Cast(caster, entity, entity.getLocation(), owner, values); }

    @Override
    public EffectContext at(Location place) { return new Cast(caster, null, place.clone(), owner, values); }

    @Override
    public EffectContext with(String name, double value) {
        Map<String, Double> next = new HashMap<>(values);
        next.put(name, value);
        return new Cast(caster, target, location, owner, Map.copyOf(next));
    }

    @Override
    public void later(long ticks, Runnable task) {
        SnowScheduler scheduler = SnowScheduler.of(Systems.get().plugin());
        LivingEntity anchor = caster != null ? caster : target;
        if (anchor == null) scheduler.region(location).runLater(Math.max(1, ticks), task);
        else scheduler.entity(anchor).runLater(Math.max(1, ticks), () -> {
            if (anchor.isValid()) task.run();
        });
    }
}
