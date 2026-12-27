package io.github.lumpq.snowlib.core.display;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.platform.TextAdapter;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 플레이어마다 조건에 맞는 HUD를 골라 주기적으로 다시 그림 */
public final class Huds implements Listener {
    private static final int PERIOD = 2;
    private static final int ACTIONBAR_LIFE = 40; // 액션바는 3초 뒤 사라지므로 그 전에 다시 보냄
    private static final int PAUSE = 50; // 다른 액션바 메시지를 가리지 않고 기다리는 틱

    private record Bar(TextAdapter.Bar bar, Hud.Definition definition) {}

    /** 플레이어를 소유한 스레드에서만 바꿈. choice와 paused는 다른 스레드에서도 바뀜 */
    private static final class Screen {
        final Map<String, Boolean> choice = new ConcurrentHashMap<>(); // show()와 hide()
        final Map<String, Bar> bars = new HashMap<>();
        volatile long paused;
        long tick;
        long barSent;
        String barText;
        String sidebarId;
        Hud.Definition sidebarDefinition;
        Objective sidebar;
        Scoreboard previous;
    }

    private final Plugin plugin;
    private final Map<String, Hud.Definition> definitions = new ConcurrentHashMap<>();
    private final Map<UUID, Screen> screens = new ConcurrentHashMap<>();
    private volatile boolean unsupported;

    public Huds(Plugin plugin) {
        this.plugin = plugin;
    }

    public void put(String id, Hud.Definition definition) {
        definitions.put(id, definition);
        Bukkit.getOnlinePlayers().forEach(this::start);
    }

    /** 화면에서는 다음 갱신 때 사라짐 */
    public void remove(String id) { definitions.remove(id); }

    public void show(String id, Player player, boolean visible) {
        start(player);
        screens.computeIfAbsent(player.getUniqueId(), key -> new Screen()).choice.put(id, visible);
    }

    /** 이 라이브러리로 보낸 액션바 메시지를 HUD가 바로 덮지 않게 함 */
    public void pauseActionBar(Player player) {
        Screen screen = screens.get(player.getUniqueId());
        if (screen != null) screen.paused = System.currentTimeMillis() + PAUSE * 50L;
    }

    /** HUD를 하나도 쓰지 않는 서버에서는 타이머를 만들지 않음 */
    private void start(Player player) {
        if (definitions.isEmpty() || screens.putIfAbsent(player.getUniqueId(), new Screen()) != null) return;
        Screen screen = screens.get(player.getUniqueId());
        SnowScheduler.of(plugin).entity(player).runTimer(1, PERIOD, task -> tick(task, player, screen));
    }

    private void tick(SnowTask task, Player player, Screen screen) {
        if (screens.get(player.getUniqueId()) != screen || !player.isOnline()) {
            task.cancel();
            return;
        }
        long now = screen.tick;
        screen.tick += PERIOD;
        Map<String, Hud.Definition> shown = new TreeMap<>();
        definitions.forEach((id, definition) -> {
            if (visible(player, screen, id, definition)) shown.put(id, definition);
        });

        screen.bars.entrySet().removeIf(entry -> {
            if (shown.get(entry.getKey()) == entry.getValue().definition()) return false;
            entry.getValue().bar().remove();
            return true;
        });
        shown.forEach((id, definition) -> {
            if (definition.type() != Hud.Type.BOSSBAR || screen.bars.containsKey(id) && !due(now, definition)) return;
            Bar bar = screen.bars.computeIfAbsent(id, key -> new Bar(SnowImpl.get().textAdapter().bossBar(player), definition));
            bar.bar().update(text(definition.title(), player), progress(SnowImpl.get().placeholders().resolvePlain(definition.progress(), player)),
                    definition.color(), definition.style());
        });
        actionBar(player, screen, now, best(shown, Hud.Type.ACTIONBAR));
        sidebar(player, screen, now, best(shown, Hud.Type.SIDEBAR));
    }

    private static boolean visible(Player player, Screen screen, String id, Hud.Definition definition) {
        return screen.choice.getOrDefault(id, definition.automatic()) && (definition.worlds().isEmpty() || definition.worlds().contains(player.getWorld().getName()))
                && (definition.permission() == null || player.hasPermission(definition.permission()));
    }

    private static boolean due(long tick, Hud.Definition definition) {
        return tick % Math.max(PERIOD, definition.refresh() / PERIOD * PERIOD) == 0;
    }

    private static Map.Entry<String, Hud.Definition> best(Map<String, Hud.Definition> shown, Hud.Type type) {
        return shown.entrySet().stream().filter(entry -> entry.getValue().type() == type)
                .max(Comparator.comparingInt(entry -> entry.getValue().priority())).orElse(null);
    }

    private static String text(String mini, Player player) { return SnowText.of(mini).build(player); }

    // ---- 액션바 ----
    private void actionBar(Player player, Screen screen, long now, Map.Entry<String, Hud.Definition> hud) {
        if (hud == null) {
            if (screen.barText != null) SnowImpl.get().textAdapter().actionBar(player, "");
            screen.barText = null;
            return;
        }
        if (System.currentTimeMillis() < screen.paused) {
            screen.barText = null; // 끝나면 바로 다시 보냄
            return;
        }
        String text = screen.barText == null || due(now, hud.getValue()) ? text(hud.getValue().title(), player) : screen.barText;
        if (text.equals(screen.barText) && now - screen.barSent < ACTIONBAR_LIFE) return;
        SnowImpl.get().textAdapter().actionBar(player, text);
        screen.barText = text;
        screen.barSent = now;
    }

    // ---- 사이드바 ----
    private void sidebar(Player player, Screen screen, long now, Map.Entry<String, Hud.Definition> hud) {
        if (hud == null || unsupported) {
            closeSidebar(player, screen);
            return;
        }
        Hud.Definition definition = hud.getValue();
        boolean fresh = !hud.getKey().equals(screen.sidebarId) || screen.sidebarDefinition != definition;
        if (!fresh && !due(now, definition)) return;
        TextAdapter adapter = SnowImpl.get().textAdapter();
        if (fresh) {
            closeSidebar(player, screen);
            Objective objective = adapter.sidebar(text(definition.title(), player));
            if (objective == null) {
                unsupported = true;
                plugin.getLogger().warning("이 서버는 스코어보드를 지원하지 않아 사이드바 HUD를 표시하지 않습니다.");
                return;
            }
            Scoreboard board = Objects.requireNonNull(objective.getScoreboard());
            for (int i = 0; i < definition.lines().size(); i++) {
                board.registerNewTeam("line" + i).addEntry(entry(i));
                objective.getScore(entry(i)).setScore(definition.lines().size() - i);
            }
            screen.previous = player.getScoreboard();
            screen.sidebar = objective;
            screen.sidebarId = hud.getKey();
            screen.sidebarDefinition = definition;
        } else {
            adapter.sidebarTitle(screen.sidebar, text(definition.title(), player));
        }
        Scoreboard board = Objects.requireNonNull(screen.sidebar.getScoreboard());
        for (int i = 0; i < definition.lines().size(); i++) {
            Team team = board.getTeam("line" + i);
            if (team != null) adapter.prefix(team, text(definition.lines().get(i), player));
        }
        if (fresh) {
            screen.sidebar.setDisplaySlot(DisplaySlot.SIDEBAR);
            player.setScoreboard(board);
        }
    }

    /** 글은 팀의 prefix에 넣고, 줄마다 보이지 않는 서로 다른 이름을 씀 */
    private static String entry(int line) { return "§" + Integer.toHexString(line) + "§r"; }

    private static void closeSidebar(Player player, Screen screen) {
        if (screen.sidebar == null) return;
        // 그동안 다른 플러그인이 스코어보드를 바꿨으면 그대로 둠
        if (Objects.equals(player.getScoreboard(), screen.sidebar.getScoreboard())) player.setScoreboard(screen.previous);
        screen.sidebar = null;
        screen.sidebarId = null;
        screen.sidebarDefinition = null;
    }

    /** "0.5", "50%", "15/20"을 0부터 1까지로 바꿈. 읽을 수 없으면 0 */
    static float progress(String text) {
        try {
            String value = text.trim();
            int slash = value.indexOf('/');
            double result = slash > 0 ? Double.parseDouble(value.substring(0, slash).trim()) / Double.parseDouble(value.substring(slash + 1).trim())
                    : value.endsWith("%") ? Double.parseDouble(value.substring(0, value.length() - 1).trim()) / 100 : Double.parseDouble(value);
            return Double.isFinite(result) ? (float) Math.clamp(result, 0, 1) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ---- 수명 ----
    @EventHandler
    public void onJoin(PlayerJoinEvent event) { start(event.getPlayer()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { screens.remove(event.getPlayer().getUniqueId()); }

    public void stop() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Screen screen = screens.remove(player.getUniqueId());
            if (screen == null) continue;
            screen.bars.values().forEach(bar -> bar.bar().remove());
            try {
                SnowScheduler.of(plugin).runOwned(player, () -> closeSidebar(player, screen));
            } catch (RuntimeException ignored) {
                // 종료 중에는 예약이 거부될 수 있음
            }
        }
        definitions.clear();
    }
}
