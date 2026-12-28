package io.github.lumpq.snowlib.core.system;

import com.google.gson.Gson;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.network.NetChannel;
import io.github.lumpq.snowlib.network.Network;
import io.github.lumpq.snowlib.network.NetworkPlayer;
import io.github.lumpq.snowlib.network.NetworkPlayerEvent;
import io.github.lumpq.snowlib.network.SharedMap;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** 파티, 길드처럼 플레이어를 묶은 것 */
final class Groups implements GroupAccess, Listener {
    private static final Gson GSON = new Gson();

    record Definition(String name, Formula max, Map<String, Set<String>> roles, boolean friendlyFire, boolean save, int inviteTime) {
        String first() { return roles.keySet().iterator().next(); }

        /** 새로 들어온 사람의 역할 */
        String last() { return List.copyOf(roles.keySet()).getLast(); }
    }

    /** 저장하는 형식 */
    private static final class Saved {
        String name;
        LinkedHashMap<String, String> members = new LinkedHashMap<>();
        LinkedHashMap<String, String> values = new LinkedHashMap<>();
    }

    private record Invite(GroupImpl group, long until) {}

    /** 저장하지 않는 그룹을 다른 서버와 나누는 형식 */
    private record Shared(String type, Saved saved) {}

    /** 다른 서버에 알리는 변화. 전체를 보내면 동시에 바뀐 것을 잃으므로 바뀐 것만 보냄 */
    private record Change(String id, String type, String what, String key, String value, Saved saved) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));
    private final Map<UUID, GroupImpl> groups = new ConcurrentHashMap<>();
    private final Map<UUID, List<Invite>> invites = new ConcurrentHashMap<>();
    private NetChannel<Change> changes;
    private SharedMap<Shared> shared;

    Groups(Systems systems) {
        this.systems = systems;
        systems.bind(GroupType.class, "groups", store, Handle::new);
    }

    private Definition parse(ConfigurationSection s) {
        Map<String, Set<String>> roles = new LinkedHashMap<>();
        ConfigurationSection map = s.getConfigurationSection("roles");
        if (map != null) for (String role : map.getKeys(false)) roles.put(role, Set.copyOf(Yaml.lines(map, role)));
        if (roles.isEmpty()) {
            roles.put("leader", Set.of());
            roles.put("member", Set.of());
        }
        if (roles.size() < 2) throw new IllegalArgumentException("roles에는 이끄는 역할과 일반 역할, 둘 이상이 필요합니다.");
        return new Definition(s.getString("name"), systems.formula(s.getString("max-members", "4")), roles, s.getBoolean("friendly-fire"), s.getBoolean("save"), Yaml.ticks(s, "invite-time", 1200));
    }

    void start() {
        systems.database().update("CREATE TABLE IF NOT EXISTS player_groups (id VARCHAR(36) PRIMARY KEY, type VARCHAR(100) NOT NULL, data " + (systems.database().isMysql() ? "MEDIUMTEXT" : "TEXT") + " NOT NULL)")
                .thenCompose(ignored -> systems.database().query("SELECT id, type, data FROM player_groups", row -> new String[] {row.getString(1), row.getString(2), row.getString(3)}))
                .thenAccept(rows -> rows.forEach(row -> {
                    read(row[0], row[1], GSON.fromJson(row[2], Saved.class), true);
                })).exceptionally(error -> {
                    systems.plugin().getLogger().log(Level.SEVERE, "그룹을 불러오지 못했습니다.", error);
                    return null;
                });
        if (!Network.enabled()) return;
        changes = NetChannel.of(systems.plugin(), "groups", Change.class).listen((change, server) -> receive(change));
        shared = SharedMap.of(systems.plugin(), "groups", Shared.class);
        shared.ready().thenRun(() -> shared.all().forEach((id, group) -> read(id, group.type(), group.saved(), false)));
    }

    private void read(String id, String type, Saved saved, boolean kept) {
        GroupImpl group = new GroupImpl(UUID.fromString(id), type, saved.name, kept);
        saved.members.forEach((member, role) -> group.members.put(UUID.fromString(member), role));
        group.values.putAll(saved.values);
        groups.putIfAbsent(group.id, group);
    }

    /** 다른 서버에서 바뀐 것. 저장과 이벤트는 바꾼 서버가 했음 */
    private void receive(Change change) {
        UUID id = UUID.fromString(change.id());
        if (change.what().equals("create")) {
            Definition definition = store.get(change.type());
            read(change.id(), change.type(), change.saved(), definition != null && definition.save());
        }
        GroupImpl group = groups.get(id);
        if (group == null) return;
        List<Player> before = group.online();
        switch (change.what()) {
            case "member" -> {
                if (change.value() == null) group.members.remove(UUID.fromString(change.key()));
                else group.members.put(UUID.fromString(change.key()), change.value());
            }
            case "value" -> {
                if (change.value() == null) group.values.remove(change.key());
                else group.values.put(change.key(), change.value());
            }
            case "name" -> group.name = change.value();
            case "disband" -> groups.remove(id, group);
            case "say" -> before.forEach(player -> SnowText.of(change.value()).send(player));
            case "invite" -> {
                Player player = Bukkit.getPlayer(UUID.fromString(change.key()));
                if (player != null) group.invite(player);
            }
            default -> {}
        }
        if (!change.what().equals("say")) {
            before.forEach(systems::refresh);
            group.online().forEach(systems::refresh);
        }
    }

    /** 저장하지 않는 그룹은 네트워크에 아무도 남지 않으면 사라짐 */
    @EventHandler
    public void onNetworkQuit(NetworkPlayerEvent event) {
        if (event.getType() != NetworkPlayerEvent.Type.QUIT || !Network.enabled()) return;
        for (GroupImpl group : List.copyOf(groups.values())) {
            if (!group.kept && group.members.containsKey(event.getPlayer().id()) && group.connected().isEmpty()) group.disband();
        }
    }

    /** 저장하지 않는 그룹의 종류를 만든 플러그인이 꺼지면 그룹도 없앰 */
    void release(Plugin owner) {
        groups.values().removeIf(group -> store.get(group.type) == null && !group.kept);
    }

    /** 같은 종류의 그룹에 함께 있는 접속자. 그룹이 없으면 자신만 */
    List<Player> company(String type, Player player) {
        GroupImpl group = of(type, player);
        return group == null ? List.of(player) : group.online();
    }

    GroupImpl of(String type, OfflinePlayer player) { return find(Systems.id(store, type), player.getUniqueId()); }

    private GroupImpl find(String type, UUID player) {
        for (GroupImpl group : groups.values()) if (group.type.equals(type) && group.members.containsKey(player)) return group;
        return null;
    }

    static double number(Group group, String key) {
        try {
            return Double.parseDouble(group.get(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ---- 초대 ----
    private List<Invite> valid(Player player) {
        List<Invite> list = invites.computeIfAbsent(player.getUniqueId(), key -> Collections.synchronizedList(new ArrayList<>()));
        list.removeIf(invite -> invite.until() < SnowTime.now() || !invite.group().exists());
        return list;
    }

    @Override
    public List<Group> invites(Player player) { return List.copyOf(valid(player)).reversed().stream().<Group>map(Invite::group).toList(); }

    @Override
    public boolean accept(Player player, Group group) { return valid(player).removeIf(invite -> invite.group() == group) && group.add(player); }

    @Override
    public void decline(Player player, Group group) { valid(player).removeIf(invite -> invite.group() == group); }

    @Override
    public boolean allied(Player first, Player second) { return allied(first.getUniqueId(), second.getUniqueId()); }

    boolean allied(UUID first, UUID second) {
        for (GroupImpl group : groups.values()) {
            Definition type = store.get(group.type);
            if (type != null && !type.friendlyFire() && group.members.containsKey(first) && group.members.containsKey(second)) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Object source = event.getDamager() instanceof Projectile projectile ? projectile.getShooter() : event.getDamager();
        if (source instanceof Player attacker && event.getEntity() instanceof Player victim && attacker != victim && allied(attacker, victim)) event.setCancelled(true);
    }

    /** 저장하지 않는 그룹은 모두 나가면 사라짐 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        invites.remove(event.getPlayer().getUniqueId());
        if (Network.enabled()) return; // 다른 서버로 옮기는 중일 수 있음
        for (GroupImpl group : List.copyOf(groups.values())) {
            if (!group.kept && group.members.containsKey(event.getPlayer().getUniqueId())
                    && group.members.keySet().stream().allMatch(id -> id.equals(event.getPlayer().getUniqueId()) || Bukkit.getPlayer(id) == null)) group.disband();
        }
    }

    // ---- 그룹 하나 ----
    final class GroupImpl implements Group {
        private final UUID id;
        private final String type;
        private final boolean kept;
        private volatile String name;
        private final Map<UUID, String> members = Collections.synchronizedMap(new LinkedHashMap<>());
        private final Map<String, String> values = new ConcurrentHashMap<>();

        /** @param kept 데이터베이스에 저장하는지. 불러온 그룹은 정의를 아직 읽기 전일 수 있어 따로 받음 */
        GroupImpl(UUID id, String type, String name, boolean kept) {
            this.id = id;
            this.type = type;
            this.name = name;
            this.kept = kept;
        }

        /** 다른 서버에 알림 */
        private void tell(String what, String key, String value) {
            if (changes != null) changes.send(new Change(id.toString(), type, what, key, value, what.equals("create") ? saved() : null));
        }

        private Saved saved() {
            Saved saved = new Saved();
            saved.name = name;
            members().forEach((member, role) -> saved.members.put(member.toString(), role));
            saved.values.putAll(values);
            return saved;
        }

        private Definition definition() { return Systems.need(store, type); }

        private void save() {
            if (!exists()) return;
            if (kept) systems.database().update("REPLACE INTO player_groups (id, type, data) VALUES (?, ?, ?)", id.toString(), type, GSON.toJson(saved()));
            else if (shared != null) shared.put(id.toString(), new Shared(type, saved())).exceptionally(error -> null); // 연결이 돌아오면 다음 변화 때 다시 적음
        }

        private boolean call(UUID member, GroupEvent.Type what) { return !Systems.call(new GroupEvent(this, member, what)).isCancelled(); }

        private void changed(UUID member) {
            save();
            Player player = Bukkit.getPlayer(member);
            if (player != null) systems.refresh(player);
        }

        @Override
        public UUID id() { return id; }

        @Override
        public GroupType type() { return new Handle(type); }

        @Override
        public String name() { return name; }

        @Override
        public void name(String next) {
            name = next;
            tell("name", null, next);
            save();
        }

        @Override
        public List<NetworkPlayer> connected() { return members().keySet().stream().map(member -> Network.player(member).orElse(null)).filter(Objects::nonNull).toList(); }

        @Override
        public boolean exists() { return groups.get(id) == this; }

        @Override
        public Map<UUID, String> members() {
            synchronized (members) {
                return Collections.unmodifiableMap(new LinkedHashMap<>(members));
            }
        }

        @Override
        public List<Player> online() { return members().keySet().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).toList(); }

        @Override
        public UUID leader() {
            String first = definition().first();
            return members().entrySet().stream().filter(member -> member.getValue().equals(first)).map(Map.Entry::getKey).findFirst().orElseThrow();
        }

        @Override
        public int maxMembers() {
            Map<String, Double> known = new HashMap<>();
            values.keySet().forEach(key -> known.put("group." + key, number(this, key)));
            return Math.max(1, (int) definition().max().eval(null, known));
        }

        @Override
        public String role(OfflinePlayer player) { return members.get(player.getUniqueId()); }

        @Override
        public void role(OfflinePlayer player, String role) {
            Definition definition = definition();
            if (!definition.roles().containsKey(role)) throw new IllegalArgumentException("없는 역할: " + role);
            String old = members.get(player.getUniqueId());
            if (old == null || old.equals(role)) return;
            if (old.equals(definition.first())) throw new IllegalArgumentException("먼저 다른 사람에게 " + role(leader()) + " 역할을 넘기세요.");
            if (role.equals(definition.first())) {
                UUID leader = leader();
                String second = List.copyOf(definition.roles().keySet()).get(1);
                members.put(leader, second);
                tell("member", leader.toString(), second);
            }
            members.put(player.getUniqueId(), role);
            tell("member", player.getUniqueId().toString(), role);
            call(player.getUniqueId(), GroupEvent.Type.ROLE);
            save();
        }

        private String role(UUID member) { return members.get(member); }

        @Override
        public boolean can(OfflinePlayer player, String permission) {
            String role = role(player);
            return role != null && (role.equals(definition().first()) || definition().roles().getOrDefault(role, Set.of()).contains(permission));
        }

        @Override
        public boolean invite(UUID player) {
            Player here = Bukkit.getPlayer(player);
            if (here != null) invite(here);
            else if (changes == null || Network.player(player).isEmpty()) return false;
            else tell("invite", player.toString(), null);
            return true;
        }

        @Override
        public void invite(Player player) {
            if (!call(player.getUniqueId(), GroupEvent.Type.INVITE)) return;
            List<Invite> list = valid(player);
            list.removeIf(invite -> invite.group() == this);
            list.add(new Invite(this, SnowTime.now() + definition().inviteTime() * 50L));
        }

        @Override
        public boolean add(Player player) {
            if (!exists() || members.size() >= maxMembers() || find(type, player.getUniqueId()) != null || !call(player.getUniqueId(), GroupEvent.Type.JOIN)) return false;
            members.put(player.getUniqueId(), definition().last());
            tell("member", player.getUniqueId().toString(), definition().last());
            changed(player.getUniqueId());
            return true;
        }

        @Override
        public void remove(OfflinePlayer player) {
            UUID member = player.getUniqueId();
            if (!members.containsKey(member)) return;
            if (members.size() == 1) {
                disband();
                return;
            }
            boolean led = definition().first().equals(members.remove(member));
            tell("member", member.toString(), null);
            if (led) { // 역할이 높은 순서, 같으면 먼저 들어온 사람
                List<String> order = List.copyOf(definition().roles().keySet());
                UUID next = members().entrySet().stream().min(Comparator.comparingInt(entry -> order.indexOf(entry.getValue()))).orElseThrow().getKey();
                members.put(next, definition().first());
                tell("member", next.toString(), definition().first());
                call(next, GroupEvent.Type.ROLE);
            }
            call(member, GroupEvent.Type.LEAVE);
            changed(member);
        }

        @Override
        public void disband() {
            if (!groups.remove(id, this)) return;
            call(null, GroupEvent.Type.DISBAND);
            online().forEach(systems::refresh);
            tell("disband", null, null);
            if (kept) systems.database().update("DELETE FROM player_groups WHERE id = ?", id.toString());
            else if (shared != null) shared.remove(id.toString()).exceptionally(error -> null);
        }

        @Override
        public void broadcast(String mini) {
            online().forEach(player -> SnowText.of(mini).send(player));
            tell("say", null, mini);
        }

        @Override
        public String get(String key, String def) { return values.getOrDefault(key, def); }

        @Override
        public void set(String key, String value) {
            if (value == null) values.remove(key);
            else values.put(key, value);
            tell("value", key, value);
            save();
        }
    }

    private final class Handle extends BaseEntry implements GroupType {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public List<String> roles() { return List.copyOf(Systems.need(store, id()).roles().keySet()); }

        @Override
        public Group create(Player leader, String name) {
            Definition definition = Systems.need(store, id());
            if (find(id(), leader.getUniqueId()) != null) return null;
            GroupImpl group = new GroupImpl(UUID.randomUUID(), id(), name, definition.save());
            group.members.put(leader.getUniqueId(), definition.first());
            if (!group.call(leader.getUniqueId(), GroupEvent.Type.CREATE)) return null;
            groups.put(group.id, group);
            group.tell("create", null, null);
            group.changed(leader.getUniqueId());
            return group;
        }

        @Override
        public Group of(OfflinePlayer player) { return find(id(), player.getUniqueId()); }

        @Override
        public List<Group> groups() { return groups.values().stream().filter(group -> group.type.equals(id())).<Group>map(group -> group).toList(); }
    }
}
