package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.Platform;
import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.ContentImpl;
import io.github.lumpq.snowlib.core.editor.WebEditor;
import io.github.lumpq.snowlib.core.ledger.LedgerImpl;
import io.github.lumpq.snowlib.core.network.NetworkImpl;
import io.github.lumpq.snowlib.core.network.PlayerSync;
import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.core.platform.PlatformAdapter;
import io.github.lumpq.snowlib.core.platform.PlatformLoader;
import io.github.lumpq.snowlib.core.reload.AutoReload;
import io.github.lumpq.snowlib.core.system.Systems;
import io.github.lumpq.snowlib.core.text.Languages;
import io.github.lumpq.snowlib.core.version.VersionBridge;
import io.github.lumpq.snowlib.core.version.VersionLoader;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;

/** 플랫폼 감지, 서비스 생성, 리스너 등록 */
public final class SnowBootstrap {
    private final JavaPlugin plugin;
    private SnowImpl snow;

    public SnowBootstrap(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        PlatformAdapter platform = PlatformLoader.load();
        Platform type = Platform.valueOf(platform.name().toUpperCase(Locale.ROOT));
        VersionBridge bridge = VersionLoader.load(MinecraftVersion.current(), type, plugin.getLogger());
        snow = new SnowImpl(plugin, platform, bridge);
        SnowProvider.set(snow);
        var events = plugin.getServer().getPluginManager();
        events.registerEvents(snow, plugin);
        events.registerEvents(snow.guiManager(), plugin);
        events.registerEvents(snow.inputs(), plugin);
        BuiltinActions.register(plugin);
        MobActions.register(plugin);
        BuiltinPlaceholders.register(plugin);
        SnowConfig config = SnowConfig.of(plugin, "config.yml")
                .defaults("debug", false, "켜질 때 모든 기능의 점검 결과를 자세히 표시. false면 요약과 실패한 항목만 표시")
                .defaults("startup-check", true, "켜질 때 기능 점검을 할지 여부. /snowlib debug로 언제든 다시 할 수 있음")
                .defaults("update-check.enabled", true, "GitHub에서 새 버전을 확인해 콘솔과 관리자(snowlib.admin)에게 알림")
                .defaults("update-check.interval-hours", 12);
        ContentImpl.defaults(config);
        Languages.defaults(config);
        AutoReload.defaults(config);
        WebEditor.defaults(config);
        Systems.defaults(config);
        NetworkImpl.defaults(config);
        LedgerImpl.defaults(config);
        PerfImpl.defaults(config);
        config.load(); // 리소스팩 설정은 아래의 pack().start가 더해 다시 저장함
        UpdateChecker updates = new UpdateChecker(plugin, UpdateChecker.LATEST, plugin.getDescription().getVersion());
        AdminCommand.register(plugin, updates);
        snow.perf().start(config);
        snow.network().start(config); // 플레이어 데이터를 열기 전에
        snow.hooks().start();
        snow.languages().start(config); // 아래에서 읽는 yml이 번역을 쓸 수 있음
        snow.pack().start(config);
        snow.combat().start(); // 마지막 공격자를 먼저 기록해야 맞았을 때의 기술이 읽을 수 있음
        snow.brains().start();
        snow.ledger().start(config);
        snow.systems().start(config); // yml을 읽기 전에 켤지 정해야 함
        PlayerSync.start(plugin, snow.network(), config);
        snow.content().start(config);
        snow.systems().ready();

        snow.editor().configure(config);
        snow.reloader().start(config);
        updates.start(config);
        // 다른 플러그인이 켜지고 첫 리소스팩 빌드가 끝날 시간을 준 뒤 점검
        if (config.getBoolean("startup-check", true)) {
            SnowScheduler.of(plugin).global().runLater(60, () -> Diagnostics.run(plugin, updates, results -> log(results, config.getBoolean("debug", false))));
        }
        plugin.getLogger().info("Platform: " + platform.name());
    }

    private void log(List<Diagnostics.Result> results, boolean debug) {
        plugin.getLogger().info(Diagnostics.summary(results));
        for (Diagnostics.Result result : results) {
            String line = result.name() + ": " + result.detail();
            if (result.status() == Diagnostics.Status.FAIL) plugin.getLogger().log(Level.WARNING, "[실패] " + line, result.error());
            else if (debug) plugin.getLogger().info((result.status() == Diagnostics.Status.OK ? "[정상] " : "[해당 없음] ") + line);
        }
    }

    public void disable() {
        if (snow != null) snow.shutdown();
        SnowProvider.set(null);
    }
}
