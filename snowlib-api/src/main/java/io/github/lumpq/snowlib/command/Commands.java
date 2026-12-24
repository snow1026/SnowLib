package io.github.lumpq.snowlib.command;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.PermissionDefault;

import java.time.Duration;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 동적 Bukkit 명령어를 선언하는 fluent builder입니다.
 *
 * <p>빌더를 구성한 뒤 {@code SnowRegistry.registerCommand(plugin, builder)}로 등록해야 서버에서 실행됩니다.
 * 하위 명령어는 자신만의 권한·sender 제한·인자·실행 함수를 가질 수 있습니다.
 *
 * <pre>{@code
 * Argument<Player> target = Arguments.player("target");
 * Argument<Integer> amount = Arguments.integer("amount", 1, 64).optional(sender -> 1);
 *
 * SnowRegistry.registerCommand(plugin, Commands.of("coin")
 *         .sub("give", sub -> sub
 *                 .permission("example.coin.give")
 *                 .argument(target)
 *                 .argument(amount)
 *                 .executes(ctx -> give(ctx.get(target), ctx.get(amount)))));
 * }</pre>
 *
 * <p>상위 명령어의 권한과 실행 조건은 하위 명령어에도 적용됩니다. 실행 함수가 없는 명령어를 입력하면 도움말을 표시합니다.
 */
@SuppressWarnings("unused")
public interface Commands {
    /**
     * SnowLibrary 서비스를 통해 명령어 builder를 생성합니다.
     *
     * @param name 등록할 명령어 이름
     * @return 새 명령어 builder
     * @throws IllegalStateException SnowLibrary가 활성화되지 않은 경우
     */
    static Commands of(String name) {
        return SnowProvider.get().command(name);
    }

    /**
     * 소문자로 정규화된 명령어 이름을 반환합니다.
     *
     * @return 명령어 이름
     */
    String name();

    /**
     * 도움말에 표시할 명령어 설명을 지정합니다.
     *
     * @param value 설명
     * @return fluent builder
     */
    Commands description(String value);

    /**
     * 사용법 도움말에 표시할 사용자 정의 형식을 지정합니다.
     *
     * @param value 사용법 문자열
     * @return fluent builder
     */
    Commands usage(String value);

    /**
     * 기본 명령어와 함께 인식할 별칭을 지정합니다.
     *
     * @param values 별칭 목록
     * @return fluent builder
     */
    Commands aliases(String... values);

    /**
     * 명령 실행에 필요한 Bukkit 권한 노드를 지정합니다.
     *
     * @param node 권한 노드
     * @return fluent builder
     */
    Commands permission(String node);

    /**
     * 권한 노드와 해당 노드가 아직 등록되지 않은 경우 사용할 기본 권한 수준을 지정합니다.
     *
     * @param node 권한 노드
     * @param def Bukkit 권한 기본값
     * @return fluent builder
     */
    Commands permission(String node, PermissionDefault def);

    /**
     * 권한이 없어 명령이 거부될 때 실행자에게 보낼 메시지를 지정합니다.
     *
     * @param value 거부 메시지
     * @return fluent builder
     */
    Commands permissionMessage(String value);

    /**
     * 권한과 sender 종류 확인 뒤 추가 실행 조건을 적용합니다.
     *
     * @param test {@code true}이면 실행을 허용하는 predicate
     * @param message 조건을 통과하지 못했을 때 보낼 메시지
     * @return fluent builder
     */
    Commands requires(Predicate<CommandSender> test, String message);

    /**
     * 허용할 sender 종류를 설정합니다. 여러 유형을 지정하면 어느 하나와 일치할 때 허용됩니다.
     *
     * @param types 허용할 sender 유형; 생략하면 제한하지 않음
     * @return fluent builder
     */
    Commands senders(SenderType... types);

    /**
     * 플레이어 sender만 허용하도록 설정합니다.
     *
     * @return fluent builder
     */
    Commands playerOnly();

    /**
     * 콘솔 sender만 허용하도록 설정합니다.
     *
     * @return fluent builder
     */
    Commands consoleOnly();

    /**
     * {@code -name} 형식으로 입력되는 선택형 flag를 등록합니다.
     *
     * @param value flag 이름({@code -} 접두사는 제외)
     * @return fluent builder
     */
    Commands flag(String value);

    /**
     * 같은 명령어 노드의 실행자별 재사용 대기 시간을 지정합니다.
     *
     * @param value 대기 시간; {@link Duration#ZERO}는 제한 없음
     * @return fluent builder
     */
    Commands cooldown(Duration value);

    /**
     * 쿨다운 우회 권한과 실행자별 재사용 대기 시간을 지정합니다.
     *
     * @param value 대기 시간
     * @param bypass 해당 권한이 있는 sender가 우회할 수 있는 노드
     * @return fluent builder
     */
    Commands cooldown(Duration value, String bypass);

    /**
     * 동일한 명령 입력을 제한 시간 안에 한 번 더 요구하는 확인 절차를 설정합니다.
     *
     * @param value 확인 유효 시간
     * @return fluent builder
     */
    Commands confirm(Duration value);

    /**
     * 명령 실행 함수를 비동기 executor에서 실행하도록 지정합니다.
     *
     * <p>실행 함수에서 Bukkit API에 접근해야 하면 적절한 전역·region·entity executor로 전환해야 합니다.
     *
     * @return fluent builder
     */
    Commands async();

    /**
     * 실행 시 Bukkit 명령 방송을 발생시키도록 지정합니다.
     *
     * @return fluent builder
     */
    Commands broadcastToOps();

    /**
     * 기본 도움말 출력을 비활성화합니다.
     *
     * @return fluent builder
     */
    Commands noHelp();

    /**
     * 파싱된 {@link CommandContext}를 받는 실행 함수를 지정합니다.
     *
     * @param value 명령 처리 함수
     * @return fluent builder
     */
    Commands executes(Consumer<CommandContext> value);

    /**
     * 명령어 자동완성 후보를 만드는 함수를 지정합니다.
     *
     * @param value 현재 입력 context에서 후보 문자열 목록을 반환하는 함수
     * @return fluent builder
     */
    Commands suggests(Function<CommandContext, List<String>> value);

    /**
     * 실행 함수에서 발생한 예외를 처리할 함수를 지정합니다. 지정하지 않으면 로그에 기록하고 일반 오류 메시지를 보냅니다.
     * {@link CommandException}은 이 함수로 전달되지 않고 메시지가 실행자에게 바로 표시됩니다.
     *
     * @param value 현재 context와 예외를 받는 handler
     * @return fluent builder
     */
    Commands onError(BiConsumer<CommandContext, Throwable> value);

    /**
     * 파싱할 인자를 선언합니다. greedy 인자는 마지막에, optional 인자는 필수 인자 뒤에 배치해야 합니다.
     * 인자를 하나도 선언하지 않으면 자유 입력을 허용하며 {@link CommandContext#args()}로 읽을 수 있습니다.
     *
     * @param argument 인자 정의
     * @return fluent builder
     * @throws IllegalStateException 인자 순서가 잘못된 경우
     */
    Commands argument(Argument<?> argument);

    /**
     * 하위 명령어를 만들고 설정합니다.
     *
     * @param name 하위 명령어 이름
     * @param setup 하위 명령어의 설정 함수
     * @return fluent builder
     */
    Commands sub(String name, Consumer<Commands> setup);
}
