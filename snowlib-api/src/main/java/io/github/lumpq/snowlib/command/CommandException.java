package io.github.lumpq.snowlib.command;

/**
 * 명령 입력 오류 또는 의도된 사용자 오류를 보고하는 예외입니다.
 *
 * <p>명령 parser나 실행 함수에서 던지면 stack trace 없이 메시지를 실행자에게 전달합니다.
 */
public class CommandException extends RuntimeException {
    /**
     * 사용자에게 표시할 메시지로 의도된 명령 오류를 생성합니다.
     *
     * @param message 실행자에게 표시할 오류 메시지
     */
    public CommandException(String message) {
        super(message, null, false, false);
    }
}
