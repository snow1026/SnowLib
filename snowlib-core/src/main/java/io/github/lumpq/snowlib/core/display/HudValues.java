package io.github.lumpq.snowlib.core.display;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.pack.engine.HudPainter;
import io.github.lumpq.snowlib.system.Ability;
import io.github.lumpq.snowlib.system.Gauge;
import io.github.lumpq.snowlib.system.Status;
import io.github.lumpq.snowlib.system.Track;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectTypeCategory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

/** HUD 요소에 적은 value, when, text를 플레이어의 값으로 바꿈 */
final class HudValues implements HudPainter.Values {
    private final Player player;
    private final ActionContext context;
    private final Map<String, Double> peaks = new HashMap<>(); // 남은 시간은 처음 값을 최댓값으로 봄

    HudValues(Player player, Plugin plugin) {
        this.player = player;
        this.context = new ActionContext(player, plugin, null);
    }

    @Override
    public boolean test(String condition) { return Conditions.test(condition, context); }

    @Override
    public String text(String template) { return SnowText.of(template).build(player); }

    @Override
    public double[] value(String value, String max) {
        double[] result = known(value.trim());
        if (result == null) {
            String text = resolve(value);
            int slash = text.indexOf('/');
            result = slash > 0 ? new double[] {number(text.substring(0, slash)), number(text.substring(slash + 1))}
                    : text.endsWith("%") ? new double[] {number(text.substring(0, text.length() - 1)), 100} : new double[] {number(text), 1};
        }
        if (max != null) result[1] = number(resolve(max));
        return result;
    }

    /** 자주 쓰는 값의 짧은 이름 */
    private double[] known(String value) {
        int space = value.indexOf(' ');
        String name = space < 0 ? "" : value.substring(space + 1).trim();
        return switch (space < 0 ? value : value.substring(0, space)) {
            case "health" -> new double[] {player.getHealth(), attribute(player, "max_health", 20)};
            case "absorption" -> new double[] {player.getAbsorptionAmount(), attribute(player, "max_health", 20)};
            case "shield" -> new double[] {io.github.lumpq.snowlib.combat.Combat.shield(player), attribute(player, "max_health", 20)};
            case "food" -> new double[] {player.getFoodLevel(), 20};
            case "saturation" -> new double[] {player.getSaturation(), 20};
            case "armor" -> new double[] {attribute(player, "armor", 0), 20};
            case "air" -> new double[] {Math.max(0, player.getRemainingAir()), player.getMaximumAir()};
            case "experience" -> new double[] {player.getExp(), 1};
            case "attack" -> new double[] {player.getAttackCooldown(), 1};
            case "mount" -> player.getVehicle() instanceof LivingEntity mount ? new double[] {mount.getHealth(), attribute(mount, "max_health", 20)} : new double[] {0, 0};
            case "gauge" -> name.isEmpty() ? null : new double[] {Gauge.fromId(name).value(player), Gauge.fromId(name).max(player)};
            case "track" -> name.isEmpty() ? null : new double[] {Track.fromId(name).xp(player), Track.fromId(name).required(player)};
            case "cooldown" -> name.isEmpty() ? null : left(value, Ability.fromId(name).cooldown(player));
            case "status" -> name.isEmpty() ? null : left(value, Status.fromId(name).remaining(player));
            default -> null;
        };
    }

    private double[] left(String key, Duration remaining) {
        double seconds = remaining == null ? 0 : remaining.toMillis() / 1000.0;
        if (seconds <= 0) {
            peaks.remove(key);
            return new double[] {0, 1};
        }
        return new double[] {seconds, peaks.merge(key, seconds, Math::max)};
    }

    private String resolve(String text) { return SnowImpl.get().placeholders().resolvePlain(text, player).trim(); }

    /** 숫자나 stat.power * 2 같은 수식. 읽을 수 없으면 0 */
    private double number(String text) {
        String clean = text.trim();
        try {
            return Double.parseDouble(clean.replace(",", ""));
        } catch (NumberFormatException e) {
            try {
                OptionalDouble formula = SnowImpl.get().systems().numeric(clean, context);
                return formula.orElse(0);
            } catch (RuntimeException ignored) {
                return 0;
            }
        }
    }

    @Override
    public List<HudPainter.Active> effects(boolean potions, boolean statuses) {
        List<HudPainter.Active> result = new ArrayList<>();
        if (statuses) result.addAll(SnowImpl.get().systems().shownStatuses(player));
        if (potions) {
            for (PotionEffect effect : player.getActivePotionEffects()) {
                PotionEffectTypeCategory category = effect.getType().getCategory();
                result.add(new HudPainter.Active(List.of(effect.getType().getKey().getKey()), category == PotionEffectTypeCategory.BENEFICIAL ? 0 : category == PotionEffectTypeCategory.HARMFUL ? 1 : 2,
                        effect.getAmplifier() + 1, effect.isInfinite() ? Double.POSITIVE_INFINITY : effect.getDuration() / 20.0));
            }
        }
        return result;
    }

    private static double attribute(LivingEntity entity, String name, double def) {
        AttributeInstance found = SnowImpl.get().lookup().attribute(name).map(entity::getAttribute).orElse(null);
        return found == null ? def : found.getValue();
    }
}
