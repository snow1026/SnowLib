package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.system.Effect;
import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.system.Gauge;
import io.github.lumpq.snowlib.system.GaugeChangeEvent;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;

/** 쓰고 차오르는 값 */
final class Gauges implements Listener {
    record Definition(String name, Formula max, Formula start, Formula regen, int delay, boolean reset, Effect empty, Effect full) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));

    Gauges(Systems systems) {
        this.systems = systems;
        systems.bind(Gauge.class, "gauges", store, Handle::new);
    }

    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        return new Definition(s.getString("name"), settings.number("max", "100"), s.contains("start") ? settings.number("start", "0") : null, settings.number("regen", "0"),
                Yaml.ticks(s, "regen-delay", 0), s.getBoolean("reset-on-death"), settings.effects("on-empty"), settings.effects("on-full"));
    }

    double max(LivingEntity entity, String id) { return Math.max(0, Systems.need(store, id).max().eval(entity)); }

    double value(LivingEntity entity, String id) {
        Double saved = systems.state(entity).gauges.get(id);
        double max = max(entity, id);
        return Math.min(max, saved != null ? saved : start(entity, id, max));
    }

    private double start(LivingEntity entity, String id, double max) {
        Formula start = Systems.need(store, id).start();
        return start == null ? max : Math.clamp(start.eval(entity), 0, max);
    }

    /** @param natural 저절로 바뀌는 것이면 이벤트를 부르지 않음 */
    private boolean change(LivingEntity entity, String id, double next, boolean natural) {
        Definition gauge = Systems.need(store, id);
        double max = max(entity, id);
        double from = value(entity, id);
        double to = Math.clamp(next, 0, max);
        if (from == to) return true;
        if (!natural) {
            GaugeChangeEvent event = Systems.call(new GaugeChangeEvent(entity, new Handle(id), from, to));
            if (event.isCancelled()) return false;
            to = Math.clamp(event.getTo(), 0, max);
            if (to < from) systems.body(entity).gaugeDelay.put(id, SnowTime.now() + gauge.delay() * 50L);
        }
        systems.state(entity).gauges.put(id, to);
        Effect effect = to <= 0 && from > 0 ? gauge.empty() : to >= max && from < max ? gauge.full() : EffectTypes.NOTHING;
        Plugin owner = store.owner(id);
        if (effect != EffectTypes.NOTHING && owner != null) effect.apply(Cast.of(entity, entity, owner, Map.of()));
        return true;
    }

    /** 0.5초마다. 플레이어는 모든 게이지를, 몹은 써 본 것만 */
    void tick(Systems.Body body) {
        long now = SnowTime.now();
        store.forEach((id, gauge) -> {
            if (!(body.entity instanceof org.bukkit.entity.Player) && !body.state.gauges.containsKey(id) || body.entity.isDead()) return;
            double regen = gauge.regen().eval(body.entity) / 2;
            if (regen != 0 && (regen < 0 || body.gaugeDelay.getOrDefault(id, 0L) <= now)) change(body.entity, id, value(body.entity, id) + regen, true);
        });
    }

    boolean running(Systems.Body body) {
        for (Map.Entry<String, Double> gauge : body.state.gauges.entrySet()) {
            if (store.get(gauge.getKey()) != null && gauge.getValue() < max(body.entity, gauge.getKey())) return true;
        }
        return false;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        store.forEach((id, gauge) -> {
            if (gauge.reset()) systems.state(event.getPlayer()).gauges.remove(id);
        });
    }

    private final class Handle extends BaseEntry implements Gauge {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public double value(LivingEntity entity) { return Gauges.this.value(entity, id()); }

        @Override
        public double max(LivingEntity entity) { return Gauges.this.max(entity, id()); }

        @Override
        public void set(LivingEntity entity, double value) { change(entity, id(), value, false); }

        @Override
        public void add(LivingEntity entity, double amount) { change(entity, id(), value(entity) + amount, false); }

        @Override
        public boolean take(LivingEntity entity, double amount) { return amount <= 0 || value(entity) >= amount && change(entity, id(), value(entity) - amount, false); }
    }
}
