package io.github.lumpq.snowlib.system;

import java.time.Duration;
import java.util.List;

/** 새로운 종류의 효과나 대상을 만들 때 yml에 적은 설정을 읽는 객체입니다. 잘못된 값은 {@link IllegalArgumentException}으로 알리면 콘솔에 이유가 표시됩니다. */
public interface Settings {
    /**
     * 설정이 있는지 확인합니다.
     *
     * @param key 이름
     * @return 적혀 있으면 {@code true}
     */
    boolean has(String key);

    /**
     * 적힌 값을 그대로 가져옵니다.
     *
     * @param key 이름
     * @return 값; 없으면 {@code null}
     */
    Object raw(String key);

    /**
     * 글을 읽습니다.
     *
     * @param key 이름
     * @param def 없을 때의 값
     * @return 글
     */
    String text(String key, String def);

    /**
     * 반드시 적어야 하는 글을 읽습니다.
     *
     * @param key 이름
     * @return 글
     * @throws IllegalArgumentException 적지 않은 경우
     */
    String required(String key);

    /**
     * 글 목록을 읽습니다. 하나만 적어도 됩니다.
     *
     * @param key 이름
     * @return 목록; 없으면 빈 목록
     */
    List<String> texts(String key);

    /**
     * 숫자나 수식을 읽습니다.
     *
     * @param key 이름
     * @param def 없을 때의 수식
     * @return 수식
     */
    Formula number(String key, String def);

    /**
     * 참거짓을 읽습니다.
     *
     * @param key 이름
     * @param def 없을 때의 값
     * @return 값
     */
    boolean flag(String key, boolean def);

    /**
     * 시간을 읽습니다. 숫자는 초 단위입니다.
     *
     * @param key 이름
     * @param def 없을 때의 값
     * @return 시간
     */
    Duration duration(String key, Duration def);

    /**
     * 효과 목록을 읽습니다. 액션 한 줄, 효과 설정, 코드로 만든 효과를 섞어 적을 수 있습니다.
     *
     * @param key 이름
     * @return 차례로 실행하는 효과; 없으면 아무 일도 하지 않는 효과
     */
    Effect effects(String key);

    /**
     * 대상 설정을 읽습니다.
     *
     * @param key 이름
     * @param def 없을 때의 값
     * @return 대상을 고르는 함수
     */
    Targeter targets(String key, Targeter def);
}
