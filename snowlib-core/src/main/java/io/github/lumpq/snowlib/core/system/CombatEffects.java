package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.combat.Modifier;
import io.github.lumpq.snowlib.combat.Telegraph;
import io.github.lumpq.snowlib.fx.Brush;
import io.github.lumpq.snowlib.fx.Motion;
import io.github.lumpq.snowlib.fx.Screen;
import io.github.lumpq.snowlib.system.Effect;
import io.github.lumpq.snowlib.system.EffectContext;
import io.github.lumpq.snowlib.system.EffectType;
import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.system.Settings;
import io.github.lumpq.snowlib.world.Blocks;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.function.BiConsumer;

/** combat과 fx 패키지의 기능을 yml 효과로도 쓸 수 있게 함 */
final class CombatEffects {
    private CombatEffects() {}

    /** 대상이 있을 때만 실행하는 효과 */
    private static Effect target(BiConsumer<EffectContext, LivingEntity> action) {
        return ctx -> {
            if (ctx.target() != null) action.accept(ctx, ctx.target());
        };
    }

    private static Duration seconds(EffectContext ctx, Formula formula) { return Duration.ofMillis((long) (Math.clamp(ctx.number(formula), 0, 1e9) * 1000)); }

    private static Formula duration(Settings s, String def) { return ((SettingsImpl) s).seconds("duration", def); }

    static void register(Systems systems, EffectTypes effects) {
        BiConsumer<String, EffectType> builtin = effects::builtin;
        // ---- 상태 ----
        builtin.accept("control", s -> {
            Control control = Targeting.choose(s.required("control"), Control.class, null);
            Formula time = duration(s, "1");
            return target((ctx, target) -> Combat.control(target, control, seconds(ctx, time), ctx.caster()));
        });
        builtin.accept("release", s -> {
            Control control = s.text("control", "all").equals("all") ? null : Targeting.choose(s.text("control", null), Control.class, null);
            return target((ctx, target) -> Systems.snow().combat().release(target, control));
        });
        builtin.accept("shield", s -> {
            Formula amount = s.number("amount", "5");
            Formula time = duration(s, "5");
            String key = s.text("source", "effect");
            return target((ctx, target) -> Combat.shield(target, key, ctx.number(amount), seconds(ctx, time)));
        });
        builtin.accept("modify", s -> {
            Modifier modifier = Targeting.choose(s.required("modifier"), Modifier.class, null);
            Formula percent = s.number("percent", "10");
            Formula time = duration(s, "5");
            String key = s.text("source", "effect");
            return target((ctx, target) -> Combat.modify(target, modifier, key, ctx.number(percent), seconds(ctx, time)));
        });
        builtin.accept("protect", s -> {
            Formula time = duration(s, "1");
            return target((ctx, target) -> Combat.protect(target, seconds(ctx, time)));
        });
        builtin.accept("taunt", s -> {
            Formula time = duration(s, "3");
            return target((ctx, target) -> {
                if (target instanceof Mob mob && ctx.caster() != null && ctx.caster() != target) Combat.threat(mob).taunt(ctx.caster(), seconds(ctx, time));
            });
        });
        // ---- 피해 ----
        builtin.accept("true-damage", s -> {
            Formula amount = s.number("amount", "1");
            return target((ctx, target) -> Combat.trueDamage(ctx.caster(), target, ctx.number(amount)));
        });
        builtin.accept("execute", s -> {
            Formula percent = s.number("percent", "10");
            return target((ctx, target) -> Combat.execute(ctx.caster(), target, ctx.number(percent)));
        });
        // ---- 이동 ----
        builtin.accept("pull", s -> {
            Formula strength = s.number("strength", "1");
            boolean center = s.flag("to-center", false); // 시전자 대신 효과의 위치로
            return target((ctx, target) -> Motion.pull(target, center || ctx.caster() == null || ctx.caster() == target ? ctx.location() : ctx.caster().getLocation(), ctx.number(strength)));
        });
        builtin.accept("lift", s -> {
            Formula height = s.number("height", "2");
            return target((ctx, target) -> Motion.lift(target, ctx.number(height)));
        });
        builtin.accept("leap", s -> { // 시전자가 효과의 위치로 뜀
            Formula height = s.number("height", "2");
            return ctx -> {
                if (ctx.caster() != null && ctx.caster().getWorld().equals(ctx.location().getWorld())) Motion.leap(ctx.caster(), ctx.location(), ctx.number(height));
            };
        });
        // ---- 범위 ----
        builtin.accept("beam", s -> {
            Formula range = s.number("range", "12");
            Formula width = s.number("width", "0.6");
            EffectTypes.Drawing drawing = s.has("particle") ? EffectTypes.drawing(s) : null;
            Effect hit = s.effects("effects");
            Effect end = s.effects("end");
            return ctx -> {
                if (ctx.caster() == null) return;
                Location from = ctx.caster().getEyeLocation().subtract(0, 0.3, 0);
                Location to = Combat.beam(ctx.caster(), ctx.number(range), ctx.number(width), null, enemy -> hit.apply(ctx.at(enemy)));
                if (drawing != null) for (Location point : io.github.lumpq.snowlib.fx.Curve.line(from, to).points(Math.clamp((int) (from.distance(to) * 3) + 2, 2, 400))) drawing.draw(ctx, point);
                end.apply(ctx.at(to));
            };
        });
        builtin.accept("telegraph", s -> telegraph(systems, s));
        // ---- 연출 ----
        builtin.accept("shake", s -> {
            Formula time = duration(s, "0.4");
            return target((ctx, target) -> {
                if (target instanceof Player player) Screen.shake(systems.plugin(), player, seconds(ctx, time));
            });
        });
        builtin.accept("vignette", s -> {
            Formula strength = s.number("strength", "0.8");
            Formula time = duration(s, "1");
            return target((ctx, target) -> {
                if (target instanceof Player player) Screen.vignette(systems.plugin(), player, ctx.number(strength), seconds(ctx, time));
            });
        });
        builtin.accept("block", s -> { // 잠시 놓았다가 되돌림
            BlockData data;
            try {
                data = org.bukkit.Bukkit.createBlockData(s.required("block"));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("알 수 없는 블록: " + s.required("block"));
            }
            Formula radius = s.number("radius", "0");
            Formula time = duration(s, "3");
            return ctx -> {
                Block center = ctx.location().getBlock();
                double reach = Math.clamp(ctx.number(radius), 0, 8);
                int side = (int) reach;
                for (int x = -side; x <= side; x++) {
                    for (int y = -side; y <= side; y++) {
                        for (int z = -side; z <= side; z++) {
                            Block block = center.getRelative(x, y, z);
                            // 상자를 덮거나 플레이어가 끼지 않게 빈 곳에만 놓음
                            if (x * x + y * y + z * z <= reach * reach && block.getType().isAir() && block.getWorld().getNearbyEntities(org.bukkit.util.BoundingBox.of(block), entity -> entity instanceof LivingEntity).isEmpty()) Blocks.temporary(systems.plugin(), block, data, seconds(ctx, time));
                        }
                    }
                }
            };
        });
    }

    private static Effect telegraph(Systems systems, Settings s) {
        String shape = s.text("shape", "circle");
        if (!java.util.Set.of("circle", "ring", "cone", "line").contains(shape)) throw new IllegalArgumentException("shape에는 circle, ring, cone, line만 쓸 수 있습니다: " + shape);
        Formula radius = s.number("radius", "3");
        Formula inner = s.number("inner", "1.5");
        Formula range = s.number("range", "6");
        Formula angle = s.number("angle", "90");
        Formula width = s.number("width", "2");
        Formula wait = ((SettingsImpl) s).seconds("warning", "1.5");
        Targeting.Filter filter = Targeting.choose(s.text("filter", null), Targeting.Filter.class, Targeting.Filter.ENEMIES);
        Brush edge = Brush.dust(s.text("color", "#ff3030"), 1.1);
        Brush fill = Brush.dust(s.text("fill-color", "#ff9040"), 0.9);
        Effect hit = s.effects("effects");
        Effect end = s.effects("end");
        return ctx -> {
            Location at = ctx.location();
            if (ctx.caster() != null && (shape.equals("cone") || shape.equals("line"))) {
                at = ctx.caster().getLocation();
                if (ctx.target() != null && ctx.target() != ctx.caster()) at.setDirection(ctx.target().getLocation().toVector().subtract(at.toVector()));
            }
            Telegraph telegraph = switch (shape) {
                case "ring" -> Telegraph.ring(at, ctx.number(inner), ctx.number(radius));
                case "cone" -> Telegraph.cone(at, ctx.number(range), ctx.number(angle));
                case "line" -> Telegraph.line(at, ctx.number(range), ctx.number(width));
                default -> Telegraph.circle(at, ctx.number(radius));
            };
            telegraph.delay(seconds(ctx, wait)).brush(edge, fill).targets(entity -> systems.targeting().accepts(filter, ctx.caster(), entity))
                    .onHit(entity -> hit.apply(ctx.at(entity))).onEnd(place -> end.apply(ctx.at(place))).start(systems.plugin());
        };
    }
}
