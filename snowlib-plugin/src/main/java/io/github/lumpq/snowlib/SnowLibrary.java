package io.github.lumpq.snowlib;

import io.github.lumpq.snowlib.bootstrap.SnowBootstrap;
import org.bukkit.plugin.java.JavaPlugin;

public final class SnowLibrary extends JavaPlugin {
    private final SnowBootstrap bootstrap = new SnowBootstrap(this);

    @Override
    public void onEnable() {
        bootstrap.enable();
    }

    @Override
    public void onDisable() {
        bootstrap.disable();
    }
}
