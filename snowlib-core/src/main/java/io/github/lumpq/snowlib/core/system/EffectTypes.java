package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Shot;
import io.github.lumpq.snowlib.command.GameArguments;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.display.ParticleShape;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.pack.PackSound;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.system.Currency;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/** 효과 설정을 실행할 수 있는 함수로 바꾸고, 기본 효과를 제공함 */
final class EffectTypes {
    static final Effect NOTHING = context -> {};

    private final Systems systems;
    final Extensions<EffectType> types = new Extensions<>("효과");

    EffectTypes(Systems systems) {
        this.systems = systems;
        combat();
        movement();
        looks();
        rewards();
        CombatEffects.register(systems, this);
    }

    void builtin(String name, EffectType type) { types.put(null, name, type); }

    // ---- 읽기 ----
    /** 목록의 이어진 글은 한 묶음의 액션으로 봐서 if·else·delay가 함께 동작하게 함 */
    Effect compile(Object raw, String where) {
        if (raw == null) return NOTHING;
        List<Effect> result = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (Object item : raw instanceof List<?> list ? list : List.of(raw)) {
            if (item instanceof String line) {
                lines.add(line);
                continue;
            }
            if (!lines.isEmpty()) {
                result.add(actions(List.copyOf(lines)));
                lines.clear();
            }
            if (item instanceof Effect effect) {
                result.add(effect);
                continue;
            }
            ConfigurationSection section = Systems.section(item);
            if (section == null) throw new IllegalArgumentException(where + "에는 액션이나 {type: damage, amount: 5} 형식의 효과를 적으세요: " + item);
            String type = section.getString("type");
            if (type == null) throw new IllegalArgumentException(where + "의 효과에 type을 적으세요: " + section.getValues(false));
            result.add(create(type, section));
        }
        if (!lines.isEmpty()) result.add(actions(List.copyOf(lines)));
        if (result.isEmpty()) return NOTHING;
        if (result.size() == 1) return result.getFirst();
        return context -> {
            for (Effect effect : result) effect.apply(context);
        };
    }

    Effect create(String name, ConfigurationSection section) {
        SettingsImpl s = new SettingsImpl(systems, section);
        try {
            return wrap(name, s, types.need(name).create(s));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("효과 '" + name + "': " + e.getMessage());
        }
    }

    /** 모든 효과에 함께 적을 수 있는 설정을 입힘 */
    private Effect wrap(String name, SettingsImpl s, Effect core) {
        Effect safe = context -> {
            Runnable run = () -> {
                try {
                    core.apply(context);
                } catch (IllegalArgumentException | IllegalStateException e) { // 없는 항목처럼 설정을 고치면 되는 문제
                    context.owner().getLogger().warning("효과 '" + name + "'을(를) 실행할 수 없습니다: " + e.getMessage());
                } catch (RuntimeException e) {
                    context.owner().getLogger().log(Level.SEVERE, "효과 '" + name + "' 실행 오류", e);
                }
            };
            if (context.target() == null) run.run();
            else SnowScheduler.of(systems.plugin()).runOwned(context.target(), run);
        };
        Targeter targeter = s.targets("target", null);
        Effect aimed = targeter == null ? safe : context -> targeter.find(context).forEach(safe::apply);
        String condition = s.text("if", null);
        Formula chance = s.has("chance") ? s.number("chance", "100") : null;
        Effect gated = condition == null && chance == null ? aimed : context -> {
            if (chance != null && ThreadLocalRandom.current().nextDouble(100) >= context.number(chance)) return;
            if (condition == null || Conditions.test(condition, action(context))) aimed.apply(context);
        };
        Effect repeated = gated;
        if (s.has("times")) {
            Formula times = s.number("times", "1");
            long every = Math.max(1, s.duration("every", Duration.ofMillis(500)).toMillis() / 50);
            repeated = context -> {
                int count = Math.min(1000, (int) context.number(times));
                for (int i = 0; i < count; i++) {
                    if (i == 0) gated.apply(context.with("index", 0));
                    else {
                        EffectContext next = context.with("index", i);
                        context.later(i * every, () -> gated.apply(next));
                    }
                }
            };
        }
        if (!s.has("delay")) return repeated;
        long delay = Math.max(1, s.duration("delay", Duration.ZERO).toMillis() / 50);
        Effect last = repeated;
        return context -> context.later(delay, () -> last.apply(context));
    }

    /** 플레이어는 시전자, 시전자가 몹이면 대상. self는 그 반대편의 몹 */
    static ActionContext action(EffectContext context) {
        Player player = context.caster() instanceof Player caster ? caster : context.target() instanceof Player target ? target : null;
        LivingEntity self = context.caster() instanceof Player ? context.target() == context.caster() ? null : context.target() : context.caster();
        return new ActionContext(player, context.owner(), null, self);
    }

    private static Effect actions(List<String> lines) {
        return context -> {
            ActionContext action = action(context);
            Runnable run = () -> SnowRegistry.actions().run(lines, action);
            if (action.player() == null) run.run();
            else SnowScheduler.of(Systems.get().plugin()).runOwned(action.player(), run);
        };
    }

    /** 보상을 받을 플레이어. 없으면 null */
    private static Player receiver(EffectContext context) {
        return context.target() instanceof Player target ? target : context.caster() instanceof Player caster ? caster : null;
    }

    // ---- 전투 ----
    private void combat() {
        builtin("damage", s -> {
            String element = s.text("element", null);
            Formula amount = s.number("amount", "1");
            boolean knockback = s.flag("knockback", true);
            List<String> tags = s.texts("tags");
            Formula vary = s.number("vary", "0");
            Formula critical = s.number("critical-chance", "0");
            Formula multiplier = s.number("critical-damage", "1.5");
            Formula behind = s.number("behind", "1"); // 뒤에서 맞혔을 때의 배수
            Formula lifesteal = s.number("lifesteal", "0");
            return ctx -> {
                if (ctx.target() == null) return;
                LivingEntity attacker = ctx.caster() == ctx.target() ? null : ctx.caster();
                Damage damage = Damage.of(ctx.number(amount)).type(element).attacker(attacker).knockback(knockback).tag("effect")
                        .vary(ctx.number(vary)).critical(ctx.number(critical), ctx.number(multiplier))
                        .bonus(attacker != null && Combat.behind(attacker, ctx.target()), ctx.number(behind)).lifesteal(ctx.number(lifesteal));
                tags.forEach(damage::tag);
                damage.values().putAll(ctx.values());
                damage.deal(ctx.target());
            };
        });
        builtin("heal", s -> {
            Formula amount = s.number("amount", "1");
            return ctx -> {
                double value = ctx.number(amount);
                if (ctx.target() == null || ctx.target().isDead()) return;
                if (value >= 0) Combat.heal(ctx.target(), value);
                else ctx.target().setHealth(Math.max(0, ctx.target().getHealth() + value)); // 음수면 체력을 직접 줄임
            };
        });
        builtin("gauge", s -> {
            Gauge gauge = systems.entry(Gauge.class, s.required("gauge"));
            Formula amount = s.number("amount", "1");
            return ctx -> {
                if (ctx.target() != null) gauge.add(ctx.target(), ctx.number(amount));
            };
        });
        builtin("status", s -> {
            Status status = systems.entry(Status.class, s.required("status"));
            Formula stacks = s.number("stacks", "1");
            Formula duration = s.has("duration") ? ((SettingsImpl) s).seconds("duration", "0") : null;
            return ctx -> {
                if (ctx.target() != null) status.apply(ctx.target(), ctx.caster(), duration == null ? null : Duration.ofMillis((long) (ctx.number(duration) * 1000)), (int) ctx.number(stacks));
            };
        });
        builtin("cure", s -> {
            String name = s.required("status");
            return ctx -> {
                if (ctx.target() == null) return;
                for (Status status : Status.of(ctx.target())) {
                    if (name.equals("all") || status.tags().contains(name) || status.id().equals(systems.entry(Status.class, name).id())) status.remove(ctx.target());
                }
            };
        });
        builtin("ignite", s -> {
            Formula duration = s.number("duration", "3");
            return ctx -> {
                if (ctx.target() != null) ctx.target().setFireTicks(Math.max(ctx.target().getFireTicks(), (int) (ctx.number(duration) * 20)));
            };
        });
        builtin("potion", s -> {
            NamespacedKey key = NamespacedKey.fromString(s.required("effect").toLowerCase(Locale.ROOT));
            PotionEffectType type = key == null ? null : PotionEffectType.getByKey(key);
            if (type == null) throw new IllegalArgumentException("알 수 없는 포션 효과: " + s.required("effect"));
            Formula duration = s.number("duration", "5");
            Formula level = s.number("level", "1");
            boolean particles = s.flag("particles", true);
            return ctx -> {
                if (ctx.target() != null) ctx.target().addPotionEffect(new PotionEffect(type, (int) (ctx.number(duration) * 20), Math.max(0, (int) ctx.number(level) - 1), false, particles));
            };
        });
        builtin("stat", s -> {
            Stat stat = systems.entry(Stat.class, s.required("stat"));
            Grants.Value value = Grants.value(systems, s.required("value"));
            Formula duration = s.has("duration") ? s.number("duration", "0") : null;
            String source = s.text("source", "effect:" + stat.id());
            return ctx -> {
                if (ctx.target() != null) stat.add(ctx.target(), new StatModifier(source, value.operation(), ctx.number(value.formula()),
                        duration == null ? null : Duration.ofMillis((long) (ctx.number(duration) * 1000)), false));
            };
        });
        builtin("explosion", s -> {
            Formula power = s.number("power", "2");
            boolean fire = s.flag("fire", false);
            boolean blocks = s.flag("break-blocks", false);
            return ctx -> world(ctx).createExplosion(ctx.location(), (float) ctx.number(power), fire, blocks, ctx.caster());
        });
        builtin("summon", this::summon);
        builtin("projectile", this::projectile);
        builtin("zone", this::zone);
        builtin("cast", s -> {
            String ability = s.required("ability");
            Formula level = s.number("level", "level");
            return ctx -> {
                if (ctx.caster() != null) systems.abilities().run(ability, ctx.caster(), ctx.target(), Math.max(1, (int) ctx.number(level)));
            };
        });
        builtin("cooldown", s -> {
            Ability ability = systems.entry(Ability.class, s.required("ability"));
            Formula seconds = s.number("seconds", "0"); // 음수면 줄임
            boolean reset = s.flag("reset", false);
            return ctx -> {
                if (ctx.caster() == null) return;
                long next = reset ? 0 : ability.cooldown(ctx.caster()).toMillis() + (long) (ctx.number(seconds) * 1000);
                ability.cooldown(ctx.caster(), Duration.ofMillis(Math.max(0, next)));
            };
        });
    }

    private Effect summon(Settings s) {
        String name = s.required("mob");
        Formula amount = s.number("amount", "1");
        Formula level = s.number("level", "0");
        Formula duration = s.number("duration", "0");
        boolean owned = s.flag("owned", true);
        double spread = Double.parseDouble(s.text("spread", "1.5"));
        return ctx -> {
            for (int i = Math.min(32, (int) ctx.number(amount)); i > 0; i--) {
                Location at = ctx.location().add(ThreadLocalRandom.current().nextDouble(-spread, spread + 1e-9), 0.1, ThreadLocalRandom.current().nextDouble(-spread, spread + 1e-9));
                if (!at.getBlock().isPassable()) at = ctx.location();
                LivingEntity mob = spawn(name, at, (int) ctx.number(level));
                if (owned && ctx.caster() != null) {
                    UUID leader = Targeting.leader(ctx.caster());
                    if (leader != null) mob.getPersistentDataContainer().set(Targeting.OWNER, PersistentDataType.STRING, leader.toString());
                }
                if (mob instanceof Mob hunter && ctx.target() != null && ctx.target() != ctx.caster() && !(ctx.target() instanceof Player p && !owned && p == ctx.caster())) hunter.setTarget(ctx.target());
                long life = (long) (ctx.number(duration) * 20);
                if (life > 0) SnowScheduler.of(systems.plugin()).entity(mob).runLater(life, () -> {
                    MobTexture.clear(mob);
                    mob.remove();
                });
            }
        };
    }

    /** 커스텀 몹이나 바닐라 몹 */
    static LivingEntity spawn(String name, Location at, int level) {
        CustomMob custom = CustomMob.fromId(name);
        if (CustomMob.all().contains(custom)) return custom.spawn(at, level);
        NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
        EntityType type = key == null ? null : Registry.ENTITY_TYPE.get(key);
        if (type == null || type.getEntityClass() == null || !LivingEntity.class.isAssignableFrom(type.getEntityClass())) throw new IllegalArgumentException("없는 몹: " + name);
        return (LivingEntity) Objects.requireNonNull(at.getWorld()).spawnEntity(at, type);
    }

    // ---- 투사체와 장판 ----
    private Effect projectile(Settings s) {
        Formula speed = s.number("speed", "20");
        Formula range = s.number("range", "20");
        Formula size = s.number("size", "0.6");
        Formula amount = s.number("amount", "1");
        Formula spread = s.number("spread", "15");
        Formula pierce = s.number("pierce", "0");
        double gravity = Double.parseDouble(s.text("gravity", "0"));
        double homing = Double.parseDouble(s.text("homing", "0"));
        Targeting.Filter filter = Targeting.choose(s.text("filter", null), Targeting.Filter.class, Targeting.Filter.ENEMIES);
        Effect hit = s.effects("hit");
        Effect end = s.effects("end"); // 벽에 닿거나 끝까지 갔을 때
        Drawing trail = s.has("particle") ? drawing(s) : null;
        String item = s.text("item", null);
        int bounce = s.has("bounce") ? Integer.parseInt(s.text("bounce", "0")) : 0;
        boolean ghost = s.flag("through-walls", false);
        ItemStack shown = item == null ? null : Systems.snow().content().item(item, 1, null).orElse(null);
        return ctx -> {
            if (ctx.caster() == null) return;
            Shot shot = Shot.from(ctx.caster()).speed(ctx.number(speed)).range(ctx.number(range)).size(ctx.number(size)).gravity(gravity).homing(homing)
                    .pierce((int) ctx.number(pierce)).bounce(bounce).spread((int) ctx.number(amount), ctx.number(spread))
                    .targets(entity -> entity != ctx.caster() && systems.targeting().accepts(filter, ctx.caster(), entity))
                    .onHit((flight, entity) -> hit.apply(ctx.at(entity)))
                    .onEnd(flight -> end.apply(ctx.at(flight.at())));
            if (ghost) shot.ghost();
            if (trail != null) shot.onTick(flight -> trail.draw(ctx, flight.at()));
            if (item != null) shot.item(shown != null ? shown : Systems.snow().content().item(item, 1, null).orElseThrow(() -> new IllegalArgumentException("없는 아이템: " + item)));
            shot.launch(systems.plugin());
        };
    }

    private Effect zone(Settings s) {
        Formula radius = s.number("radius", "3");
        Formula duration = s.number("duration", "5");
        long every = Math.max(1, s.duration("every", Duration.ofSeconds(1)).toMillis() / 50);
        boolean follow = s.flag("follow", false);
        Targeting.Filter filter = Targeting.choose(s.text("filter", null), Targeting.Filter.class, Targeting.Filter.ENEMIES);
        Effect effects = s.effects("effects");
        Effect end = s.effects("end");
        Drawing drawing = s.has("particle") ? drawing(s) : null;
        return ctx -> {
            Location center = ctx.location();
            double size = ctx.number(radius);
            long[] left = {(long) (ctx.number(duration) * 20)};
            Runnable[] pulse = {null};
            pulse[0] = () -> {
                if (follow && ctx.caster() != null && !ctx.caster().isValid()) return;
                Location at = follow && ctx.caster() != null ? ctx.caster().getLocation() : center;
                if (drawing != null) drawing.draw(ctx, at.clone().add(0, 0.15, 0));
                for (LivingEntity entity : Targeting.near(at, size)) if (systems.targeting().accepts(filter, ctx.caster(), entity)) effects.apply(ctx.at(entity));
                left[0] -= every;
                if (left[0] > 0) SnowScheduler.of(systems.plugin()).region(at).runLater(every, pulse[0]);
                else end.apply(ctx.at(at));
            };
            SnowScheduler.of(systems.plugin()).runOwned(center, pulse[0]);
        };
    }

    // ---- 이동 ----
    private void movement() {
        builtin("knockback", s -> {
            Formula strength = s.number("strength", "1");
            double up = Double.parseDouble(s.text("up", "0.35"));
            return ctx -> {
                if (ctx.target() == null) return;
                Location from = ctx.caster() != null && ctx.caster() != ctx.target() ? ctx.caster().getLocation() : ctx.location();
                Vector away = ctx.target().getLocation().toVector().subtract(from.toVector()).setY(0);
                if (away.lengthSquared() < 1e-4) away = new Vector(ThreadLocalRandom.current().nextDouble(-1, 1), 0, 0.5);
                ctx.target().setVelocity(away.normalize().multiply(ctx.number(strength)).setY(up));
            };
        });
        builtin("dash", s -> {
            Formula strength = s.number("strength", "1.2");
            boolean vertical = s.flag("vertical", false);
            double up = Double.parseDouble(s.text("up", "0.2"));
            return ctx -> {
                if (ctx.caster() == null) return;
                Vector look = ctx.caster().getLocation().getDirection();
                Vector push = vertical ? look.multiply(ctx.number(strength)) : Targeting.flat(look).normalize().multiply(ctx.number(strength)).setY(up);
                SnowScheduler.of(systems.plugin()).runOwned(ctx.caster(), () -> ctx.caster().setVelocity(push));
            };
        });
        builtin("blink", s -> {
            Formula distance = s.number("distance", "6");
            return ctx -> {
                LivingEntity caster = ctx.caster();
                if (caster == null) return;
                Location eye = caster.getEyeLocation();
                double range = Math.max(0.1, ctx.number(distance));
                RayTraceResult wall = caster.getWorld().rayTraceBlocks(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true);
                double reach = wall == null ? range : Math.max(0, wall.getHitPosition().distance(eye.toVector()) - 0.5);
                for (; reach > 0.5; reach -= 0.5) { // 몸이 들어갈 수 있는 곳까지 되돌아옴
                    Location to = eye.clone().add(eye.getDirection().multiply(reach)).subtract(0, caster.getEyeHeight(), 0);
                    if (!to.getBlock().isPassable()) to.setY(Math.floor(to.getY()) + 1);
                    if (!to.getBlock().isPassable() || !to.clone().add(0, 1, 0).getBlock().isPassable()) continue;
                    SnowScheduler.of(systems.plugin()).teleport(caster, to);
                    return;
                }
            };
        });
        builtin("teleport", s -> {
            boolean swap = s.flag("swap", false); // 대상과 자리를 바꿈
            return ctx -> {
                if (ctx.caster() == null) return;
                Location from = ctx.caster().getLocation();
                SnowScheduler.of(systems.plugin()).teleport(ctx.caster(), ctx.location().setDirection(from.getDirection()));
                if (swap && ctx.target() != null) SnowScheduler.of(systems.plugin()).teleport(ctx.target(), from);
            };
        });
    }

    // ---- 보이고 들리는 것 ----
    /** 파티클 한 번을 그리는 방법 */
    record Drawing(Particle particle, Object data, ParticleShape shape, Formula size, Formula count, double speed, double height, double spread) {
        void draw(EffectContext ctx, Location at) {
            World world = Objects.requireNonNull(at.getWorld());
            Location center = at.clone().add(0, height, 0);
            int points = Math.clamp((int) ctx.number(count), 1, 2000);
            if (shape == ParticleShape.POINT) world.spawnParticle(particle, center, points, spread, spread, spread, speed, data);
            else for (Location point : shape.points(center, ctx.number(size), points)) world.spawnParticle(particle, point, 1, 0, 0, 0, speed, data);
        }
    }

    /** 색, 추가 값, 모양까지 읽음 */
    static Drawing drawing(Settings s) {
        String name = s.required("particle").toLowerCase(Locale.ROOT);
        NamespacedKey key = NamespacedKey.fromString(name);
        Particle particle = key == null ? null : Registry.PARTICLE_TYPE.get(key);
        if (particle == null) throw new IllegalArgumentException("알 수 없는 파티클: " + name);
        Object data = null;
        if (particle.getDataType() == Particle.DustOptions.class) {
            String color = s.text("color", "#ffffff");
            if (!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("color는 #RRGGBB 형식입니다: " + color);
            data = new Particle.DustOptions(Color.fromRGB(Integer.parseInt(color.substring(1), 16)), Float.parseFloat(s.text("dust-size", "1")));
        } else if (particle.getDataType() != Void.class) {
            throw new IllegalArgumentException("추가 값이 필요해 쓸 수 없는 파티클: " + name);
        }
        String shape = s.text("shape", s.has("radius") ? "ring" : "point"); // 장판은 반지름만큼의 고리로 그림
        return new Drawing(particle, data, ParticleShape.of(shape), s.number("size", s.has("shape") || !s.has("radius") ? "1" : s.text("radius", "1")), s.number("count", s.has("radius") ? "40" : "10"),
                Double.parseDouble(s.text("particle-speed", "0")), Double.parseDouble(s.text("height", "0")), Double.parseDouble(s.text("spread-size", "0.3")));
    }

    private void looks() {
        builtin("particle", s -> {
            Drawing drawing = drawing(s);
            return ctx -> {
                Location at = ctx.location();
                if (ctx.caster() != null && (drawing.shape() == ParticleShape.LINE || drawing.shape() == ParticleShape.CONE || drawing.shape() == ParticleShape.ARC || drawing.shape() == ParticleShape.HEART)) at.setDirection(ctx.caster().getEyeLocation().getDirection());
                drawing.draw(ctx, at);
            };
        });
        builtin("sound", s -> {
            String name = s.required("sound");
            float volume = Float.parseFloat(s.text("volume", "1"));
            float pitch = Float.parseFloat(s.text("pitch", "1"));
            Sound sound = GameArguments.findSound(name);
            if (sound == null && !name.contains(":")) throw new IllegalArgumentException("알 수 없는 소리: " + name);
            return ctx -> {
                if (sound != null) world(ctx).playSound(ctx.location(), sound, volume, pitch);
                else PackSound.fromId(name).play(ctx.location(), volume, pitch);
            };
        });
        builtin("text", s -> {
            String text = s.required("text");
            long life = s.duration("duration", Duration.ofSeconds(1)).toMillis() / 50;
            return ctx -> systems.damages().floating(ctx.location().add(0, ctx.target() == null ? 1 : ctx.target().getHeight() + 0.3, 0), text, ctx.caster() instanceof Player p ? p : null, life);
        });
        builtin("animation", s -> {
            String name = s.required("name");
            return ctx -> {
                if (ctx.target() != null) MobTexture.play(ctx.target(), name);
            };
        });
        builtin("actions", s -> actions(s.texts("run")));
        builtin("group", s -> s.effects("effects"));
        builtin("random", s -> { // 하나만 골라 실행
            List<Map.Entry<Formula, Effect>> choices = new ArrayList<>();
            if (!(s.raw("choices") instanceof List<?> list) || list.isEmpty()) throw new IllegalArgumentException("choices에 {weight: 1, effects: [...]}를 적으세요.");
            for (Object item : list) {
                SettingsImpl choice = new SettingsImpl(systems, Objects.requireNonNull(Systems.section(item), "choices의 항목이 잘못되었습니다."));
                choices.add(Map.entry(choice.number("weight", "1"), choice.effects("effects")));
            }
            return ctx -> {
                double[] weights = choices.stream().mapToDouble(choice -> Math.max(0, ctx.number(choice.getKey()))).toArray();
                double total = Arrays.stream(weights).sum();
                double left = total <= 0 ? 0 : ThreadLocalRandom.current().nextDouble(total);
                for (int i = 0; i < weights.length; i++) {
                    if ((left -= weights[i]) >= 0) continue;
                    choices.get(i).getValue().apply(ctx);
                    return;
                }
            };
        });
        builtin("choose", s -> { // if의 결과에 따라 then이나 else
            String condition = s.required("when");
            Effect yes = s.effects("then");
            Effect no = s.effects("else");
            return ctx -> (Conditions.test(condition, action(ctx)) ? yes : no).apply(ctx);
        });
    }

    // ---- 보상 ----
    private void rewards() {
        builtin("xp", s -> {
            Track track = systems.entry(Track.class, s.required("track"));
            Formula amount = s.number("amount", "1");
            return ctx -> {
                Player player = receiver(ctx);
                if (player != null) track.addXp(player, ctx.number(amount));
            };
        });
        builtin("currency", s -> {
            Currency currency = systems.entry(Currency.class, s.required("currency"));
            Formula amount = s.number("amount", "1");
            return ctx -> {
                Player player = receiver(ctx);
                double value = ctx.number(amount);
                if (player != null) currency.set(player, Math.max(0, currency.balance(player) + value), s.text("reason", "effect"));
            };
        });
        builtin("activity", s -> {
            String activity = s.required("activity");
            String subject = s.text("subject", "");
            Formula amount = s.number("amount", "1");
            return ctx -> {
                Player player = receiver(ctx);
                if (player != null) systems.report(player, activity, subject, ctx.number(amount));
            };
        });
        builtin("give", s -> {
            String item = s.required("item");
            Formula amount = s.number("amount", "1");
            return ctx -> {
                Player player = receiver(ctx);
                if (player != null) SnowRegistry.actions().run(List.of((item.startsWith("loot:") ? "loot " + item.substring(5) : "give " + item + " " + Math.max(1, (int) ctx.number(amount)))),
                        new ActionContext(player, ctx.owner(), null));
            };
        });
    }

    private static World world(EffectContext ctx) { return Objects.requireNonNull(ctx.location().getWorld()); }
}
