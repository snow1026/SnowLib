package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.system.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 경험치와 레벨 */
final class Tracks {
    record Definition(String name, int max, int start, Formula xp, List<Matcher> sources, Grants grants, Effect levelUp, Map<Integer, Effect> rewards, boolean vanillaBar) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section));

    Tracks(Systems systems) {
        this.systems = systems;
        systems.bind(Track.class, "tracks", store, Handle::new);
        systems.giver((body, collector) -> {
            if (!(body.entity instanceof Player player)) return;
            store.forEach((id, track) -> {
                if (track.grants() != Grants.NONE) collector.grant("track:" + id, track.grants(), player, Map.of("level", (double) state(player, id).level));
            });
        });
    }

    private Definition parse(ConfigurationSection s) {
        SettingsImpl settings = new SettingsImpl(systems, s);
        Map<Integer, Effect> rewards = new TreeMap<>();
        ConfigurationSection map = s.getConfigurationSection("rewards");
        if (map != null) {
            for (String level : map.getKeys(false)) {
                if (!level.matches("\\d+")) throw new IllegalArgumentException("rewards에는 레벨을 숫자로 적으세요: " + level);
                rewards.put(Integer.parseInt(level), systems.effects().compile(map.get(level), "rewards." + level));
            }
        }
        int start = s.getInt("start-level", 1);
        return new Definition(s.getString("name"), Math.max(start, s.getInt("max-level", 100)), start, settings.number("xp", "100 * level"), Matcher.list(systems, s, "sources", "xp"),
                Grants.of(systems, s), settings.effects("level-up"), rewards, s.getBoolean("vanilla-bar"));
    }

    private EntityState.TrackState state(Player player, String id) {
        return systems.state(player).tracks.computeIfAbsent(id, key -> {
            EntityState.TrackState fresh = new EntityState.TrackState();
            fresh.level = Systems.need(store, id).start();
            return fresh;
        });
    }

    double required(Player player, String id) {
        Definition track = Systems.need(store, id);
        int level = state(player, id).level;
        return level >= track.max() ? 0 : Math.max(1, track.xp().eval(player, Map.of("level", (double) level)));
    }

    int addXp(Player player, String id, double amount) {
        Definition track = Systems.need(store, id);
        TrackXpEvent event = Systems.call(new TrackXpEvent(player, new Handle(id), amount));
        if (event.isCancelled() || event.getAmount() == 0) return 0;
        EntityState.TrackState state = state(player, id);
        int before = state.level;
        if (state.level >= track.max()) return 0;
        state.xp = Math.max(0, state.xp + event.getAmount());
        while (state.level < track.max()) {
            double need = required(player, id);
            if (state.xp < need) break;
            state.xp -= need;
            state.level++;
        }
        if (state.level >= track.max()) state.xp = 0;
        bar(player, id);
        if (state.level == before) return 0;
        systems.refresh(player);
        for (int level = before + 1; level <= state.level; level++) {
            Map<String, Double> values = new HashMap<>(Map.of("level", (double) level));
            systems.run(track.levelUp(), player, store, id, values);
            if (track.rewards().containsKey(level)) systems.run(track.rewards().get(level), player, store, id, values);
        }
        Systems.call(new TrackLevelEvent(player, new Handle(id), before, state.level));
        systems.objectives().report(player, "level", List.of(id), state.level - before);
        return state.level - before;
    }

    private void bar(Player player, String id) {
        if (!store.get(id).vanillaBar()) return;
        double need = required(player, id);
        player.setLevel(state(player, id).level);
        player.setExp(need <= 0 ? 1 : (float) Math.clamp(state(player, id).xp / need, 0, 0.999));
    }

    /** 한 일마다 정해진 경험치를 줌 */
    void activity(Player player, String type, List<String> subjects, double amount, org.bukkit.block.Block block) {
        store.forEach((id, track) -> {
            for (Matcher source : track.sources()) if (source.matches(player, type, subjects, block, store.owner(id))) addXp(player, id, source.value().eval(player, Map.of("amount", amount, "level", (double) state(player, id).level)));
        });
    }

    private final class Handle extends BaseEntry implements Track {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public int maxLevel() { return Systems.need(store, id()).max(); }

        @Override
        public int level(Player player) { return state(player, id()).level; }

        @Override
        public double xp(Player player) { return state(player, id()).xp; }

        @Override
        public double required(Player player) { return Tracks.this.required(player, id()); }

        @Override
        public int addXp(Player player, double amount) { return Tracks.this.addXp(player, id(), amount); }

        @Override
        public void setLevel(Player player, int level) {
            EntityState.TrackState state = state(player, id());
            state.level = Math.clamp(level, Systems.need(store, id()).start(), maxLevel());
            state.xp = 0;
            systems.refresh(player);
            bar(player, id());
        }
    }
}
