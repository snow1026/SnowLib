package io.github.lumpq.snowlib.platform.paper;

import io.github.lumpq.snowlib.core.platform.FormBridge;
import io.github.lumpq.snowlib.core.platform.MobWalker;
import io.github.lumpq.snowlib.core.platform.PlatformAdapter;
import io.github.lumpq.snowlib.core.platform.TextAdapter;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.entity.Mob;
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

    /** 생각만 멈추면 마지막으로 걷던 속도가 남아 앞으로 미끄러지므로, 길과 걷는 힘도 없앰 */
    @Override
    public void freeze(Mob mob) {
        mob.getPathfinder().stopPathfinding();
        mob.setAware(false);
        try {
            Object handle = mob.getClass().getMethod("getHandle").invoke(mob);
            for (String name : new String[] {"setXxa", "setYya", "setZza"}) handle.getClass().getMethod(name, float.class).invoke(handle, 0f);
        } catch (ReflectiveOperationException ignored) {
            // 이름이 다른 서버에서는 잠깐 미끄러질 뿐임
        }
    }

    @Override
    public MobWalker walker() { return new PaperWalker(); }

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
    public int virtualPort(Player player) {
        InetSocketAddress address = player.getVirtualHost();
        return address == null || address.getPort() <= 0 ? Bukkit.getPort() : address.getPort();
    }

    @Override
    public boolean serveOnGamePort(java.util.function.Function<String, byte[]> files) {
        try {
            return GamePort.serve(files);
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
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
