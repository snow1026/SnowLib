package io.github.lumpq.snowlib.command;

import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * 명령어 입력을 타입화된 값으로 변환하는 인자 정의입니다.
 *
 * @param name context에서 이 인자 값을 조회할 때 사용하는 이름
 * @param width 소비할 공백 구분 토큰 수; {@code 0}이면 남은 입력 전체를 소비
 * @param parser sender와 원시 입력을 값으로 바꾸는 parser; 거부 시 {@link CommandException}을 던질 수 있음
 * @param suggester 현재 명령 context에 대한 자동완성 후보 공급자
 * @param isOptional 입력 생략을 허용하는지 여부
 * @param fallback 생략된 optional 인자의 기본값 공급자; {@code null}이면 context 값도 설정되지 않음
 * @param <T> parser가 반환하는 값의 타입
 */
public record Argument<T>(
        String name,
        int width,
        BiFunction<CommandSender, String, T> parser,
        Function<CommandContext, List<String>> suggester,
        boolean isOptional,
        Function<CommandSender, T> fallback) {

    /**
     * 입력 생략을 허용합니다. 기본 공급자가 없으므로 생략 시 context 값은 {@code null}입니다.
     *
     * @return optional 속성이 설정된 새 인자 정의
     */
    public Argument<T> optional() {
        return new Argument<>(name, width, parser, suggester, true, fallback);
    }

    /**
     * 입력 생략을 허용하고 sender별 기본값 공급자를 지정합니다.
     *
     * @param value 생략된 인자의 기본값 공급자
     * @return optional 속성과 fallback이 설정된 새 인자 정의
     */
    public Argument<T> optional(Function<CommandSender, T> value) {
        return new Argument<>(name, width, parser, suggester, true, value);
    }

    /**
     * 기본 자동완성 후보 공급자를 교체합니다.
     *
     * @param value 후보 문자열을 반환하는 함수
     * @return 새 자동완성 공급자가 적용된 인자 정의
     */
    public Argument<T> suggests(Function<CommandContext, List<String>> value) {
        return new Argument<>(name, width, parser, value, isOptional, fallback);
    }
}
