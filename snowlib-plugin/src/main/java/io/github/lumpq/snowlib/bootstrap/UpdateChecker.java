package io.github.lumpq.snowlib.bootstrap;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

/** GitHub의 최신 정식 릴리스가 현재 버전보다 높으면 콘솔과 관리자에게 알림. 서버 정보는 보내지 않음 */
final class UpdateChecker implements Listener {
    static final URI LATEST = URI.create("https://api.github.com/repos/snow1026/SnowLib/releases/latest");
    private static final String PERMISSION = "snowlib.admin";
    private static final long TICKS_PER_HOUR = 72_000;
    private static final Pattern VERSION = Pattern.compile("v?(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(-.+)?");

    /** @param url 내려받을 페이지 */
    record Release(String version, String url) {}

    private final Plugin plugin;
    private final URI source;
    private final String current;
    private volatile Release available;

    UpdateChecker(Plugin plugin, URI source, String current) {
        this.plugin = plugin;
        this.source = source;
        this.current = current;
    }

    void start(SnowConfig config) {
        if (!config.getBoolean("update-check.enabled", true)) return;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        long period = Math.max(1, config.getInt("update-check.interval-hours", 12)) * TICKS_PER_HOUR;
        SnowScheduler.of(plugin).async().runTimer(1, period, task -> check());
    }

    /** 새 버전이 있으면 그 정보, 없으면 null */
    Release available() { return available; }

    private void check() {
        try {
            Release latest = fetch();
            if (latest == null || !isNewer(latest.version(), current)) return;
            Release known = available;
            available = latest;
            if (known != null && known.version().equals(latest.version())) return; // 같은 버전은 한 번만 알림
            plugin.getLogger().warning("새 버전 " + latest.version() + "이(가) 나왔습니다. 현재 " + current + "을(를) 사용 중입니다: " + latest.url());
            SnowScheduler.of(plugin).global().run(() -> Bukkit.getOnlinePlayers().forEach(this::tell));
        } catch (IOException | RuntimeException e) { // 인터넷이 막힌 서버에서도 문제없이 동작해야 함
            plugin.getLogger().fine("새 버전을 확인하지 못했습니다: " + e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 아직 정식 릴리스가 없으면 null */
    Release fetch() throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()) {
            HttpRequest request = HttpRequest.newBuilder(source).timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/vnd.github+json").header("User-Agent", "SnowLibrary-UpdateChecker").build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) return null;
            if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
            JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
            String url = release.get("html_url").getAsString();
            if (!url.startsWith("https://github.com/")) throw new IOException("예상하지 못한 주소: " + url);
            return new Release(release.get("tag_name").getAsString().replaceFirst("^v", ""), url);
        }
    }

    /** 1.0.1-SNAPSHOT처럼 뒤에 붙은 이름이 있으면 같은 번호의 정식 버전보다 낮음 */
    static boolean isNewer(String latest, String current) {
        Matcher a = VERSION.matcher(latest);
        Matcher b = VERSION.matcher(current);
        if (!a.matches() || !b.matches()) return false;
        for (int i = 1; i <= 3; i++) {
            int result = Integer.compare(number(a.group(i)), number(b.group(i)));
            if (result != 0) return result > 0;
        }
        return a.group(4) == null && b.group(4) != null;
    }

    private static int number(String text) { return text == null ? 0 : Integer.parseInt(text); }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (available == null) return;
        Player player = event.getPlayer();
        SnowScheduler.of(plugin).entity(player).runLater(40, () -> tell(player)); // 접속 메시지에 묻히지 않게 조금 뒤에 보냄
    }

    private void tell(Player player) {
        Release release = available;
        if (release == null || !player.hasPermission(PERMISSION)) return;
        SnowText.of("<yellow>[SnowLibrary] 새 버전 <white><latest></white>이 나왔습니다. <gray>(현재 <current>)").with("latest", release.version())
                .with("current", current).send(player);
        SnowText.of("<aqua><click:open_url:'<url>'><url></click>").with("url", release.url()).send(player);
    }
}
