package io.github.lumpq.snowlib;

import io.github.lumpq.snowlib.bootstrap.SnowBootstrap;
import org.bukkit.plugin.java.JavaPlugin;

public class SnowLibrary extends JavaPlugin {
    private final SnowBootstrap bootstrap = new SnowBootstrap(this);

    @Override
    public void onLoad() {
        io.github.lumpq.snowlib.core.hook.Hooks.load(getLogger());
    }

    @Override
    public void onEnable() {
        bootstrap.enable();
    }

    @Override
    public void onDisable() {
        bootstrap.disable();
    }
}
