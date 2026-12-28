package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.system.Stat;
import io.github.lumpq.snowlib.system.StatModifier;
import io.github.lumpq.snowlib.system.StatModifier.Operation;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EquipmentSlotGroup;

import java.util.*;

/** 능력치를 계산하고 바닐라 속성에 반영함 */
final class Stats {
    private static final String PREFIX = "stat/";

    record Definition(String name, Formula base, double min, double max, int decimals, String suffix, String attribute, Formula attributeValue, AttributeModifier.Operation operation) {}

    private final Systems systems;
    private final ThreadLocal<Set<String>> visiting = ThreadLocal.withInitial(HashSet::new);
    final Store<Definition> store = new Store<>((name, section) -> parse(section));

    Stats(Systems systems) {
        this.systems = systems;
        systems.bind(Stat.class, "stats", store, Handle::new);
        systems.giver((body, collector) -> body.state.modifiers.values().forEach(saved -> {
            if (saved.until > 0 && saved.until <= SnowTime.now()) return;
            collector.source = saved.source;
            collector.stat(saved.stat, Operation.valueOf(saved.operation), saved.value);
        }));
    }

    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        String attribute = s.getString("attribute");
        if (attribute != null && Systems.snow().lookup().attribute(attribute).isEmpty()) throw new IllegalArgumentException("알 수 없는 속성: " + attribute);
        String mode = s.getString("attribute-operation", "add").toLowerCase(Locale.ROOT);
        return new Definition(s.getString("name"), settings.number("base", "0"), s.getDouble("min", 0), s.getDouble("max", Double.MAX_VALUE), s.getInt("decimals"), s.getString("suffix", ""),
                attribute, settings.number("attribute-value", "value"), switch (mode) {
                    case "add" -> AttributeModifier.Operation.ADD_NUMBER;
                    case "percent" -> AttributeModifier.Operation.ADD_SCALAR;
                    case "multiply" -> AttributeModifier.Operation.MULTIPLY_SCALAR_1;
                    default -> throw new IllegalArgumentException("attribute-operation은 add, percent, multiply 중에서 고르세요: " + mode);
                });
    }

    double value(LivingEntity entity, String id) {
        Definition stat = Systems.need(store, id);
        if (!visiting.get().add(id)) { // 능력치가 서로를 가리킴
            return 0;
        }
        try {
            double add = 0;
            double percent = 0;
            double multiply = 1;
            for (StatModifier modifier : modifiers(entity, id)) {
                switch (modifier.operation()) {
                    case ADD -> add += modifier.value();
                    case PERCENT -> percent += modifier.value();
                    case MULTIPLY -> multiply *= modifier.value();
                }
            }
            double value = (stat.base().eval(entity) + add) * (1 + percent / 100) * multiply;
            return Math.max(stat.min(), Math.min(stat.max(), value));
        } finally {
            visiting.get().remove(id);
        }
    }

    List<StatModifier> modifiers(LivingEntity entity, String id) { return systems.collect(systems.body(entity)).stats().getOrDefault(id, List.of()); }

    // ---- 바닐라 속성 ----
    /** 정의에서 사라진 능력치가 남긴 속성을 지움 */
    void join(Systems.Body body) {
        for (String name : Systems.snow().lookup().attributeKeys()) {
            AttributeInstance instance = Systems.snow().lookup().attribute(name).map(body.entity::getAttribute).orElse(null);
            if (instance == null) continue;
            for (AttributeModifier modifier : List.copyOf(instance.getModifiers())) if (ours(modifier) && find(modifier.getKey()) == null) instance.removeModifier(modifier);
        }
        sync(body);
    }

    private static boolean ours(AttributeModifier modifier) { return modifier.getKey().getNamespace().equals("snowlib") && modifier.getKey().getKey().startsWith(PREFIX); }

    private Definition find(NamespacedKey key) { return store.get(key.getKey().substring(PREFIX.length()).replaceFirst("/", ":")); }

    void sync(Systems.Body body) {
        store.forEach((id, stat) -> {
            if (stat.attribute() == null) return;
            Attribute attribute = Systems.snow().lookup().attribute(stat.attribute()).orElse(null);
            AttributeInstance instance = attribute == null ? null : body.entity.getAttribute(attribute);
            if (instance == null) return;
            double value = stat.attributeValue().eval(body.entity, Map.of("value", value(body.entity, id)));
            NamespacedKey key = Objects.requireNonNull(NamespacedKey.fromString("snowlib:" + PREFIX + id.replace(':', '/')));
            AttributeModifier old = instance.getModifiers().stream().filter(modifier -> modifier.getKey().equals(key)).findFirst().orElse(null);
            if (old != null && Math.abs(old.getAmount() - value) < 1e-6 && old.getOperation() == stat.operation() || old == null && Math.abs(value) < 1e-9) return;
            if (old != null) instance.removeModifier(old);
            if (Math.abs(value) >= 1e-9) instance.addModifier(new AttributeModifier(key, value, stat.operation(), EquipmentSlotGroup.ANY));
        });
    }

    /** 속성에 반영할 능력치를 가진 몹은 계속 갱신함 */
    boolean needed(Systems.Body body) { return !body.collected.stats().isEmpty() || !body.collected.abilities().isEmpty(); }

    // ---- API ----
    private final class Handle extends BaseEntry implements Stat {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public double value(LivingEntity entity) { return Stats.this.value(entity, id()); }

        @Override
        public List<StatModifier> modifiers(LivingEntity entity) { return List.copyOf(Stats.this.modifiers(entity, id())); }

        @Override
        public void add(LivingEntity entity, StatModifier modifier) {
            EntityState.SavedModifier saved = new EntityState.SavedModifier();
            saved.stat = id();
            saved.source = modifier.source();
            saved.operation = modifier.operation().name();
            saved.value = modifier.value();
            saved.until = modifier.duration() == null ? 0 : SnowTime.now() + modifier.duration().toMillis();
            saved.temporary = !modifier.saved();
            systems.state(entity).modifiers.put(id() + " " + modifier.source(), saved);
            systems.refresh(entity);
        }

        @Override
        public void remove(LivingEntity entity, String source) {
            if (systems.state(entity).modifiers.remove(id() + " " + source) != null) systems.refresh(entity);
        }

        @Override
        public String format(double value) {
            Definition stat = Systems.need(store, id());
            return number(value, stat.decimals()) + stat.suffix();
        }
    }

    static String number(double value, int decimals) { return decimals <= 0 ? String.valueOf(Math.round(value)) : String.format(Locale.ROOT, "%." + decimals + "f", value); }
}
