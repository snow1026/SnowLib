package io.github.lumpq.snowlib.action;

/** YAML action 이름에 연결되는 실행 callback입니다. */
@FunctionalInterface
public interface SnowAction {
    /**
     * 액션을 실행합니다.
     *
     * @param context 호출 player, plugin, 선택적 GUI click 정보
     * @param args 액션 이름 뒤에 남은 문자열; 인자가 없으면 빈 문자열
     */
    void run(ActionContext context, String args);
}
