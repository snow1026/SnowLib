package io.github.lumpq.snowlib.core.network;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.data.PlayerData;
import io.github.lumpq.snowlib.data.SnowDatabase;
import io.github.lumpq.snowlib.player.Snapshot;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;

/** 인벤토리와 체력 같은 바닐라의 값도 서버를 옮길 때 이어지게 함. PlayerData로 저장하므로 순서는 세션이 지킴 */
public final class PlayerSync implements Listener {
    static final class State {
        String snapshot; // 아직 한 번도 저장하지 않았으면 null
    }

    private final Plugin plugin;
    private final Sessions sessions;
    private final Set<Snapshot.Part> parts;
    private final PlayerData<State> data;

    private PlayerSync(Plugin plugin, Sessions sessions, Set<Snapshot.Part> parts, SnowDatabase database) {
        this.plugin = plugin;
        this.sessions = sessions;
        this.parts = parts;
        this.data = PlayerData.builder(plugin, "sync", State.class, State::new).database(database).autoSave(Duration.ofMinutes(1)).build();
    }

    /** config.yml의 network.sync가 비어 있으면 아무것도 하지 않음 */
    public static void start(Plugin plugin, NetworkImpl network, SnowConfig config) {
        if (!network.enabled()) return;
        Set<Snapshot.Part> parts = EnumSet.noneOf(Snapshot.Part.class);
        for (String name : config.getStringList("network.sync")) {
            try {
                parts.add(Snapshot.Part.valueOf(name.trim().toUpperCase(Locale.ROOT).replace('-', '_')));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("network.sync에 없는 이름이 있어 건너뜁니다: " + name);
            }
        }
        if (parts.isEmpty()) return;
        PlayerSync sync = new PlayerSync(plugin, network.sessions(), parts, SnowDatabase.of(config, "storage"));
        network.sessions().beforeSave(sync::capture);
        Bukkit.getPluginManager().registerEvents(sync, plugin);
        SnowScheduler scheduler = SnowScheduler.of(plugin);
        // 서버가 갑자기 꺼져도 오래 되돌아가지 않게 함
        scheduler.global().runTimer(1200, 1200, task -> Bukkit.getOnlinePlayers().forEach(player -> scheduler.runOwned(player, () -> sync.capture(player))));
    }

    private void capture(Player player) {
        if (!sessions.writable(player.getUniqueId()) || data.get(player.getUniqueId()).isEmpty()) return;
        String text = Snapshot.of(player).save();
        data.update(player, state -> {
            State next = new State();
            next.snapshot = text;
            return next;
        });
    }

    /** 다른 플러그인이 인벤토리를 보기 전 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        State state = data.get(event.getPlayer().getUniqueId()).orElse(null);
        if (state == null || state.snapshot == null) return;
        try {
            Snapshot.load(state.snapshot).restore(event.getPlayer(), parts);
        } catch (RuntimeException e) {
            // 그대로 두면 이 서버의 예전 인벤토리로 덮어쓰게 됨
            plugin.getLogger().log(Level.SEVERE, event.getPlayer().getName() + "의 인벤토리를 옮기지 못해 내보냅니다.", e);
            event.getPlayer().kickPlayer("인벤토리를 불러오지 못했습니다. 관리자에게 알려 주세요.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) { capture(event.getPlayer()); }
}
