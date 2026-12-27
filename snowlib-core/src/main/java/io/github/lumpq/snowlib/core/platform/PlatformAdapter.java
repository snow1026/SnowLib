package io.github.lumpq.snowlib.core.platform;

import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

public interface PlatformAdapter {
    String name();

    SnowScheduler createScheduler(Plugin owner);

    TextAdapter text();

    CommandMap commandMap();

    void unregisterCommand(Command command);

    /** 플레이어가 접속할 때 입력한 서버 주소. 플랫폼이 알려 주지 않으면 null */
    default String virtualHost(Player player) { return null; }

    /** 여러 값을 한 화면에서 입력받는 방법. 서버가 지원하지 않으면 null */
    default FormBridge forms() { return null; }
}
