package io.github.lumpq.snowlib.registry;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.action.SnowAction;
import io.github.lumpq.snowlib.action.SnowActionEntry;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * YAML GUI 또는 코드에서 {@code 이름 인자...} 형식의 action을 등록하고 실행하는 전역 registry입니다.
 *
 * <p>action 이름은 플러그인 간 공유되므로 충돌을 피할 수 있는 접두사를 사용하는 것이 좋습니다.
 */
public interface ActionRegistry extends SnowRegistry<SnowActionEntry> {
    /**
     * action callback을 전역 이름으로 등록합니다.
     *
     * @param owner action 소유 플러그인
     * @param name 전역 action 이름
     * @param action 실행할 callback
     * @throws IllegalStateException 다른 플러그인이 이미 같은 이름을 등록한 경우
     */
    void register(Plugin owner, String name, SnowAction action);

    /**
     * 한 줄 action을 이름과 나머지 인자로 나누어 실행합니다.
     * 예: {@code message <green>안녕}, {@code close}.
     *
     * <p>알 수 없는 action과 실행 중 발생한 예외는 {@link ActionContext#owner()}의 로그에 기록되며 호출자에게 던져지지 않습니다.
     *
     * @param line action 이름과 선택 인자로 구성된 문자열
     * @param context 실행에 전달할 player·plugin·GUI click context
     */
    void run(String line, ActionContext context);

    /**
     * 여러 action 줄을 주어진 순서대로 실행합니다.
     *
     * @param lines 실행할 action 목록
     * @param context 모든 action에 전달할 context
     */
    default void run(List<String> lines, ActionContext context) {
        lines.forEach(line -> run(line, context));
    }
}
