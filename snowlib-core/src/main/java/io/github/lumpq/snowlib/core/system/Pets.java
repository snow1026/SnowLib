package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.ai.Mind;
import io.github.lumpq.snowlib.ai.MobBrain;
import io.github.lumpq.snowlib.ai.Mount;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.core.ai.BrainLoader;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.Effect;
import io.github.lumpq.snowlib.system.Formula;
import io.github.lumpq.snowlib.system.Pet;
import io.github.lumpq.snowlib.system.PetEvent;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 가진 펫과 불러낸 펫. 엔티티는 저장하지 않고 필요할 때마다 다시 만듦 */
final class Pets implements Listener {
    private static final NamespacedKey PET = Objects.requireNonNull(NamespacedKey.fromString("snowlib:pet"));
    private static final NamespacedKey OWNER = Objects.requireNonNull(NamespacedKey.fromString("snowlib:pet_owner"));

    /** @param jump 0이면 뛰지 않음 */
    record Saddle(Formula speed, double sprint, Formula jump, boolean fly, boolean swim) {}

    /** @param fight 공격 설정; 따라다니기만 하면 null */
    record Definition(String name, List<String> lore, String icon, EntityType type, String mob, Map<String, Formula> attributes, boolean baby, double near, double far, double speed,
                      ConfigurationSection fight, Formula damage, boolean invulnerable, int respawn, Grants grants, int max, Formula xp, List<Matcher> sources, Saddle mount,
                      Effect summon, Effect dismiss, Effect levelUp) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section), (id, pet) -> {}, this::removeAll);
    private final Map<UUID, Map<String, LivingEntity>> out = new ConcurrentHashMap<>(); // 주인 → 불러낸 펫, 부른 순서

    Pets(Systems systems) {
        this.systems = systems;
        systems.bind(Pet.class, "pets", store, Handle::new);
        systems.giver((body, collector) -> {
            if (!(body.entity instanceof Player player)) return;
            out.getOrDefault(player.getUniqueId(), Map.of()).keySet().forEach(id -> {
                Definition pet = store.get(id);
                if (pet != null) collector.grant("pet:" + id, pet.grants(), player, Map.of("level", (double) level(player, id)));
            });
        });
    }

    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        String mob = s.getString("mob");
        EntityType type = null;
        if (mob == null) {
            NamespacedKey key = NamespacedKey.fromString(Yaml.required(s, "type").toLowerCase(Locale.ROOT));
            type = key == null ? null : org.bukkit.Registry.ENTITY_TYPE.get(key);
            if (type == null || type.getEntityClass() == null || !Mob.class.isAssignableFrom(type.getEntityClass())) throw new IllegalArgumentException("펫으로 쓸 수 없는 종류: " + s.getString("type"));
        }
        Map<String, Formula> attributes = new LinkedHashMap<>();
        ConfigurationSection values = s.getConfigurationSection("attributes");
        if (values != null) for (String key : values.getKeys(false)) {
            if (Systems.snow().lookup().attribute(key).isEmpty()) throw new IllegalArgumentException("알 수 없는 속성: " + key);
            attributes.put(key, systems.formula(String.valueOf(values.get(key))));
        }
        if (s.contains("scale")) attributes.put("scale", settings.number("scale", "1"));
        ConfigurationSection follow = s.getConfigurationSection("follow");
        ConfigurationSection fight = s.getConfigurationSection("attack");
        if (fight != null) BrainLoader.fight(MobBrain.builder(), fight, fight.contains("damage") ? () -> 1 : null); // 잘못된 설정을 미리 알림
        ConfigurationSection mount = s.getConfigurationSection("mount");
        return new Definition(s.getString("name"), Yaml.lines(s, "lore"), s.getString("icon", "bone"), type, mob, attributes, s.getBoolean("baby"),
                follow == null ? 3 : follow.getDouble("near", 3), follow == null ? 20 : follow.getDouble("far", 20), follow == null ? 1.3 : follow.getDouble("speed", 1.3),
                fight, fight == null || !fight.contains("damage") ? null : systems.formula(String.valueOf(fight.get("damage"))), s.getBoolean("invulnerable", true), Yaml.ticks(s, "respawn", 600),
                Grants.of(systems, s), settings.whole("max-level", 1, 1), settings.number("xp", "100 * level"), Matcher.list(systems, s, "sources", "xp"),
                mount == null ? null : new Saddle(new SettingsImpl(systems, mount).number("speed", "0.35"), mount.getDouble("sprint", 1.4), new SettingsImpl(systems, mount).number("jump", "1"), mount.getBoolean("fly"), mount.getBoolean("swim")),
                settings.effects("summon"), settings.effects("dismiss"), settings.effects("level-up"));
    }

    private int max() {
        try {
            return Math.max(1, Integer.parseInt(systems.setting("pets.max-active", "1")));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    // ---- 가진 것 ----
    /** 가지지 않았으면 null */
    private EntityState.PetState state(Player player, String id) { return systems.state(player).pets.get(id); }

    private int level(Player player, String id) {
        EntityState.PetState state = state(player, id);
        return state == null ? 0 : state.level;
    }

    private Map<String, Double> values(Player player, String id) { return Map.of("level", (double) Math.max(1, level(player, id))); }

    private double required(Player player, String id) { return Math.max(1, store.get(id).xp().eval(player, values(player, id))); }

    private int addXp(Player player, String id, double amount) {
        EntityState.PetState state = state(player, id);
        Definition pet = store.get(id);
        if (state == null || pet == null || state.level >= pet.max() || amount <= 0 || !Double.isFinite(amount)) return 0;
        int before = state.level;
        state.xp += amount;
        while (state.level < pet.max() && state.xp >= required(player, id)) {
            state.xp -= required(player, id);
            state.level++;
        }
        if (state.level >= pet.max()) state.xp = 0;
        if (state.level > before) {
            LivingEntity entity = entity(player, id);
            if (entity != null) SnowScheduler.of(systems.plugin()).runOwned(entity, () -> dress(player, id, pet, entity));
            systems.refresh(player);
            systems.run(pet.levelUp(), player, store, id, values(player, id));
            Systems.call(new PetEvent(player, new Handle(id), PetEvent.Type.LEVEL_UP, entity));
        }
        return state.level - before;
    }

    void activity(Player player, String type, List<String> subjects, double amount, org.bukkit.block.Block block) {
        for (String id : List.copyOf(out.getOrDefault(player.getUniqueId(), Map.of()).keySet())) {
            Definition pet = store.get(id);
            if (pet == null) continue;
            for (Matcher source : pet.sources()) {
                if (source.matches(player, type, subjects, block, store.owner(id))) addXp(player, id, source.value().eval(player, Map.of("amount", amount, "level", (double) level(player, id))));
            }
        }
    }

    // ---- 부르기 ----
    private LivingEntity entity(Player player, String id) {
        LivingEntity entity = out.getOrDefault(player.getUniqueId(), Map.of()).get(id);
        return entity != null && entity.isValid() ? entity : null;
    }

    private Pet.Result summon(Player player, String id) { return summon(player, id, false); }

    /** @param again 이미 데리고 다니던 펫을 다시 만드는 것이라 효과를 되풀이하지 않음 */
    private Pet.Result summon(Player player, String id, boolean again) {
        Definition pet = Systems.need(store, id);
        EntityState.PetState state = state(player, id);
        if (state == null) return Pet.Result.NOT_OWNED;
        if (state.restUntil > SnowTime.now()) return Pet.Result.RESTING;
        if (entity(player, id) != null) return Pet.Result.SUCCESS;
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR || Systems.call(new PetEvent(player, new Handle(id), PetEvent.Type.SUMMON, null)).isCancelled()) return Pet.Result.CANCELLED;
        Map<String, LivingEntity> mine = out.computeIfAbsent(player.getUniqueId(), key -> Collections.synchronizedMap(new LinkedHashMap<>()));
        while (mine.size() >= max()) dismiss(player, List.copyOf(mine.keySet()).getFirst());
        if (!spawn(player, id, pet, mine)) return Pet.Result.CANCELLED;
        state.out = true;
        systems.refresh(player);
        if (!again) systems.run(pet.summon(), player, store, id, values(player, id));
        return Pet.Result.SUCCESS;
    }

    private boolean spawn(Player player, String id, Definition pet, Map<String, LivingEntity> mine) {
        Location at = player.getLocation();
        World world = Objects.requireNonNull(at.getWorld());
        LivingEntity entity;
        if (pet.mob() != null) {
            CustomMob mob = CustomMob.fromId(pet.mob());
            if (!mob.exists()) throw new IllegalStateException("펫 '" + id + "'의 커스텀 몹이 없습니다: " + pet.mob());
            entity = mob.spawn(at, Math.max(1, level(player, id)));
            mark(entity, player, id);
        } else {
            entity = (LivingEntity) world.spawn(at, Objects.requireNonNull(pet.type().getEntityClass()), created -> mark((LivingEntity) created, player, id));
        }
        if (!entity.isValid()) return false; // 다른 플러그인이 소환을 막음
        mine.put(id, entity);
        dress(player, id, pet, entity);
        entity.setHealth(io.github.lumpq.snowlib.combat.Combat.maxHealth(entity));
        if (entity instanceof Mob mob) {
            MobBrain.Builder brain = MobBrain.builder().follow(player, pet.near(), pet.far());
            if (pet.fight() != null) {
                BrainLoader.fight(brain, pet.fight(), pet.damage() == null ? null : () -> pet.damage().eval(player, values(player, id)));
                brain.guarding(player);
            }
            brain.apply(systems.plugin(), mob);
        }
        return true;
    }

    private static void mark(LivingEntity entity, Player player, String id) {
        entity.getPersistentDataContainer().set(PET, PersistentDataType.STRING, id);
        entity.getPersistentDataContainer().set(OWNER, PersistentDataType.STRING, player.getUniqueId().toString());
        entity.setPersistent(false); // 서버가 갑자기 꺼져도 주인 없는 펫이 남지 않게 함
        if (entity instanceof Tameable tameable) tameable.setOwner(player);
        if (entity instanceof Ageable ageable) ageable.setAdult();
        Systems.snow().adapter().pickup(entity, false);
    }

    /** 이름과 레벨에 따라 달라지는 것 */
    private void dress(Player player, String id, Definition pet, LivingEntity entity) {
        Map<String, Double> values = values(player, id);
        pet.attributes().forEach((name, value) -> {
            AttributeInstance attribute = Systems.snow().lookup().attribute(name).map(entity::getAttribute).orElse(null);
            if (attribute != null) attribute.setBaseValue(value.eval(player, values));
        });
        if (entity instanceof Ageable ageable && pet.baby()) ageable.setBaby();
        Systems.snow().textAdapter().customName(entity, SnowText.of(nickname(player, id) + (pet.max() > 1 ? " <gray>Lv." + level(player, id) : "")).build(player));
        entity.setCustomNameVisible(true);
        entity.setInvulnerable(pet.invulnerable());
    }

    private String nickname(Player player, String id) {
        EntityState.PetState state = state(player, id);
        return state != null && state.name != null ? SnowText.escape(state.name) : Systems.label(id, store.get(id) == null ? null : store.get(id).name());
    }

    private void remove(LivingEntity entity) {
        SnowScheduler.of(systems.plugin()).runOwned(entity, () -> {
            entity.eject();
            MobTexture.clear(entity);
            entity.remove();
        });
    }

    private void dismiss(Player player, String id) {
        EntityState.PetState state = state(player, id);
        if (state != null) state.out = false;
        LivingEntity entity = forget(player, id);
        if (entity == null) return;
        Definition pet = store.get(id);
        if (pet != null) systems.run(pet.dismiss(), player, store, id, values(player, id));
        Systems.call(new PetEvent(player, new Handle(id), PetEvent.Type.DISMISS, entity));
        remove(entity);
        systems.refresh(player);
    }

    private LivingEntity forget(Player player, String id) {
        Map<String, LivingEntity> mine = out.get(player.getUniqueId());
        return mine == null ? null : mine.remove(id);
    }

    /** 정의가 사라졌을 때. 다시 읽는 중이면 곧바로 다시 부름 */
    private void removeAll(String id) {
        out.forEach((owner, mine) -> {
            LivingEntity entity = mine.remove(id);
            if (entity != null) remove(entity);
        });
    }

    /** 데리고 다니던 펫을 다시 부름 */
    void restore(Player player) {
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return;
        systems.state(player).pets.forEach((id, state) -> {
            if (!state.out || store.get(id) == null || entity(player, id) != null) return;
            try {
                if (summon(player, id, true) == Pet.Result.CANCELLED) state.out = false;
            } catch (IllegalStateException e) {
                state.out = false;
                systems.plugin().getLogger().warning(e.getMessage());
            }
        });
    }

    /** 엔티티만 지움. 다시 부를 수 있게 상태는 그대로 둠 */
    private void hide(Player player) {
        Map<String, LivingEntity> mine = out.remove(player.getUniqueId());
        if (mine != null) List.copyOf(mine.values()).forEach(this::remove);
    }

    void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (systems.data().get(player.getUniqueId()).isEmpty() || player.isDead()) continue;
            SnowScheduler.of(systems.plugin()).runOwned(player, () -> {
                Map<String, LivingEntity> mine = out.get(player.getUniqueId());
                if (mine != null) synchronized (mine) {
                    mine.values().removeIf(entity -> !entity.isValid()); // 청크가 내려가면서 사라짐
                }
                restore(player);
            });
        }
    }

    void stop() {
        for (Map<String, LivingEntity> mine : out.values()) for (LivingEntity entity : mine.values()) {
            try {
                MobTexture.clear(entity);
                entity.remove();
            } catch (RuntimeException ignored) {
                // Folia에서 끄는 중. 저장하지 않는 엔티티라 남지 않음
            }
        }
        out.clear();
    }

    private boolean ride(Player player, String id) {
        Definition pet = Systems.need(store, id);
        if (pet.mount() == null || summon(player, id) != Pet.Result.SUCCESS) return false;
        LivingEntity entity = entity(player, id);
        if (entity == null || Systems.call(new PetEvent(player, new Handle(id), PetEvent.Type.RIDE, entity)).isCancelled()) return false;
        Map<String, Double> values = values(player, id);
        Mount mount = Mount.of(systems.plugin(), entity).speed(pet.mount().speed().eval(player, values)).sprint(pet.mount().sprint()).jump(pet.mount().jump().eval(player, values));
        if (pet.mount().fly()) mount.fly();
        if (pet.mount().swim()) mount.swim();
        return mount.ride(player);
    }

    // ---- 이벤트 ----
    String id(Entity entity) { return entity == null ? null : entity.getPersistentDataContainer().get(PET, PersistentDataType.STRING); }

    Player owner(Entity entity) {
        String owner = entity == null ? null : entity.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING);
        return owner == null ? null : Bukkit.getPlayer(UUID.fromString(owner));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHurt(EntityDamageByEntityEvent event) {
        Entity source = event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : event.getDamager();
        Player victimOwner = owner(event.getEntity());
        Player sourceOwner = owner(source);
        // 주인과 펫, 같은 주인의 펫끼리는 다치지 않음
        if (victimOwner != null && (source.equals(victimOwner) || victimOwner.equals(sourceOwner)) || sourceOwner != null && event.getEntity().equals(sourceOwner)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(EntityDeathEvent event) {
        String id = id(event.getEntity());
        if (id == null) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        Player owner = owner(event.getEntity());
        if (owner == null || forget(owner, id) == null) return;
        EntityState.PetState state = state(owner, id);
        Definition pet = store.get(id);
        if (state != null && pet != null) state.restUntil = SnowTime.now() + pet.respawn() * 50L; // out은 그대로 두어 회복하면 돌아옴
        systems.refresh(owner);
        Systems.call(new PetEvent(owner, new Handle(id), PetEvent.Type.DEATH, event.getEntity()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(PlayerInteractEntityEvent event) {
        String id = id(event.getRightClicked());
        if (id == null || !event.getPlayer().equals(owner(event.getRightClicked()))) return;
        event.setCancelled(true); // 앉히기, 먹이 주기, 안장 같은 바닐라 동작 대신
        if (event.getHand() != EquipmentSlot.HAND) return;
        Definition pet = store.get(id);
        if (pet == null) return;
        if (event.getPlayer().isSneaking() || pet.mount() == null) open(event.getPlayer());
        else ride(event.getPlayer(), id);
    }

    @EventHandler(ignoreCancelled = true)
    public void onLeash(PlayerLeashEntityEvent event) { if (id(event.getEntity()) != null) event.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) { if (id(event.getFather()) != null || id(event.getMother()) != null) event.setCancelled(true); }

    /** 펫의 텔레포트가 바닐라의 문이나 엔더 진주에 휘말리지 않게 함 */
    @EventHandler(ignoreCancelled = true)
    public void onPortal(EntityPortalEvent event) { if (id(event.getEntity()) != null) event.setCancelled(true); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent event) {
        hide(event.getPlayer()); // 다음 주기에 새 월드에서 다시 부름
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent event) { hide(event.getPlayer()); }

    // ---- 창 ----
    void open(Player player) {
        List<String> ids = store.ids().stream().filter(id -> state(player, id) != null).toList();
        if (ids.isEmpty()) {
            SnowText.of("<gray>가진 펫이 없습니다").actionBar(player);
            return;
        }
        SnowGui.<String>list(systems.plugin(), "<dark_gray>펫", () -> store.ids().stream().filter(id -> state(player, id) != null).toList(), this::icon, (click, id) -> {
            Player who = click.player();
            if (click.isRight() && store.get(id).mount() != null) {
                click.close();
                SnowScheduler.of(systems.plugin()).entity(who).run(() -> {
                    if (!ride(who, id)) SnowText.of("<red>지금은 탈 수 없습니다").actionBar(who);
                });
                return;
            }
            if (entity(who, id) != null) dismiss(who, id);
            else switch (summon(who, id)) {
                case RESTING -> SnowText.of("<red>회복하는 중입니다").actionBar(who);
                case CANCELLED -> SnowText.of("<red>지금은 부를 수 없습니다").actionBar(who);
                default -> {}
            }
            click.refresh();
        }).refreshEvery(20).open(player);
    }

    private SnowItem icon(Player player, String id) {
        Definition pet = store.get(id);
        EntityState.PetState state = state(player, id);
        SnowItem item = SnowItem.of(Unlocks.icon(pet.icon())).name(nickname(player, id)).clearLore();
        if (pet.max() > 1) item.addLore("<gray>레벨 <white>" + state.level + "/" + pet.max(), state.level >= pet.max() ? "<gold>최대 레벨" : "<green>" + SnowText.bar(state.xp / required(player, id), 20, "|", "") + "<dark_gray>" + SnowText.bar(1 - state.xp / required(player, id), 20, "|", ""));
        pet.lore().forEach(line -> item.addLore("<gray>" + line));
        long rest = state.restUntil - SnowTime.now();
        boolean active = entity(player, id) != null;
        item.addLore("", rest > 0 ? "<red>회복 중 " + (rest + 999) / 1000 + "초" : active ? "<yellow>왼쪽 클릭: 돌려보내기" : "<yellow>왼쪽 클릭: 부르기");
        if (pet.mount() != null && rest <= 0) item.addLore("<yellow>오른쪽 클릭: 타기");
        return item.hideAll().glint(active);
    }

    private final class Handle extends BaseEntry implements Pet {
        Handle(String id) { super(id); }

        private EntityState.PetState need(Player player) {
            EntityState.PetState state = state(player, id());
            if (state == null) throw new IllegalStateException(player.getName() + "님이 가지지 않은 펫입니다: " + id());
            return state;
        }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public boolean has(Player player) { return state(player, id()) != null; }

        @Override
        public boolean give(Player player) {
            Systems.need(store, id());
            return systems.state(player).pets.putIfAbsent(id(), new EntityState.PetState()) == null;
        }

        @Override
        public void take(Player player) {
            Pets.this.dismiss(player, id());
            systems.state(player).pets.remove(id());
        }

        @Override
        public Result summon(Player player) { return Pets.this.summon(player, id()); }

        @Override
        public void dismiss(Player player) { Pets.this.dismiss(player, id()); }

        @Override
        public LivingEntity entity(Player player) { return Pets.this.entity(player, id()); }

        @Override
        public boolean ride(Player player) { return Pets.this.ride(player, id()); }

        @Override
        public int level(Player player) { return Pets.this.level(player, id()); }

        @Override
        public void level(Player player, int level) {
            EntityState.PetState state = need(player);
            state.level = Math.clamp(level, 1, Systems.need(store, id()).max());
            state.xp = 0;
            refresh(player);
        }

        @Override
        public int addXp(Player player, double amount) { return Pets.this.addXp(player, id(), amount); }

        @Override
        public double progress(Player player) {
            EntityState.PetState state = need(player);
            return state.level >= Systems.need(store, id()).max() ? 1 : Math.clamp(state.xp / required(player, id()), 0, 1);
        }

        @Override
        public String nickname(Player player) { return Pets.this.nickname(player, id()); }

        @Override
        public void nickname(Player player, String name) {
            need(player).name = name == null || name.isBlank() ? null : name;
            refresh(player);
        }

        private void refresh(Player player) {
            LivingEntity entity = entity(player);
            if (entity != null) SnowScheduler.of(systems.plugin()).runOwned(entity, () -> dress(player, id(), store.get(id()), entity));
            systems.refresh(player);
        }
    }

    Pet of(Entity entity) {
        String id = id(entity);
        return id == null ? null : new Handle(id);
    }
}
