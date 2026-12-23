package io.github.lumpq.snowlib.core.command;

import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.core.platform.PlatformAdapter;
import io.github.lumpq.snowlib.core.registry.BaseRegistry;
import io.github.lumpq.snowlib.registry.CommandRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

@SuppressWarnings("unused")
public final class CommandRegistryImpl extends BaseRegistry<Commands> implements CommandRegistry {
    private final PlatformAdapter platform;
    private final Function<Plugin, SnowScheduler> schedulers;
    private final Map<String, Command> bukkitCommands = new ConcurrentHashMap<>();
    private final Map<Plugin, List<Permission>> permissions = new ConcurrentHashMap<>();

    public CommandRegistryImpl(PlatformAdapter platform, Function<Plugin, SnowScheduler> schedulers) {
        super("command", Commands.class, Commands::name, true);
        this.platform = platform;
        this.schedulers = schedulers;
    }

    @Override
    public boolean unregister(Plugin owner, String name) {
        return unregister(qualify(owner, name));
    }

    @Override
    public Optional<Commands> get(Plugin owner, String name) {
        return get(qualify(owner, name));
    }

    @Override
    protected void added(Plugin owner, String key, Commands value) {
        CommandsImpl root = (CommandsImpl) value;
        addPermissions(owner, root);
        CommandEngine engine = new CommandEngine(owner, schedulers.apply(owner), root);
        Command command = new BukkitCommand(owner, root, engine);
        platform.commandMap().register(owner.getName().toLowerCase(Locale.ROOT), command);
        bukkitCommands.put(key, command);
    }

    @Override
    protected void removed(String key, Commands value) {
        Command command = bukkitCommands.remove(key);
        if (command != null) platform.unregisterCommand(command);
    }

    @Override
    public void releaseAll(Plugin owner) {
        super.releaseAll(owner);
        List<Permission> added = permissions.remove(owner);
        if (added != null) added.forEach(Bukkit.getPluginManager()::removePermission);
    }

    private void addPermissions(Plugin owner, CommandsImpl node) {
        String name = node.permission();
        if (name != null && node.permissionDefault() != null
                && Bukkit.getPluginManager().getPermission(name) == null) {
            Permission permission = new Permission(name, node.permissionDefault());
            Bukkit.getPluginManager().addPermission(permission);
            permissions.computeIfAbsent(owner, k -> new ArrayList<>()).add(permission);
        }
        node.subs().forEach(sub -> addPermissions(owner, sub));
    }
}
