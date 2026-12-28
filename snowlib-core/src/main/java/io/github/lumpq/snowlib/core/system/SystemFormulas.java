package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.system.Pet;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.core.action.Variables;
import io.github.lumpq.snowlib.system.Ability;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.system.Gauge;
import io.github.lumpq.snowlib.system.Group;
import io.github.lumpq.snowlib.system.Profile;
import io.github.lumpq.snowlib.system.Stat;
import io.github.lumpq.snowlib.system.Status;
import io.github.lumpq.snowlib.system.Track;
import org.bukkit.entity.Player;

import java.time.Duration;

import static io.github.lumpq.snowlib.core.system.Systems.snow;

/** 수식의 기본 변수 */
final class SystemFormulas {
    private SystemFormulas() {}

    static void register(Systems systems) {
        systems.variable(null, "health", (entity, name) -> entity.getHealth());
        systems.variable(null, "max_health", (entity, name) -> Targeting.maxHealth(entity));
        systems.variable(null, "missing_health", (entity, name) -> Targeting.maxHealth(entity) - entity.getHealth());
        systems.variable(null, "health_ratio", (entity, name) -> Combat.healthRatio(entity));
        systems.variable(null, "shield", (entity, name) -> Combat.shield(entity));
        systems.variable(null, "combo", (entity, name) -> Combat.combo(entity, Duration.ofSeconds(3)));
        systems.variable(null, "fighting", (entity, name) -> Combat.inFight(entity, Duration.ofSeconds(10)) ? 1 : 0);
        // controlled는 아무거나, controlled.stun은 기절
        systems.variable(null, "controlled", (entity, name) -> {
            for (Control control : Control.values()) if ((name.isEmpty() || control.name().equalsIgnoreCase(name)) && Combat.controlled(entity, control)) return 1;
            return 0;
        });
        systems.variable(null, "x", (entity, name) -> entity.getLocation().getX());
        systems.variable(null, "y", (entity, name) -> entity.getLocation().getY());
        systems.variable(null, "z", (entity, name) -> entity.getLocation().getZ());
        systems.variable(null, "exp_level", (entity, name) -> entity instanceof Player player ? player.getLevel() : 0);
        systems.variable(null, "mob_level", (entity, name) -> CustomMob.levelOf(entity));
        systems.variable(null, "level", (entity, name) -> CustomMob.levelOf(entity)); // 기술과 트랙에서는 그 레벨이 먼저 쓰임
        systems.variable(null, "time", (entity, name) -> entity.getWorld().getTime());
        systems.variable(null, "is_player", (entity, name) -> entity instanceof Player ? 1 : 0);
        systems.variable(null, "sneaking", (entity, name) -> entity instanceof Player player && player.isSneaking() ? 1 : 0);
        systems.variable(null, "on_fire", (entity, name) -> entity.getFireTicks() > 0 ? 1 : 0);
        systems.variable(null, "stat", (entity, name) -> systems.entry(Stat.class, name).value(entity));
        systems.variable(null, "gauge", (entity, name) -> name.endsWith(".max") ? systems.entry(Gauge.class, name.substring(0, name.length() - 4)).max(entity) : systems.entry(Gauge.class, name).value(entity));
        systems.variable(null, "status", (entity, name) -> systems.entry(Status.class, name).stacks(entity));
        systems.variable(null, "ability", (entity, name) -> systems.entry(Ability.class, name).level(entity));
        systems.variable(null, "track", (entity, name) -> entity instanceof Player player ? systems.entry(Track.class, name).level(player) : 0);
        systems.variable(null, "balance", (entity, name) -> entity instanceof Player player ? systems.entry(Currency.class, name).balance(player) : 0);
        systems.variable(null, "profile", (entity, name) -> entity instanceof Player player && systems.entry(Profile.class, name).selected(player) ? 1 : 0);
        systems.variable(null, "pet", (entity, name) -> entity instanceof Player player ? systems.entry(Pet.class, name).entity(player) != null ? systems.entry(Pet.class, name).level(player) : 0 : 0); // 데리고 있을 때만
        systems.variable(null, "enchant", (entity, name) -> systems.enchants().worn(entity, name));
        systems.variable(null, "var", (entity, name) -> entity instanceof Player player ? Variables.number(player, name) : 0);
        systems.variable(null, "attribute", (entity, name) -> snow().lookup().attribute(name).map(entity::getAttribute).map(instance -> instance.getValue()).orElse(0.0));
        // group.party는 인원, group.party.level은 그룹에 저장한 숫자
        systems.variable(null, "group", (entity, name) -> {
            if (!(entity instanceof Player player)) return 0;
            int dot = name.indexOf('.');
            Group group = systems.groups().of(dot < 0 ? name : name.substring(0, dot), player);
            return group == null ? 0 : dot < 0 ? group.members().size() : Groups.number(group, name.substring(dot + 1));
        });
    }
}
