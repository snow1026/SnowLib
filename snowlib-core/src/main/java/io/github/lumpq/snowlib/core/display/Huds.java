package io.github.lumpq.snowlib.core.display;

import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.hook.Bedrock;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.core.platform.TextAdapter;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.pack.engine.AssetId;
import io.github.lumpq.snowlib.pack.engine.HudPainter;
import io.github.lumpq.snowlib.pack.engine.HudView;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.boss.BarStyle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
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
    private static final int PAINT_LIFE = 30; // 이미지가 흐려지기 전에 다시 보냄

    private record Bar(TextAdapter.Bar bar, Hud.Definition definition) {}

    /** 리소스팩의 이미지로 그리는 HUD와 표시 조건 */
    private record Overlay(String id, HudView view, boolean automatic, String permission, List<String> worlds, List<String> modes, String when, int priority, int refresh, boolean hideEffects) {}

    private record Overlays(Map<AssetId, HudView> source, List<Overlay> list) {}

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
        // 이미지로 그리는 HUD
        final HudPainter painter = new HudPainter();
        final Map<String, String> painted = new HashMap<>(); // HUD별로 마지막에 그린 글
        final Set<PotionEffectType> hiddenIcons = new HashSet<>();
        HudValues values;
        TextAdapter.Bar topBar;
        String topText;
        volatile boolean bottom; // 액션바를 HUD가 쓰고 있는지
        volatile String message; // HUD와 함께 보여 줄 액션바 메시지
        volatile long messageUntil;
    }

    private final Plugin plugin;
    private final Map<String, Hud.Definition> definitions = new ConcurrentHashMap<>();
    private final Map<UUID, Screen> screens = new ConcurrentHashMap<>();
    private volatile boolean unsupported;
    private volatile Overlays overlays = new Overlays(Map.of(), List.of());

    public Huds(Plugin plugin) {
        this.plugin = plugin;
    }

    public void put(String id, Hud.Definition definition) {
        definitions.put(id, definition);
        Bukkit.getOnlinePlayers().forEach(this::start);
    }

    /** 리소스팩을 다시 빌드한 뒤에 부름 */
    public void rebuilt() {
        if (!SnowImpl.get().pack().huds().isEmpty()) Bukkit.getOnlinePlayers().forEach(this::start);
    }

    /** 이미지로 그리는 HUD의 ID */
    public List<String> overlayIds() { return overlays().list().stream().map(Overlay::id).sorted().toList(); }

    private Overlays overlays() {
        Map<AssetId, HudView> source = SnowImpl.get().pack().huds();
        Overlays now = overlays;
        if (now.source() == source) return now;
        List<Overlay> list = new ArrayList<>();
        source.forEach((id, view) -> {
            try {
                list.add(overlay(id.toString(), view));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("HUD '" + id + "'를 표시할 수 없습니다: " + e.getMessage());
            }
        });
        list.sort(Comparator.comparingInt(Overlay::priority).thenComparing(Overlay::id));
        return overlays = new Overlays(source, List.copyOf(list));
    }

    private static Overlay overlay(String id, HudView view) {
        ConfigurationSection s = new MemoryConfiguration();
        view.settings().forEach(s::set);
        List<String> modes = Yaml.lines(s, "gamemodes").stream().map(mode -> GameMode.valueOf(mode.toUpperCase(Locale.ROOT)).name()).toList();
        return new Overlay(id, view, s.getBoolean("auto", true), s.getString("permission"), Yaml.lines(s, "worlds"), modes, s.getString("when"), s.getInt("priority"),
                Math.max(PERIOD, Yaml.ticks(s, "refresh", PERIOD) / PERIOD * PERIOD), Yaml.lines(s, "hide").contains("effects"));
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
        if (screen != null) screen.paused = SnowTime.now() + PAUSE * 50L;
    }

    /** 액션바를 HUD가 쓰고 있으면 메시지를 HUD와 함께 그림. 아니면 false */
    public boolean message(Player player, String mini) {
        pauseActionBar(player);
        Screen screen = screens.get(player.getUniqueId());
        if (screen == null || !screen.bottom) return false;
        screen.messageUntil = SnowTime.now() + PAUSE * 50L;
        screen.message = mini;
        return true;
    }

    /** HUD를 하나도 쓰지 않는 서버에서는 타이머를 만들지 않음 */
    private void start(Player player) {
        if (definitions.isEmpty() && SnowImpl.get().pack().huds().isEmpty() || screens.putIfAbsent(player.getUniqueId(), new Screen()) != null) return;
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
        if (!overlays(player, screen, now, best(shown, Hud.Type.ACTIONBAR))) actionBar(player, screen, now, best(shown, Hud.Type.ACTIONBAR));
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

    // ---- 이미지로 그리는 HUD ----
    /** @return 아래쪽 HUD가 액션바를 쓰고 있는지 */
    private boolean overlays(Player player, Screen screen, long now, Map.Entry<String, Hud.Definition> plain) {
        if (screen.values == null) screen.values = new HudValues(player, plugin);
        List<Overlay> all = overlays().list();
        List<Overlay> shown = all.isEmpty() || !SnowImpl.get().pack().applied(player) || Bedrock.is(player) ? List.of() : all.stream().filter(overlay -> visible(player, screen, overlay)).toList();
        icons(player, screen, shown.stream().anyMatch(Overlay::hideEffects));
        boolean shadows = SnowImpl.get().version().isAtLeast("1.21.4");
        StringBuilder top = new StringBuilder();
        StringBuilder bottom = new StringBuilder();
        for (Overlay overlay : shown) {
            String text = screen.painted.get(overlay.id());
            if (text == null || now % overlay.refresh() == 0) {
                try (Perf.Span ignored = PerfImpl.span("hud", overlay.id())) {
                    HudView.Line line = new HudView.Line(shadows);
                    screen.painter.paint(overlay.view(), screen.values, now, line);
                    screen.painted.put(overlay.id(), text = line.finish());
                }
            }
            (overlay.view().top() ? top : bottom).append(text);
        }
        if (screen.painted.size() > shown.size()) screen.painted.keySet().removeIf(id -> shown.stream().noneMatch(overlay -> overlay.id().equals(id)));

        if (shown.stream().noneMatch(overlay -> overlay.view().top())) {
            if (screen.topBar != null) screen.topBar.remove();
            screen.topBar = null;
        } else if (screen.topBar == null || !top.toString().equals(screen.topText)) {
            if (screen.topBar == null) screen.topBar = SnowImpl.get().textAdapter().bossBar(player);
            screen.topBar.update(screen.topText = top.toString(), 0, SnowImpl.get().pack().bossbarColor(), BarStyle.SOLID);
        }

        boolean wasBottom = screen.bottom;
        screen.bottom = shown.stream().anyMatch(overlay -> !overlay.view().top());
        if (!screen.bottom) {
            if (wasBottom) {
                SnowImpl.get().textAdapter().actionBar(player, "");
                screen.barText = null;
            }
            return false;
        }
        String message = screen.message;
        if (message != null && SnowTime.now() >= screen.messageUntil) screen.message = message = null;
        if (message == null && plain != null) message = text(plain.getValue().title(), player);
        if (message != null && !message.isEmpty()) {
            HudView.Line line = new HudView.Line(shadows);
            line.center(message, width(SnowImpl.get().textAdapter().legacy(message)));
            bottom.append(line.finish());
        }
        String text = bottom.toString();
        if (text.equals(screen.barText) && now - screen.barSent < PAINT_LIFE) return true;
        SnowImpl.get().textAdapter().actionBar(player, text);
        screen.barText = text;
        screen.barSent = now;
        return true;
    }

    private static boolean visible(Player player, Screen screen, Overlay overlay) {
        return screen.choice.getOrDefault(overlay.id(), overlay.automatic()) && (overlay.worlds().isEmpty() || overlay.worlds().contains(player.getWorld().getName()))
                && (overlay.modes().isEmpty() || overlay.modes().contains(player.getGameMode().name())) && (overlay.permission() == null || player.hasPermission(overlay.permission()))
                && (overlay.when() == null || screen.values.test(overlay.when()));
    }

    /** 화면 오른쪽 위의 바닐라 효과 아이콘만 숨김. 인벤토리의 효과 목록에는 그대로 보임 */
    private static void icons(Player player, Screen screen, boolean hide) {
        if (!hide && screen.hiddenIcons.isEmpty()) return;
        Set<PotionEffectType> hidden = Set.copyOf(screen.hiddenIcons);
        if (!hide) screen.hiddenIcons.clear(); // 되돌리는 효과를 onEffect가 다시 숨기지 않게 먼저 비움
        for (PotionEffect effect : List.copyOf(player.getActivePotionEffects())) {
            if (hide ? !effect.hasIcon() : effect.hasIcon() || !hidden.contains(effect.getType())) continue;
            if (hide) screen.hiddenIcons.add(effect.getType());
            player.addPotionEffect(icon(effect, !hide));
        }
        if (hide) screen.hiddenIcons.removeIf(type -> !player.hasPotionEffect(type));
    }

    private static PotionEffect icon(PotionEffect effect, boolean icon) {
        return new PotionEffect(effect.getType(), effect.getDuration(), effect.getAmplifier(), effect.isAmbient(), effect.hasParticles(), icon);
    }

    /** 신호기처럼 계속 다시 거는 효과의 아이콘이 깜빡이지 않게 처음부터 숨겨서 걺 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent event) {
        PotionEffect effect = event.getNewEffect();
        if (!(event.getEntity() instanceof Player player) || effect == null || !effect.hasIcon()) return;
        Screen screen = screens.get(player.getUniqueId());
        if (screen == null || !screen.hiddenIcons.contains(effect.getType()) || event.getAction() != EntityPotionEffectEvent.Action.CHANGED) return;
        event.setCancelled(true);
        player.addPotionEffect(icon(effect, false));
    }

    /** 기본 글꼴로 그렸을 때의 폭. HUD가 밀리지 않도록 메시지의 폭만큼 되돌아가는 데 씀 */
    static double width(String legacy) {
        double width = 0;
        boolean bold = false;
        for (int i = 0; i < legacy.length(); ) {
            int code = legacy.codePointAt(i);
            i += Character.charCount(code);
            if (code == '§' && i < legacy.length()) {
                char style = Character.toLowerCase(legacy.charAt(i++));
                if (style == 'l') bold = true;
                else if ("0123456789abcdefrx".indexOf(style) >= 0) bold = false;
                continue;
            }
            Integer icon = SnowImpl.get().pack().iconWidth(code);
            width += (icon != null ? icon : HudView.width(code)) + (bold ? 1 : 0);
        }
        return width;
    }

    // ---- 액션바 ----
    private void actionBar(Player player, Screen screen, long now, Map.Entry<String, Hud.Definition> hud) {
        if (hud == null) {
            if (screen.barText != null) SnowImpl.get().textAdapter().actionBar(player, "");
            screen.barText = null;
            return;
        }
        if (SnowTime.now() < screen.paused) {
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
    public void onQuit(PlayerQuitEvent event) {
        Screen screen = screens.remove(event.getPlayer().getUniqueId());
        if (screen != null) icons(event.getPlayer(), screen, false); // 숨긴 채로 저장되지 않게 함
    }

    public void stop() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Screen screen = screens.remove(player.getUniqueId());
            if (screen == null) continue;
            screen.bars.values().forEach(bar -> bar.bar().remove());
            try {
                if (screen.topBar != null) screen.topBar.remove();
                SnowScheduler.of(plugin).runOwned(player, () -> {
                    closeSidebar(player, screen);
                    icons(player, screen, false);
                });
            } catch (RuntimeException ignored) {
                // 종료 중에는 예약이 거부될 수 있음
            }
        }
        definitions.clear();
    }
}
