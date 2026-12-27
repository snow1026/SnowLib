package io.github.lumpq.snowlib.platform.paper;

import io.github.lumpq.snowlib.core.platform.FormBridge;
import io.github.lumpq.snowlib.core.platform.PlatformAdapter;
import io.github.lumpq.snowlib.core.platform.TextAdapter;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Map;

@SuppressWarnings("unused")
public class PaperAdapter implements PlatformAdapter {
    private final TextAdapter text = new PaperTextAdapter();
    private final FormBridge forms = loadForms();

    @Override
    public String name() { return "paper"; }

    @Override
    public SnowScheduler createScheduler(Plugin owner) {
        return new PaperScheduler(owner);
    }

    @Override
    public TextAdapter text() { return text; }

    @Override
    public FormBridge forms() { return forms; }

    /** Dialog API는 1.21.7부터 있어 그보다 낮은 서버에서는 클래스를 불러오지 않음 */
    private static FormBridge loadForms() {
        try {
            Class.forName("io.papermc.paper.dialog.Dialog", false, PaperAdapter.class.getClassLoader());
            return (FormBridge) Class.forName("io.github.lumpq.snowlib.platform.dialog.PaperDialogs").getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    @Override
    public String virtualHost(Player player) {
        InetSocketAddress address = player.getVirtualHost();
        return address == null ? null : address.getHostString();
    }

    @Override
    public CommandMap commandMap() {
        return Bukkit.getCommandMap();
    }

    @Override
    public void unregisterCommand(Command command) {
        Map<String, Command> known = commandMap().getKnownCommands();
        for (String key : new ArrayList<>(known.keySet())) {
            if (known.get(key) == command) {
                known.remove(key);
            }
        }
        command.unregister(commandMap());
    }
}
