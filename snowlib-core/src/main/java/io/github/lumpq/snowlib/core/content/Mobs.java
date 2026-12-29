package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.ai.Mind;
import io.github.lumpq.snowlib.ai.MobBrain;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.content.CustomMobDeathEvent;
import io.github.lumpq.snowlib.content.CustomMobSkillEvent;
import io.github.lumpq.snowlib.content.CustomMobSpawnEvent;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.ai.BrainLoader;
import io.github.lumpq.snowlib.core.platform.TextAdapter;
import io.github.lumpq.snowlib.core.util.Suggest;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.system.Ability;
import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** 능력치, 기술, 드롭을 정한 몹. 종류는 엔티티에 적어 두고, 살아 있는 동안 타이머로 기술과 보스바를 처리함 */
final class Mobs implements Listener {
    private static final NamespacedKey MOB = Objects.requireNonNull(NamespacedKey.fromString("snowlib:mob"));
    private static final NamespacedKey LEVEL = Objects.requireNonNull(NamespacedKey.fromString("snowlib:mob_level"));
    private static final NamespacedKey HOME = Objects.requireNonNull(NamespacedKey.fromString("snowlib:mob_home"));
    private static final int PERIOD = 10;

    enum Trigger { SPAWN, TIMER, HURT, ATTACK, DEATH }

    enum Target { ATTACKER, NEAREST, NEARBY }

    record Skill(String name, Trigger on, int every, double range, double chance, int cooldown, double below, String condition, String animation,
                 int warmup, Target target, List<String> run, List<String> mob, String cast) {}

    record Bar(BarColor color, BarStyle style, double range) {}

    record Spawn(Set<EntityType> replace, double chance, Set<String> worlds, Set<String> biomes, int minY, int maxY, String time) {}

    /** @param grants stats와 abilities만 옮긴 설정; 없으면 null */
    record Definition(EntityType type, String name, boolean showName, String model, Map<String, Formula> attributes, Map<EquipmentSlot, String> equipment,
                      List<String> drops, boolean vanillaDrops, int experience, boolean burn, boolean baby, boolean silent, boolean ai, boolean persistent,
                      Bar bar, List<Skill> skills, Spawn spawn, Yaml.Range level, ConfigurationSection grants, String damageType, MobBrain brain) {}

    /** 살아 있는 몹 하나. 몹을 소유한 스레드에서만 바꿈 */
    private static final class Live {
        final LivingEntity entity;
        final String id;
        final Map<UUID, TextAdapter.Bar> bars = new HashMap<>();
        Definition definition; // 기술의 대기시간이 어느 정의 기준인지
        long[] ready = new long[0]; // 기술별로 다시 쓸 수 있는 틱
        long tick;
        MobBrain brain; // 지금 넣어 둔 행동 규칙

        Live(LivingEntity entity, String id) {
            this.entity = entity;
            this.id = id;
        }
    }

    private final ContentImpl content;
    private final Map<UUID, Live> live = new ConcurrentHashMap<>();
    final Store<Definition> store = new Store<>(Mobs::parse);

    Mobs(ContentImpl content) {
        this.content = content;
    }

    // ---- yml ----
    private static Definition parse(String name, ConfigurationSection s) {
        Map<String, Formula> attributes = new LinkedHashMap<>();
        ConfigurationSection values = s.getConfigurationSection("attributes");
        if (values != null) {
            for (String key : values.getKeys(false)) {
                if (SnowImpl.get().lookup().attribute(key).isEmpty()) throw new IllegalArgumentException("알 수 없는 속성: " + key);
                attributes.put(key, Formula.of(values.getString(key, "0")));
            }
        }
        ConfigurationSection grants = null;
        if (s.contains("stats") || s.contains("abilities")) {
            grants = new MemoryConfiguration();
            for (String key : List.of("stats", "abilities")) {
                ConfigurationSection map = s.getConfigurationSection(key);
                if (map != null) grants.createSection(key, map.getValues(false));
                else if (s.contains(key)) grants.set(key, s.get(key));
            }
            SnowImpl.get().systems().checkGrants(grants);
        }
        ConfigurationSection bar = s.getConfigurationSection("bossbar");
        List<Skill> skills = new ArrayList<>();
        Yaml.children(s, "skills").forEach((key, skill) -> skills.add(skill(key, skill)));
        MobBrain brain = BrainLoader.parse(s);
        if (brain != null && !s.getBoolean("ai", true)) throw new IllegalArgumentException("ai: false인 몹은 움직이지 않으므로 brain을 쓸 수 없습니다.");
        return new Definition(type(Yaml.required(s, "type")), s.getString("name"), s.getBoolean("show-name"), s.getString("model"), attributes, Yaml.equipment(s),
                Yaml.lines(s, "drops"), s.getBoolean("vanilla-drops"), s.getInt("experience", -1), s.getBoolean("burn", true), s.getBoolean("baby"),
                s.getBoolean("silent"), s.getBoolean("ai", true), s.getBoolean("persistent"),
                bar != null ? new Bar(Yaml.choose(bar, "color", BarColor.class, BarColor.RED), Yaml.choose(bar, "style", BarStyle.class, BarStyle.SOLID), bar.getDouble("range", 32))
                        : s.getBoolean("bossbar") ? new Bar(BarColor.RED, BarStyle.SOLID, 32) : null,
                List.copyOf(skills), spawn(s.getConfigurationSection("spawn")), Yaml.Range.of(s, "level", 1), grants, s.getString("damage-type"), brain);
    }

    private static Skill skill(String name, ConfigurationSection s) {
        Trigger on = Yaml.choose(s, "when", Trigger.class, null); // YAML에서 on은 true로 읽히므로 쓰지 않음
        if (on == null) throw new IllegalArgumentException("기술 '" + name + "'의 when에 spawn, timer, hurt, attack, death 중 하나를 적으세요.");
        int every = Yaml.ticks(s, "every", 100);
        if (on == Trigger.TIMER && every < PERIOD) throw new IllegalArgumentException("every는 0.5초 이상이어야 합니다.");
        return new Skill(name, on, every, s.getDouble("range", 16), Yaml.percent(s, "chance", 100), on == Trigger.TIMER ? every : Yaml.ticks(s, "cooldown", 0),
                Yaml.percent(s, "health-below", 100), s.getString("if"), s.getString("animation"), Yaml.ticks(s, "warmup", 0),
                Yaml.choose(s, "target", Target.class, on == Trigger.HURT || on == Trigger.ATTACK ? Target.ATTACKER : Target.NEAREST),
                Yaml.lines(s, "run"), Yaml.lines(s, "mob"), s.getString("cast"));
    }

    private static Spawn spawn(ConfigurationSection s) {
        if (s == null) return null;
        Set<EntityType> replace = new HashSet<>();
        for (String type : Yaml.lines(s, "replace")) replace.add(type(type));
        if (replace.isEmpty()) throw new IllegalArgumentException("spawn의 replace에 대신할 바닐라 몹을 적으세요.");
        List<Integer> height = s.getIntegerList("height");
        if (!height.isEmpty() && height.size() != 2) throw new IllegalArgumentException("height는 [최소, 최대] 형식이어야 합니다.");
        String time = s.getString("time");
        if (time != null && !time.equals("day") && !time.equals("night")) throw new IllegalArgumentException("time은 day 또는 night입니다: " + time);
        return new Spawn(replace, Yaml.percent(s, "chance", 5), Set.copyOf(Yaml.lines(s, "worlds")), biomes(s), height.isEmpty() ? Integer.MIN_VALUE : height.get(0),
                height.isEmpty() ? Integer.MAX_VALUE : height.get(1), time);
    }

    static Set<String> biomes(ConfigurationSection s) {
        Set<String> result = new HashSet<>();
        for (String biome : Yaml.lines(s, "biomes")) result.add(biome.contains(":") ? biome : "minecraft:" + biome);
        return result;
    }

    private static EntityType type(String name) {
        NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
        EntityType type = key == null ? null : Registry.ENTITY_TYPE.get(key);
        if (type == null || type.getEntityClass() == null || !LivingEntity.class.isAssignableFrom(type.getEntityClass()) || type == EntityType.PLAYER) {
            throw new IllegalArgumentException("몹으로 쓸 수 없는 종류입니다." + Suggest.hint(name, Arrays.stream(EntityType.values()).filter(EntityType::isAlive).map(each -> each.name().toLowerCase(Locale.ROOT)).toList()) + ": " + name);
        }
        return type;
    }

    // ---- 소환 ----
    LivingEntity spawn(String id, Location location) { return spawn(id, location, 0); }

    /** @param wanted 레벨; 0이면 정의한 범위에서 고름 */
    LivingEntity spawn(String id, Location location, int wanted) {
        Definition definition = store.get(id);
        if (definition == null) throw new IllegalArgumentException("등록되지 않은 몹: " + id);
        World world = Objects.requireNonNull(location.getWorld(), "월드가 있는 위치가 필요합니다.");
        int level = Math.max(1, wanted > 0 ? wanted : definition.level().pick());
        LivingEntity entity = (LivingEntity) world.spawn(location, Objects.requireNonNull(definition.type().getEntityClass()), created -> dress((LivingEntity) created, id, definition, level));
        awaken(entity, id, definition);
        return entity;
    }

    /** 월드에 들어가기 전에 정해야 하는 것 */
    private void dress(LivingEntity entity, String id, Definition definition, int level) {
        entity.getPersistentDataContainer().set(MOB, PersistentDataType.STRING, id);
        entity.getPersistentDataContainer().set(LEVEL, PersistentDataType.INTEGER, level);
        if (definition.name() != null) {
            SnowImpl.get().textAdapter().customName(entity, SnowText.of(definition.name().replace("<mob_level>", String.valueOf(level))).build());
            entity.setCustomNameVisible(definition.showName());
        }
        definition.attributes().forEach((name, formula) -> {
            double value = formula.eval(null, Map.of("level", (double) level));
            Attribute attribute = SnowImpl.get().lookup().attribute(name).orElseThrow();
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance != null) instance.setBaseValue(value);
            else content.plugin().getLogger().warning("몹 '" + id + "'의 종류에는 속성 " + name + "이(가) 없습니다.");
        });
        AttributeInstance health = SnowImpl.get().lookup().attribute("max_health").map(entity::getAttribute).orElse(null);
        if (health != null) entity.setHealth(health.getValue());
        equip(entity, definition.equipment(), content);
        if (entity instanceof Ageable ageable) {
            if (definition.baby()) ageable.setBaby();
            else ageable.setAdult();
        }
        entity.setSilent(definition.silent());
        if (!definition.ai()) entity.setAI(false);
        if (definition.persistent()) SnowImpl.get().adapter().keep(entity);
    }

    /** 드롭되지 않는 장비를 입힘 */
    static void equip(LivingEntity entity, Map<EquipmentSlot, String> items, ContentImpl content) {
        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null) return;
        items.forEach((slot, item) -> content.item(item, 1, null).ifPresentOrElse(stack -> {
            equipment.setItem(slot, stack);
            if (!(entity instanceof Mob)) return;
            switch (slot) {
                case HAND -> equipment.setItemInMainHandDropChance(0);
                case OFF_HAND -> equipment.setItemInOffHandDropChance(0);
                case HEAD -> equipment.setHelmetDropChance(0);
                case CHEST -> equipment.setChestplateDropChance(0);
                case LEGS -> equipment.setLeggingsDropChance(0);
                case FEET -> equipment.setBootsDropChance(0);
                default -> {}
            }
        }, () -> content.plugin().getLogger().warning("장비를 찾을 수 없습니다: " + item)));
    }

    private void awaken(LivingEntity entity, String id, Definition definition) {
        if (definition.model() != null) MobTexture.fromId(definition.model()).apply(entity);
        Live mob = watch(entity, id);
        Bukkit.getPluginManager().callEvent(new CustomMobSpawnEvent(entity, new CustomMob(id), levelOf(entity)));
        if (entity.isValid()) cast(mob, Trigger.SPAWN, null);
    }

    private Live watch(LivingEntity entity, String id) {
        Live mob = new Live(entity, id);
        Live old = live.put(entity.getUniqueId(), mob);
        if (old != null) hideBars(old);
        think(mob, store.get(id));
        SnowScheduler.of(content.plugin()).entity(entity).runTimer(PERIOD, PERIOD, task -> tick(task, mob));
        return mob;
    }

    /** 처음이거나 설정을 다시 읽었으면 행동 규칙을 바꿔 넣음 */
    private void think(Live mob, Definition definition) {
        MobBrain brain = definition == null ? null : definition.brain();
        if (mob.brain == brain || !(mob.entity instanceof Mob entity)) return;
        mob.brain = brain;
        Mind mind = Mind.of(entity);
        if (brain == null) {
            if (mind != null) mind.remove();
            return;
        }
        // 청크가 내려갔다 올라와도 처음 자리로 돌아가게 함
        String saved = entity.getPersistentDataContainer().get(HOME, PersistentDataType.STRING);
        Location home = entity.getLocation();
        if (saved == null) entity.getPersistentDataContainer().set(HOME, PersistentDataType.STRING, home.getX() + "," + home.getY() + "," + home.getZ());
        else {
            String[] part = saved.split(",");
            home = new Location(entity.getWorld(), Double.parseDouble(part[0]), Double.parseDouble(part[1]), Double.parseDouble(part[2]));
        }
        brain.apply(store.owner(mob.id), entity).home(home);
    }

    String idOf(Entity entity) {
        String id = entity == null ? null : entity.getPersistentDataContainer().get(MOB, PersistentDataType.STRING);
        return id != null && store.get(id) != null ? id : null;
    }

    int levelOf(Entity entity) {
        Integer level = entity == null ? null : entity.getPersistentDataContainer().get(LEVEL, PersistentDataType.INTEGER);
        return level != null ? level : idOf(entity) != null ? 1 : 0;
    }

    ConfigurationSection grants(Entity entity) {
        String id = idOf(entity);
        return id == null ? null : store.get(id).grants();
    }

    String damageType(Entity entity) {
        String id = idOf(entity);
        return id == null ? null : store.get(id).damageType();
    }

    // ---- 기술 ----
    private void tick(SnowTask task, Live mob) {
        if (live.get(mob.entity.getUniqueId()) != mob || !mob.entity.isValid()) {
            task.cancel();
            live.remove(mob.entity.getUniqueId(), mob);
            hideBars(mob);
            return;
        }
        try (Perf.Span ignored = PerfImpl.span("mob", mob.id)) {
            live(mob);
        }
    }

    private void live(Live mob) {
        mob.tick += PERIOD;
        Definition definition = store.get(mob.id);
        think(mob, definition);
        if (definition == null) {
            hideBars(mob);
            return;
        }
        cast(mob, Trigger.TIMER, null);
        bars(mob, definition);
    }

    private void cast(Live mob, Trigger trigger, Player cause) {
        Definition definition = store.get(mob.id);
        if (definition == null) return;
        if (mob.definition != definition) { // 처음이거나 설정을 다시 읽음
            mob.definition = definition;
            mob.ready = new long[definition.skills().size()];
            for (int i = 0; i < mob.ready.length; i++) if (definition.skills().get(i).on() == Trigger.TIMER) mob.ready[i] = mob.tick + definition.skills().get(i).every();
        }
        for (int i = 0; i < definition.skills().size(); i++) {
            Skill skill = definition.skills().get(i);
            if (skill.on() != trigger || mob.tick < mob.ready[i] || health(mob.entity) * 100 > skill.below()) continue;
            List<Player> targets = targets(mob.entity, skill, cause);
            Player first = targets.isEmpty() ? null : targets.getFirst();
            if (first == null && trigger == Trigger.TIMER) continue; // 아무도 없는 곳에서 기술을 쓰지 않음
            Plugin owner = store.owner(mob.id);
            if (ThreadLocalRandom.current().nextDouble(100) >= skill.chance()
                    || skill.condition() != null && !Conditions.test(skill.condition(), new ActionContext(first, owner, null, mob.entity))) {
                if (trigger == Trigger.TIMER) mob.ready[i] = mob.tick + skill.every(); // 다음 주기에 다시 시도
                continue;
            }
            CustomMobSkillEvent event = new CustomMobSkillEvent(mob.entity, new CustomMob(mob.id), skill.name(), first);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled()) continue;
            mob.ready[i] = mob.tick + skill.cooldown();
            if (skill.animation() != null) MobTexture.play(mob.entity, skill.animation());
            if (skill.warmup() <= 0 || trigger == Trigger.DEATH) effects(mob, skill, targets, owner);
            else SnowScheduler.of(content.plugin()).entity(mob.entity).runLater(skill.warmup(), () -> {
                // 준비하는 동안 자리를 옮긴 플레이어는 다시 고름
                if (mob.entity.isValid()) effects(mob, skill, targets(mob.entity, skill, cause), owner);
            });
        }
    }

    private void effects(Live mob, Skill skill, List<Player> targets, Plugin owner) {
        if (skill.cast() != null) Ability.fromId(skill.cast()).cast(mob.entity, targets.isEmpty() ? null : targets.getFirst(), levelOf(mob.entity));
        if (!skill.mob().isEmpty()) SnowRegistry.actions().run(skill.mob(), new ActionContext(targets.isEmpty() ? null : targets.getFirst(), owner, null, mob.entity));
        if (skill.run().isEmpty()) return;
        for (Player player : targets) {
            SnowScheduler.of(content.plugin()).runOwned(player, () -> SnowRegistry.actions().run(skill.run(), new ActionContext(player, owner, null, mob.entity)));
        }
    }

    private static List<Player> targets(LivingEntity mob, Skill skill, Player cause) {
        if (skill.target() == Target.ATTACKER && cause != null) return cause.isOnline() ? List.of(cause) : List.of();
        List<Player> near = players(mob, skill.range());
        return near.isEmpty() || skill.target() == Target.NEARBY ? near : List.of(near.getFirst());
    }

    /** 가까운 순서. 크리에이티브와 관전 모드는 제외 */
    static List<Player> players(Entity center, double range) {
        Location at = center.getLocation();
        return center.getNearbyEntities(range, range, range).stream().filter(entity -> entity instanceof Player player && !player.isDead()
                        && player.getGameMode() != GameMode.CREATIVE && player.getGameMode() != GameMode.SPECTATOR && player.getLocation().distanceSquared(at) <= range * range)
                .map(Player.class::cast).sorted(Comparator.comparingDouble(player -> player.getLocation().distanceSquared(at))).toList();
    }

    private static double health(LivingEntity entity) {
        AttributeInstance max = SnowImpl.get().lookup().attribute("max_health").map(entity::getAttribute).orElse(null);
        return max == null || max.getValue() <= 0 ? 1 : Math.clamp(entity.getHealth() / max.getValue(), 0, 1);
    }

    // ---- 보스바 ----
    private void bars(Live mob, Definition definition) {
        Bar bar = definition.bar();
        Set<UUID> near = new HashSet<>();
        if (bar != null) {
            String title = definition.name() == null ? mob.id : definition.name().replace("<mob_level>", String.valueOf(levelOf(mob.entity)));
            for (Entity entity : mob.entity.getNearbyEntities(bar.range(), bar.range(), bar.range())) {
                if (!(entity instanceof Player player)) continue;
                near.add(player.getUniqueId());
                mob.bars.computeIfAbsent(player.getUniqueId(), key -> SnowImpl.get().textAdapter().bossBar(player))
                        .update(SnowText.of(title).build(player), (float) health(mob.entity), bar.color(), bar.style());
            }
        }
        mob.bars.entrySet().removeIf(entry -> {
            if (near.contains(entry.getKey())) return false;
            entry.getValue().remove();
            return true;
        });
    }

    private static void hideBars(Live mob) {
        mob.bars.values().forEach(TextAdapter.Bar::remove);
        mob.bars.clear();
    }

    // ---- 이벤트 ----
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Live hurt = live.get(event.getEntity().getUniqueId());
        if (hurt != null) cast(hurt, Trigger.HURT, player(event.getDamager()));
        Entity source = event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : event.getDamager();
        Live attacker = live.get(source.getUniqueId());
        if (attacker != null && event.getEntity() instanceof Player player && SnowScheduler.of(content.plugin()).isOwned(attacker.entity)) cast(attacker, Trigger.ATTACK, player);
    }

    private static Player player(Entity damager) {
        return damager instanceof Player player ? player : damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter ? shooter : null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        String id = idOf(entity);
        if (id == null) return;
        Definition definition = store.get(id);
        Player killer = entity.getKiller();
        ItemStack tool = killer == null ? null : killer.getInventory().getItemInMainHand();
        if (!definition.vanillaDrops()) event.getDrops().clear();
        int experience = definition.experience();
        for (String line : definition.drops()) {
            String[] part = line.trim().split("\\s+");
            List<ItemStack> items = content.drops(part[0], part.length > 1 ? Integer.parseInt(part[1]) : 1, killer, tool);
            if (items == null) content.plugin().getLogger().warning("몹 '" + id + "'의 drops를 찾을 수 없습니다: " + part[0]);
            else event.getDrops().addAll(items);
        }
        if (experience >= 0) event.setDroppedExp(experience);
        Bukkit.getPluginManager().callEvent(new CustomMobDeathEvent(entity, new CustomMob(id), killer, event.getDrops()));
        Live mob = live.remove(entity.getUniqueId());
        if (mob == null) return;
        cast(mob, Trigger.DEATH, killer);
        hideBars(mob);
    }

    /** 햇빛만 막고, 불이나 용암에는 그대로 탐 */
    @EventHandler(ignoreCancelled = true)
    public void onBurn(EntityCombustEvent event) {
        if (event instanceof EntityCombustByBlockEvent || event instanceof EntityCombustByEntityEvent) return;
        String id = idOf(event.getEntity());
        if (id != null && !store.get(id).burn()) event.setCancelled(true);
    }

    /** 바닐라가 고른 자리와 빈도를 그대로 쓰면서 일부를 커스텀 몹으로 바꿈 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL || store.isEmpty()) return;
        String[] chosen = {null};
        store.forEach((id, definition) -> {
            if (chosen[0] == null && definition.spawn() != null && matches(definition.spawn(), event)) chosen[0] = id;
        });
        if (chosen[0] == null) return;
        Location location = event.getLocation();
        event.setCancelled(true);
        SnowScheduler.of(content.plugin()).region(location).run(() -> {
            if (store.get(chosen[0]) != null) spawn(chosen[0], location);
        });
    }

    private static boolean matches(Spawn spawn, CreatureSpawnEvent event) {
        Location at = event.getLocation();
        World world = Objects.requireNonNull(at.getWorld());
        return spawn.replace().contains(event.getEntityType()) && ThreadLocalRandom.current().nextDouble(100) < spawn.chance()
                && (spawn.worlds().isEmpty() || spawn.worlds().contains(world.getName())) && at.getY() >= spawn.minY() && at.getY() <= spawn.maxY()
                && (spawn.time() == null || spawn.time().equals("day") == world.getTime() < 13000)
                && (spawn.biomes().isEmpty() || spawn.biomes().contains(biome(at)));
    }

    /** Biome은 버전에 따라 enum이거나 interface라서 공통인 Keyed로 읽음 */
    static String biome(Location at) { return ((Keyed) (Object) at.getBlock().getBiome()).getKey().toString(); }

    // ---- 수명 ----
    @EventHandler
    public void onLoad(EntitiesLoadEvent event) { event.getEntities().forEach(this::restore); }

    private void restore(Entity entity) {
        String id = entity.getPersistentDataContainer().get(MOB, PersistentDataType.STRING);
        if (id != null && entity instanceof LivingEntity mob && !live.containsKey(entity.getUniqueId())) watch(mob, id);
    }

    void start() {
        if (SnowImpl.get().platform().isFolia()) return; // 다른 리전의 엔티티를 여기서 만질 수 없음. 로드 이벤트로 처리됨
        for (World world : Bukkit.getWorlds()) world.getEntities().forEach(this::restore);
    }

    void stop() {
        live.values().forEach(Mobs::hideBars);
        live.clear();
    }
}
