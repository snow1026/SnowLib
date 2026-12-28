package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.command.GameArguments;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.pack.PackSound;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.Ability;
import io.github.lumpq.snowlib.system.Status;
import io.github.lumpq.snowlib.world.Sight;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;

/** 몹의 기술에서 몹이 하는 액션. 이름이 mob-로 시작하면 대상 플레이어가 없어도 실행됨 */
final class MobActions {
    private static final Map<String, Class<? extends Projectile>> PROJECTILES = Map.of("arrow", Arrow.class, "snowball", Snowball.class, "egg", Egg.class,
            "fireball", LargeFireball.class, "small_fireball", SmallFireball.class, "wither_skull", WitherSkull.class, "dragon_fireball", DragonFireball.class);

    /** 액션에 적은 값 */
    private record Args(String[] part) {
        String text(int index, String def) { return part.length > index && !part[index].isEmpty() ? part[index] : def; }

        double number(int index, double def) { return part.length > index && !part[index].isEmpty() ? Double.parseDouble(part[index]) : def; }
    }

    private MobActions() {}

    static void register(Plugin plugin) {
        // mob-damage 피해 [범위]: 범위 안의 플레이어에게 피해
        mob(plugin, "damage", (mob, call) -> near(mob, call.args().number(1, 4)).forEach(player -> Snow.get().combat().strike(player, call.args().number(0, 1), mob)));
        // mob-push 세기 [범위]: 밀어냄. 음수면 끌어당김
        mob(plugin, "push", (mob, call) -> near(mob, call.args().number(1, 5)).forEach(player -> {
            Vector away = player.getLocation().subtract(mob.getLocation()).toVector().setY(0);
            if (away.lengthSquared() < 1e-4) away = new Vector(ThreadLocalRandom.current().nextDouble() - 0.5, 0, 0.5);
            player.setVelocity(away.normalize().multiply(call.args().number(0, 1)).setY(0.4));
        }));
        mob(plugin, "heal", (mob, call) -> {
            AttributeInstance max = Snow.get().lookup().attribute("max_health").map(mob::getAttribute).orElse(null);
            mob.setHealth(Math.clamp(mob.getHealth() + call.args().number(0, 1), 0, max == null ? mob.getHealth() : max.getValue()));
        });
        // mob-leap 세기: 대상에게 뛰어듦. 대상이 없으면 앞으로
        mob(plugin, "leap", (mob, call) -> {
            Vector to = aim(mob, call.context().player()).setY(0);
            if (to.lengthSquared() > 1e-4) mob.setVelocity(to.normalize().multiply(call.args().number(0, 1)).setY(0.45));
        });
        // mob-shoot 종류 [속도]
        mob(plugin, "shoot", (mob, call) -> {
            Class<? extends Projectile> type = PROJECTILES.get(call.args().text(0, "arrow").toLowerCase(Locale.ROOT));
            if (type == null) throw new IllegalArgumentException("쏠 수 있는 것: " + String.join(", ", PROJECTILES.keySet().stream().sorted().toList()));
            Vector direction = aim(mob, call.context().player());
            if (direction.lengthSquared() > 1e-4) mob.launchProjectile(type, direction.normalize().multiply(call.args().number(1, 1.5)));
        });
        // mob-summon 몹 [수]: 커스텀 몹 이름이나 zombie 같은 바닐라 몹
        mob(plugin, "summon", (mob, call) -> {
            String name = call.args().text(0, "").toLowerCase(Locale.ROOT);
            for (int i = (int) Math.min(call.args().number(1, 1), 32); i > 0; i--) {
                Location at = mob.getLocation().add(ThreadLocalRandom.current().nextDouble(-2, 2), 0.2, ThreadLocalRandom.current().nextDouble(-2, 2));
                if (!Sight.open(at.getBlock())) at = mob.getLocation();
                CustomMob custom = CustomMob.fromId(name);
                if (CustomMob.all().contains(custom)) {
                    custom.spawn(at);
                    continue;
                }
                NamespacedKey key = NamespacedKey.fromString(name);
                EntityType type = key == null ? null : Registry.ENTITY_TYPE.get(key);
                if (type == null || !type.isSpawnable()) throw new IllegalArgumentException("없는 몹: " + name);
                world(mob).spawnEntity(at, type);
            }
        });
        // mob-explode 세기: 블록은 부수지 않음
        mob(plugin, "explode", (mob, call) -> world(mob).createExplosion(mob.getLocation(), (float) call.args().number(0, 2), false, false, mob));
        // mob-particle 이름 [수] [퍼짐]
        mob(plugin, "particle", (mob, call) -> {
            NamespacedKey key = NamespacedKey.fromString(call.args().text(0, "flame").toLowerCase(Locale.ROOT));
            Particle particle = key == null ? null : Registry.PARTICLE_TYPE.get(key);
            if (particle == null || particle.getDataType() != Void.class) throw new IllegalArgumentException("쓸 수 없는 파티클: " + call.args().text(0, ""));
            double spread = call.args().number(2, 0.5);
            world(mob).spawnParticle(particle, mob.getLocation().add(0, mob.getHeight() / 2, 0), (int) call.args().number(1, 20), spread, spread, spread, 0.05);
        });
        // mob-sound 이름 [볼륨] [피치]
        mob(plugin, "sound", (mob, call) -> {
            String name = call.args().text(0, "");
            float volume = (float) call.args().number(1, 1);
            float pitch = (float) call.args().number(2, 1);
            Sound sound = GameArguments.findSound(name);
            if (sound != null) world(mob).playSound(mob.getLocation(), sound, volume, pitch);
            else if (name.contains(":")) PackSound.fromId(name).play(mob.getLocation(), volume, pitch);
            else throw new IllegalArgumentException("알 수 없는 소리: " + name);
        });
        // mob-effect 이름 초 [단계]
        mob(plugin, "effect", (mob, call) -> {
            NamespacedKey key = NamespacedKey.fromString(call.args().text(0, "").toLowerCase(Locale.ROOT));
            PotionEffectType type = key == null ? null : PotionEffectType.getByKey(key);
            if (type == null) throw new IllegalArgumentException("알 수 없는 효과: " + call.args().text(0, ""));
            mob.addPotionEffect(new PotionEffect(type, (int) (call.args().number(1, 5) * 20), (int) call.args().number(2, 1) - 1));
        });
        // mob-cast 기술, mob-status 상태 [초]
        mob(plugin, "cast", (mob, call) -> Ability.fromId(call.args().text(0, "")).cast(mob, call.context().player(), (int) call.args().number(1, 0)));
        mob(plugin, "status", (mob, call) -> Status.fromId(call.args().text(0, "")).apply(mob, null,
                call.args().number(1, 0) > 0 ? Duration.ofMillis((long) (call.args().number(1, 0) * 1000)) : null, 1));
        mob(plugin, "play", (mob, call) -> MobTexture.play(mob, call.args().text(0, "attack")));
        // mob-teleport: 대상의 등 뒤로
        mob(plugin, "teleport", (mob, call) -> {
            Player target = call.context().player();
            if (target == null) return;
            Location behind = target.getLocation();
            behind.setPitch(0);
            behind.subtract(behind.getDirection().multiply(1.5));
            if (!Sight.open(behind.getBlock())) behind = target.getLocation();
            mob.eject(); // 모델이 타고 있으면 순간이동이 실패함. 모델은 다음 갱신 때 다시 태워짐
            SnowScheduler.of(plugin).teleport(mob, behind);
        });
        mob(plugin, "remove", (mob, call) -> {
            MobTexture.clear(mob);
            mob.remove();
        });
    }

    private record Call(ActionContext context, Args args) {}

    private static void mob(Plugin plugin, String name, BiConsumer<LivingEntity, Call> action) {
        SnowRegistry.actions().register(plugin, "mob-" + name, (context, args) -> {
            if (!(context.self() instanceof LivingEntity mob)) {
                context.owner().getLogger().warning("mob-" + name + " 액션은 몹의 기술이나 NPC에서만 쓸 수 있습니다.");
                return;
            }
            SnowScheduler.of(plugin).runOwned(mob, () -> action.accept(mob, new Call(context, new Args(args.split("\\s+")))));
        });
    }

    private static List<Player> near(LivingEntity mob, double range) {
        return mob.getNearbyEntities(range, range, range).stream().filter(entity -> entity instanceof Player player && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR && player.getLocation().distanceSquared(mob.getLocation()) <= range * range).map(Player.class::cast).toList();
    }

    private static Vector aim(LivingEntity mob, Player target) {
        return target == null || !target.getWorld().equals(mob.getWorld()) ? mob.getEyeLocation().getDirection()
                : target.getEyeLocation().subtract(0, 0.4, 0).toVector().subtract(mob.getEyeLocation().toVector());
    }

    private static World world(LivingEntity mob) { return Objects.requireNonNull(mob.getLocation().getWorld()); }
}
