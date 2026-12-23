package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.platform.PlatformAdapter;
import io.github.lumpq.snowlib.core.platform.PlatformLoader;
import org.bukkit.plugin.java.JavaPlugin;

/** 플랫폼 감지, 서비스 생성, 리스너 등록 */
public final class SnowBootstrap {
    private final JavaPlugin plugin;
    private SnowImpl snow;

    public SnowBootstrap(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        PlatformAdapter platform = PlatformLoader.load();
        snow = new SnowImpl(platform);
        SnowProvider.set(snow);
        var events = plugin.getServer().getPluginManager();
        events.registerEvents(snow, plugin);
        events.registerEvents(snow.guiManager(), plugin);
        BuiltinActions.register(plugin);
        BuiltinPlaceholders.register(plugin);
        AdminCommand.register(plugin);
        plugin.getLogger().info("Platform: " + platform.name());
    }

    public void disable() {
        if (snow != null) snow.shutdown();
        SnowProvider.set(null);
    }
}
