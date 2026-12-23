package io.github.lumpq.snowlib.command;

import org.bukkit.command.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.function.Predicate;

/** 명령 실행을 허용할 sender 분류입니다. */
public enum SenderType {
    /** 플레이어 sender */
    PLAYER(s -> s instanceof Player),
    /** 플레이어가 아닌 엔티티 sender */
    ENTITY(s -> s instanceof Entity && !(s instanceof Player)),
    /** 로컬 콘솔 */
    CONSOLE(s -> s instanceof ConsoleCommandSender),
    /** 원격 콘솔 */
    REMOTE(s -> s instanceof RemoteConsoleCommandSender),
    /** 명령 블록 */
    BLOCK(s -> s instanceof BlockCommandSender),
    /** proxy가 전달한 sender */
    PROXIED(s -> s instanceof ProxiedCommandSender);

    private final Predicate<CommandSender> test;

    SenderType(Predicate<CommandSender> test) {
        this.test = test;
    }

    /**
     * sender가 이 유형에 해당하는지 확인합니다.
     *
     * @param sender 검사할 Bukkit sender
     * @return 유형이 일치하면 {@code true}
     */
    public boolean matches(CommandSender sender) {
        return test.test(sender);
    }
}
