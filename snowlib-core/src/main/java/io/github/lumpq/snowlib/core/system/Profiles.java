package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.system.Effect;
import io.github.lumpq.snowlib.system.Profile;
import io.github.lumpq.snowlib.system.ProfileChangeEvent;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.Map;

/** slot마다 하나만 고르는 능력치와 기술의 묶음 */
final class Profiles {
    record Definition(String name, String slot, String condition, boolean initial, Grants grants, Effect select, Effect deselect) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));

    Profiles(Systems systems) {
        this.systems = systems;
        systems.bind(Profile.class, "profiles", store, Handle::new);
        systems.giver((body, collector) -> body.state.profiles.values().forEach(id -> {
            Definition profile = store.get(id);
            if (profile != null) collector.grant("profile:" + id, profile.grants(), body.entity, Map.of());
        }));
    }

    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        return new Definition(s.getString("name"), s.getString("slot", "class"), s.getString("if"), s.getBoolean("default"), Grants.of(systems, s), settings.effects("select"), settings.effects("deselect"));
    }

    /** 처음 온 플레이어에게 기본 프로필을 줌 */
    void join(Player player) {
        for (String id : store.ids()) {
            Definition profile = store.get(id);
            if (profile.initial() && !systems.state(player).profiles.containsKey(profile.slot())) select(player, id);
        }
    }

    private boolean select(Player player, String id) {
        Definition profile = Systems.need(store, id);
        Map<String, String> chosen = systems.state(player).profiles;
        String old = chosen.get(profile.slot());
        if (id.equals(old)) return true;
        if (profile.condition() != null && !Conditions.test(profile.condition(), new ActionContext(player, store.owner(id), null))) return false;
        if (Systems.call(new ProfileChangeEvent(player, old == null ? null : new Handle(old), new Handle(id))).isCancelled()) return false;
        if (old != null && store.get(old) != null) systems.run(store.get(old).deselect(), player, store, old, Map.of());
        chosen.put(profile.slot(), id);
        systems.refresh(player);
        systems.run(profile.select(), player, store, id, Map.of());
        return true;
    }

    /** 치환자용: slot에서 고른 프로필의 이름 */
    String name(Player player, String slot) {
        String id = systems.state(player).profiles.get(slot);
        Definition profile = id == null ? null : store.get(id);
        return profile == null ? "" : Systems.label(id, profile.name());
    }

    private final class Handle extends BaseEntry implements Profile {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public String slot() { return Systems.need(store, id()).slot(); }

        @Override
        public boolean select(Player player) { return Profiles.this.select(player, id()); }

        @Override
        public void deselect(Player player) {
            if (!selected(player) || Systems.call(new ProfileChangeEvent(player, this, null)).isCancelled()) return;
            systems.state(player).profiles.values().remove(id());
            systems.refresh(player);
            systems.run(store.get(id()).deselect(), player, store, id(), Map.of());
        }

        @Override
        public boolean selected(Player player) { return exists() && id().equals(systems.state(player).profiles.get(store.get(id()).slot())); }
    }
}
