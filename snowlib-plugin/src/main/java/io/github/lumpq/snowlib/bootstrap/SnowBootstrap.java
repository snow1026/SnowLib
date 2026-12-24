package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.Platform;
import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.platform.PlatformAdapter;
import io.github.lumpq.snowlib.core.platform.PlatformLoader;
import io.github.lumpq.snowlib.core.version.VersionBridge;
import io.github.lumpq.snowlib.core.version.VersionLoader;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Locale;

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
        BuiltinActions.register(plugin);
        BuiltinPlaceholders.register(plugin);
        AdminCommand.register(plugin);
        snow.pack().start();
        plugin.getLogger().info("Platform: " + platform.name());
    }

    public void disable() {
        if (snow != null) snow.shutdown();
        SnowProvider.set(null);
    }
}
