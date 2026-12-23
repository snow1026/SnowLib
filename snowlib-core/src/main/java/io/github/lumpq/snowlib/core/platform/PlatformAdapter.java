package io.github.lumpq.snowlib.core.platform;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.plugin.Plugin;

public interface PlatformAdapter {
    String name();

    SnowScheduler createScheduler(Plugin owner);

    TextAdapter text();

    CommandMap commandMap();

    void unregisterCommand(Command command);
}
