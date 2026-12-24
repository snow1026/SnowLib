package io.github.lumpq.snowlib.command;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;

/**
 * 명령 실행 또는 자동완성 계산에 전달되는 입력·파싱 결과의 스냅샷입니다.
 *
 * @param sender 명령을 호출한 Bukkit sender
 * @param label 실제로 입력된 명령어 label 또는 alias
 * @param args flag를 제외한 파싱 대상 토큰
 * @param values 선언된 {@link Argument} 이름과 파싱 결과의 대응
 * @param flags 입력된 flag 이름 집합({@code -} 제외)
 * @param targetLocation 자동완성 시 Bukkit이 제공할 수 있는 조준 위치; 없는 경우 {@code null}
 */
@SuppressWarnings("unused")
public record CommandContext(
        CommandSender sender,
        String label,
        String[] args,
        Map<String, Object> values,
        Set<String> flags,
        Location targetLocation) {

    /**
     * sender를 플레이어로 반환합니다.
     *
     * @return sender가 Player이면 해당 객체, 아니면 {@code null}
     */
    public Player player() {
        return sender instanceof Player p ? p : null;
    }

    /**
     * sender의 기본 위치를 반환합니다.
     *
     * @return sender가 위치를 제공하면 그 위치, 그렇지 않으면 {@code null}
     */
    public Location location() {
        return locationOf(sender);
    }

    static Location locationOf(CommandSender sender) {
        if (sender instanceof Entity e) return e.getLocation();
        if (sender instanceof BlockCommandSender b) return b.getBlock().getLocation();
        return null;
    }

    /**
     * 인자 정의의 이름에 저장된 파싱 값을 반환합니다.
     *
     * @param argument 파싱에 사용한 인자 정의
     * @param <T> 예상 값 타입
     * @return 값; optional 인자가 기본값 없이 생략되었거나 자동완성 중 아직 파싱되지 않았다면 {@code null}
     */
    @SuppressWarnings("unchecked")
    public <T> T get(Argument<T> argument) {
        return (T) values.get(argument.name());
    }

    /**
     * 지정 flag가 현재 입력에 포함되었는지 확인합니다.
     *
     * @param flag flag 이름({@code -} 접두사 제외)
     * @return flag가 입력되었으면 {@code true}
     */
    public boolean has(String flag) {
        return flags.contains(flag);
    }

    /**
     * 파싱 대상으로 보관된 원시 토큰 수를 반환합니다.
     *
     * @return flag를 제외한 토큰 수
     */
    public int size() {
        return args.length;
    }

    /**
     * 지정 인덱스의 원시 토큰을 반환합니다.
     *
     * @param index 0부터 시작하는 토큰 인덱스
     * @return 해당 토큰 또는 인덱스가 범위를 벗어난 경우 {@code null}
     */
    public String arg(int index) {
        return index >= 0 && index < args.length ? args[index] : null;
    }

    /**
     * 지정 인덱스부터 나머지 원시 토큰을 공백으로 결합합니다.
     *
     * @param from 시작 토큰 인덱스
     * @return 결합된 문자열; 시작 인덱스가 끝을 넘으면 빈 문자열
     */
    public String join(int from) {
        return from >= args.length ? "" : String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    /**
     * sender에게 {@code &} 색 코드를 처리한 메시지를 보냅니다. MiniMessage와 placeholder는 처리하지 않으므로
     * 필요하면 {@code SnowText.of(...).send(context.sender())}를 사용하세요.
     *
     * @param message 전송할 문자열
     */
    public void reply(String message) {
        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', message));
    }
}
