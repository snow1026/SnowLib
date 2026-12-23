package io.github.lumpq.snowlib.platform.spigot;

import io.github.lumpq.snowlib.core.platform.PlatformAdapter;
import io.github.lumpq.snowlib.core.platform.TextAdapter;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.util.Map;

@SuppressWarnings("unused")
public final class SpigotAdapter implements PlatformAdapter {
    private final TextAdapter text = new SpigotTextAdapter();

    @Override
    public String name() { return "spigot"; }

    @Override
    public SnowScheduler createScheduler(Plugin owner) {
        return new SpigotScheduler(owner);
    }

    @Override
    public TextAdapter text() { return text; }

    @Override
    public CommandMap commandMap() {
        try {
            Object server = Bukkit.getServer();
            return (CommandMap) server.getClass().getMethod("getCommandMap").invoke(server);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("CommandMap 접근 실패", e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void unregisterCommand(Command command) {
        CommandMap map = commandMap();
        try {
            Field field = SimpleCommandMap.class.getDeclaredField("knownCommands");
            field.setAccessible(true);
            ((Map<String, Command>) field.get(map)).values().removeIf(c -> c == command);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("커맨드 해제 실패", e);
        }
        command.unregister(map);
    }
}
