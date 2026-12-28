package io.github.lumpq.snowlib.core.combat;

import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.combat.ControlEvent;
import io.github.lumpq.snowlib.combat.Modifier;
import io.github.lumpq.snowlib.combat.SnowCombat;
import io.github.lumpq.snowlib.combat.Threat;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 전투 상태를 기억하고 이벤트에 적용함. 구성 요소(systems)를 꺼도 동작함 */
public final class CombatImpl implements SnowCombat, Listener {
    private static final Duration LONG = Duration.ofDays(3650);

    /** 끝나는 때가 있는 값 */
    private static final class Timed {
        double value;
        final long until;

        Timed(double value, long until) {
            this.value = value;
            this.until = until;
        }

        boolean over() { return until <= SnowTime.now() || value == 0; }
    }

    private record ModifierKey(Modifier modifier, String key) {}

    /** 엔티티 하나의 전투 상태. 피해 이벤트가 다른 지역의 공격자를 건드릴 수 있어 동시 접근을 허용함 */
    private static final class Body {
        final LivingEntity entity;
        final Map<Control, Long> controls = new ConcurrentHashMap<>();
        final Map<String, Timed> shields = new ConcurrentHashMap<>();
        final Map<ModifierKey, Timed> modifiers = new ConcurrentHashMap<>();
        final Map<UUID, Double> damage = new ConcurrentHashMap<>();
        volatile long protectedUntil;
        volatile long foughtAt;
        volatile long hitAt; // 마지막으로 때린 때
        volatile int hits;
        volatile UUID attacker;
        volatile Aggro threat;
        volatile boolean held; // 라이브러리가 몹의 생각을 멈춤
        volatile long touched = SnowTime.now();

        Body(LivingEntity entity) {
            this.entity = entity;
        }

        boolean idle(long now) {
            return now - touched > 300_000 && !held && controls.isEmpty() && shields.isEmpty() && modifiers.isEmpty() && protectedUntil <= now && threat == null;
        }
    }

    private final Plugin plugin;
    private final Map<UUID, Body> bodies = new ConcurrentHashMap<>();
    private final ThreadLocal<Boolean> reflecting = ThreadLocal.withInitial(() -> false);

    public CombatImpl(Plugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        SnowScheduler.of(plugin).global().runTimer(1200, 1200, task -> {
            long now = SnowTime.now();
            bodies.values().removeIf(body -> body.idle(now) || !(body.entity instanceof Player) && !body.held && body.entity.isDead());
        });
    }

    public void stop() {
        for (Body body : bodies.values()) if (body.held && body.entity instanceof Mob mob) {
            try {
                mob.setAware(true);
            } catch (RuntimeException ignored) {
                // Folia에서 종료 중에는 다른 지역의 엔티티를 다룰 수 없음
            }
        }
        bodies.clear();
    }

    private Body body(LivingEntity entity) {
        Body body = bodies.compute(entity.getUniqueId(), (id, old) -> old != null && old.entity == entity ? old : new Body(entity)); // 다시 접속하면 새로 시작
        body.touched = SnowTime.now();
        return body;
    }

    /** 없으면 null */
    private Body peek(LivingEntity entity) {
        Body body = bodies.get(entity.getUniqueId());
        return body == null || body.entity != entity ? null : body;
    }

    private static long until(Duration time) { return SnowTime.now() + (time.compareTo(LONG) > 0 ? LONG : time).toMillis(); }

    @Override
    public void strike(LivingEntity target, double amount, Entity source) { SnowImpl.get().adapter().strike(target, amount, source); }

    // ---- 행동 막기 ----
    @Override
    public boolean control(LivingEntity target, Control control, Duration time, LivingEntity source) {
        if (target.isDead() || isProtected(target) || time.isZero() || time.isNegative()) return false;
        ControlEvent event = new ControlEvent(target, control, source, time);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || event.getDuration().isZero() || event.getDuration().isNegative()) return false;
        Body body = body(target);
        long end = until(event.getDuration());
        body.controls.merge(control, end, Math::max);
        if (control.prevents("move") && target instanceof Mob mob) {
            // 이미 생각이 꺼진 몹(장식용)은 풀릴 때 켜지 않게 그대로 둠
            if (!body.held && mob.isAware()) {
                SnowImpl.get().adapter().freeze(mob);
                body.held = true;
            }
            if (body.held) wake(mob, body);
        }
        if (control.prevents("cast")) SnowImpl.get().systems().interrupt(target);
        return true;
    }

    /** 끝날 때 몹의 생각을 다시 켬. 서버가 밀린 틱을 몰아서 처리하면 시간보다 일찍 오므로 남았으면 다시 기다림 */
    private void wake(Mob mob, Body body) {
        long left = 0;
        for (Control control : Control.values()) if (control.prevents("move")) left = Math.max(left, remaining(mob, control).toMillis());
        SnowScheduler.of(plugin).entity(mob).runLater(left / 50 + 1, () -> {
            loose(mob, body);
            if (body.held && bodies.get(mob.getUniqueId()) == body) wake(mob, body);
        });
    }

    private void loose(Mob mob, Body body) {
        if (!body.held || prevented(mob, "move")) return;
        body.held = false;
        if (!SnowImpl.get().systems().holding(mob) && !SnowImpl.get().brains().ridden(mob)) mob.setAware(true); // 정의한 상태가 아직 붙잡고 있으면 그쪽이 풀어 줌
    }

    @Override
    public void release(LivingEntity target, Control control) {
        Body body = peek(target);
        if (body == null) return;
        if (control == null) body.controls.clear();
        else body.controls.remove(control);
        if (target instanceof Mob mob) loose(mob, body);
    }

    @Override
    public Duration remaining(LivingEntity target, Control control) {
        Body body = peek(target);
        Long end = body == null ? null : body.controls.get(control);
        if (end == null) return Duration.ZERO;
        long left = end - SnowTime.now();
        if (left > 0) return Duration.ofMillis(left);
        body.controls.remove(control, end);
        return Duration.ZERO;
    }

    /** @param action move, attack, interact, cast */
    public boolean prevented(LivingEntity entity, String action) {
        Body body = peek(entity);
        if (body == null || body.controls.isEmpty()) return false;
        for (Control control : body.controls.keySet()) if (control.prevents(action) && !remaining(entity, control).isZero()) return true;
        return false;
    }

    // ---- 보호막과 수치 ----
    @Override
    public void shield(LivingEntity target, String key, double amount, Duration time) {
        Body body = body(target);
        if (amount > 0 && Double.isFinite(amount) && time.toMillis() > 0) body.shields.put(key, new Timed(amount, until(time)));
        else body.shields.remove(key);
    }

    @Override
    public double shield(LivingEntity target) {
        Body body = peek(target);
        if (body == null) return 0;
        body.shields.values().removeIf(Timed::over);
        return body.shields.values().stream().mapToDouble(shield -> shield.value).sum();
    }

    /** 먼저 끝나는 보호막부터 줄임. @return 막은 피해 */
    private double absorb(Body body, double damage) {
        double left = damage;
        body.shields.values().removeIf(Timed::over);
        for (Timed shield : body.shields.values().stream().sorted(Comparator.comparingLong(each -> each.until)).toList()) {
            double used = Math.min(left, shield.value);
            shield.value -= used;
            left -= used;
            if (left <= 0) break;
        }
        body.shields.values().removeIf(shield -> shield.value <= 1e-6);
        return damage - left;
    }

    @Override
    public void modify(LivingEntity target, Modifier modifier, String key, double percent, Duration time) {
        ModifierKey id = new ModifierKey(modifier, key);
        if (percent == 0 || !Double.isFinite(percent) || time.toMillis() <= 0) body(target).modifiers.remove(id);
        else body(target).modifiers.put(id, new Timed(percent, until(time)));
    }

    @Override
    public double modifier(LivingEntity target, Modifier modifier) {
        Body body = peek(target);
        if (body == null || body.modifiers.isEmpty()) return 0;
        body.modifiers.values().removeIf(Timed::over);
        double sum = 0;
        for (Map.Entry<ModifierKey, Timed> entry : body.modifiers.entrySet()) if (entry.getKey().modifier() == modifier) sum += entry.getValue().value;
        return sum;
    }

    @Override
    public void protect(LivingEntity target, Duration time) { body(target).protectedUntil = until(time); }

    @Override
    public boolean isProtected(LivingEntity target) {
        Body body = peek(target);
        return body != null && body.protectedUntil > SnowTime.now();
    }

    // ---- 기록 ----
    @Override
    public Duration sinceFight(LivingEntity entity) {
        Body body = peek(entity);
        return body == null || body.foughtAt == 0 ? LONG : Duration.ofMillis(Math.max(0, SnowTime.now() - body.foughtAt));
    }

    @Override
    public LivingEntity lastAttacker(LivingEntity victim) {
        Body body = peek(victim);
        return body == null || body.attacker == null ? null : living(body.attacker);
    }

    private static LivingEntity living(UUID id) { return Bukkit.getEntity(id) instanceof LivingEntity living && living.isValid() ? living : null; }

    @Override
    public int combo(LivingEntity attacker, Duration window) {
        Body body = peek(attacker);
        return body == null || SnowTime.now() - body.hitAt > window.toMillis() ? 0 : body.hits;
    }

    @Override
    public Map<UUID, Double> contributions(LivingEntity victim) {
        Body body = peek(victim);
        return body == null ? Map.of() : ranked(body.damage);
    }

    private static Map<UUID, Double> ranked(Map<UUID, Double> values) {
        Map<UUID, Double> result = new LinkedHashMap<>();
        values.entrySet().stream().sorted(Map.Entry.<UUID, Double>comparingByValue().reversed()).forEach(entry -> result.put(entry.getKey(), entry.getValue()));
        return result;
    }

    @Override
    public boolean enemies(LivingEntity entity, LivingEntity other) { return SnowImpl.get().systems().enemies(entity, other); }

    // ---- 적대감 ----
    @Override
    public Threat threat(Mob mob) {
        Body body = body(mob);
        if (body.threat == null) body.threat = new Aggro(mob);
        return body.threat;
    }

    private final class Aggro implements Threat {
        private final Mob mob;
        private final Map<UUID, Double> values = new ConcurrentHashMap<>();
        private volatile boolean managed;
        private volatile UUID taunter;
        private volatile long taunted;

        Aggro(Mob mob) {
            this.mob = mob;
        }

        @Override
        public Threat manage(boolean value) {
            managed = value;
            return this;
        }

        @Override
        public Threat add(LivingEntity target, double amount) {
            if (values.merge(target.getUniqueId(), amount, Double::sum) <= 0) values.remove(target.getUniqueId());
            follow();
            return this;
        }

        @Override
        public double get(LivingEntity target) { return values.getOrDefault(target.getUniqueId(), 0.0); }

        @Override
        public void taunt(LivingEntity target, Duration time) {
            taunter = target.getUniqueId();
            taunted = until(time);
            values.put(taunter, Math.max(1, values.values().stream().mapToDouble(Double::doubleValue).max().orElse(1)));
            if (Combat.controlled(mob, Control.STUN)) return;
            mob.setTarget(target);
        }

        @Override
        public Map<UUID, Double> all() { return ranked(values); }

        private boolean reachable(LivingEntity target) {
            return target != null && !target.isDead() && target.getWorld().equals(mob.getWorld())
                    && !(target instanceof Player player && (player.getGameMode() == org.bukkit.GameMode.CREATIVE || player.getGameMode() == org.bukkit.GameMode.SPECTATOR));
        }

        @Override
        public LivingEntity top() {
            if (taunter != null && taunted > SnowTime.now()) {
                LivingEntity target = living(taunter);
                if (reachable(target)) return target;
            }
            for (UUID id : ranked(values).keySet()) {
                LivingEntity target = living(id);
                if (reachable(target)) return target;
            }
            return null;
        }

        @Override
        public void clear() {
            values.clear();
            taunter = null;
        }

        /** 관리하는 중이면 가장 높은 대상을 노림 */
        void follow() {
            if (!managed) return;
            LivingEntity target = top();
            if (target != null && target != mob.getTarget()) mob.setTarget(target);
        }

        /** 몹이 스스로 고르려는 대상 대신 노려야 할 대상. 바꿀 것이 없으면 null */
        LivingEntity instead(LivingEntity wanted) {
            if (!managed && taunted <= SnowTime.now()) return null;
            LivingEntity target = top();
            return target == wanted ? null : target;
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        Body body = peek(mob);
        LivingEntity target = body == null || body.threat == null ? null : body.threat.instead(event.getTarget());
        if (target != null) event.setTarget(target);
    }

    // ---- 피해 ----
    private static LivingEntity attacker(EntityDamageEvent event) {
        if (!(event instanceof EntityDamageByEntityEvent hit)) return null;
        Entity source = hit.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : hit.getDamager();
        return source instanceof LivingEntity living ? living : null;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProtect(EntityDamageEvent event) {
        if (event.getEntity() instanceof LivingEntity victim && isProtected(victim) && event.getCause() != EntityDamageEvent.DamageCause.VOID && !event.getCause().name().equals("KILL")) event.setCancelled(true);
    }

    /** 갑옷까지 계산된 최종 피해를 바꿈. 방어 계산을 다시 하지 않도록 기본값만 조절함 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (bodies.isEmpty() || !(event.getEntity() instanceof LivingEntity victim)) return;
        LivingEntity attacker = attacker(event);
        double damage = event.getFinalDamage();
        if (damage <= 0) return;
        double next = damage * Math.max(0, 1 + modifier(victim, Modifier.TAKEN) / 100);
        if (attacker != null && attacker != victim) next *= Math.max(0, 1 + modifier(attacker, Modifier.DEALT) / 100);
        Body body = peek(victim);
        double absorbed = body == null || body.shields.isEmpty() ? 0 : absorb(body, next);
        next -= absorbed;
        if (next != damage) change(event, next - damage);
    }

    @SuppressWarnings("deprecation")
    private static void change(EntityDamageEvent event, double amount) { event.setDamage(EntityDamageEvent.DamageModifier.BASE, event.getDamage(EntityDamageEvent.DamageModifier.BASE) + amount); }

    /** 실제로 준 피해를 기록함 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDone(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim)) return;
        LivingEntity attacker = attacker(event);
        double damage = Math.min(event.getFinalDamage(), victim.getHealth() + victim.getAbsorptionAmount());
        Body body = peek(victim);
        if (body != null && damage > 0) release(victim, Control.SLEEP);
        if (attacker == null || attacker == victim || victim instanceof org.bukkit.entity.ArmorStand) return;
        long now = SnowTime.now();
        Body mine = body(victim);
        mine.foughtAt = now;
        mine.attacker = attacker.getUniqueId();
        if (damage > 0) mine.damage.merge(attacker.getUniqueId(), damage, Double::sum);
        if (mine.threat != null && damage > 0) {
            Aggro threat = mine.threat;
            SnowScheduler.of(plugin).runOwned(victim, () -> threat.add(attacker, damage));
        }
        Body theirs = body(attacker);
        theirs.foughtAt = now;
        theirs.hits = now - theirs.hitAt > 10_000 ? 1 : theirs.hits + 1; // 창마다 다른 시간은 읽을 때 확인함
        theirs.hitAt = now;
        double heal = damage * modifier(attacker, Modifier.LIFESTEAL) / 100;
        if (heal > 0) SnowScheduler.of(plugin).runOwned(attacker, () -> Combat.heal(attacker, heal));
        double back = damage * modifier(victim, Modifier.REFLECT) / 100;
        if (back <= 0 || reflecting.get()) return; // 서로 돌려주는 것이 끝없이 이어지지 않게 함
        SnowScheduler.of(plugin).entity(attacker).run(() -> {
            reflecting.set(true);
            try {
                Combat.damage(victim, attacker, back);
            } finally {
                reflecting.set(false);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHeal(EntityRegainHealthEvent event) {
        if (bodies.isEmpty() || !(event.getEntity() instanceof LivingEntity entity)) return;
        if (!remaining(entity, Control.WOUND).isZero()) {
            event.setCancelled(true);
            return;
        }
        double change = modifier(entity, Modifier.HEALING);
        if (change != 0) event.setAmount(event.getAmount() * Math.max(0, 1 + change / 100));
    }

    // ---- 막힌 행동 ----
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        Location from = event.getFrom();
        if (bodies.isEmpty() || to == null || to.getX() == from.getX() && to.getZ() == from.getZ() && to.getY() <= from.getY() || !prevented(event.getPlayer(), "move")) return;
        // 고개는 돌릴 수 있고 떨어지는 것은 막지 않음
        Location stay = from.clone();
        stay.setYaw(to.getYaw());
        stay.setPitch(to.getPitch());
        stay.setY(Math.min(from.getY(), to.getY()));
        event.setTo(stay);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        LivingEntity attacker = attacker(event);
        // 이미 걸어 둔 지속 피해나 장판은 기절해도 계속됨. 직접 때린 것만 막음
        if (attacker != null && (event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK || event.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)
                && !SnowImpl.get().systems().dealing() && prevented(attacker, "attack")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (prevented(event.getEntity(), "attack")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) { interact(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteractEntity(PlayerInteractEntityEvent event) { interact(event.getPlayer(), event); }

    private void interact(Player player, Cancellable event) {
        if (prevented(player, "interact")) event.setCancelled(true);
    }

    // ---- 정리 ----
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        Body body = peek(event.getEntity());
        if (body == null) return;
        body.controls.clear();
        body.shields.clear();
        body.modifiers.clear();
        body.protectedUntil = 0;
        // 다른 플러그인이 같은 이벤트의 뒤쪽에서 읽을 수 있도록 기여도는 다음 틱까지 남김
        SnowScheduler.of(plugin).global().runLater(1, () -> bodies.remove(event.getEntity().getUniqueId(), body));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) { bodies.remove(event.getPlayer().getUniqueId()); }

    /** 기절한 채 저장되면 다시 불러왔을 때 풀어 줄 수 없으므로 미리 풀어 둠 */
    @EventHandler
    public void onUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) {
            Body body = bodies.remove(entity.getUniqueId());
            if (body != null && body.held && entity instanceof Mob mob) mob.setAware(true);
        }
    }
}
