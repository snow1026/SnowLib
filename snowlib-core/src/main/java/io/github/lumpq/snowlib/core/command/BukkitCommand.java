package io.github.lumpq.snowlib.core.command;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NonNull;

import java.util.List;

public final class BukkitCommand extends Command implements PluginIdentifiableCommand {
    private final Plugin owner;
    private final CommandsImpl commands;
    private final CommandEngine engine;

    BukkitCommand(Plugin owner, CommandsImpl commands, CommandEngine engine) {
        super(commands.name(), commands.description(), commands.usage() != null ? commands.usage() : "/" + commands.name(), commands.aliases());
        this.owner = owner;
        this.commands = commands;
        this.engine = engine;
        setPermission(commands.permission());
    }

    @Override
    public @NonNull Plugin getPlugin() {
        return owner;
    }

    @Override
    public boolean execute(@NonNull CommandSender sender, @NonNull String label, @NonNull String @NonNull [] args) {
        if (owner.isEnabled()) {
            engine.execute(sender, label, args);
        }
        return true;
    }

    @Override
    public @NonNull List<String> tabComplete(@NonNull CommandSender sender, @NonNull String alias, @NonNull String @NonNull [] args) {
        return tabComplete(sender, alias, args, null);
    }

    @Override
    public @NonNull List<String> tabComplete(@NonNull CommandSender sender, @NonNull String alias, @NonNull String @NonNull [] args, Location location) {
        return CommandCompleter.complete(engine, commands, sender, alias, args, location);
    }
}
