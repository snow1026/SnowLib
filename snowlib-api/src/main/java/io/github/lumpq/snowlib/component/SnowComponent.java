package io.github.lumpq.snowlib.component;

import org.bukkit.command.CommandSender;

/**
 * 텍스트·아이템·GUI 빌더가 공유하는 타입화 계약입니다.
 *
 * <p>{@code S}는 fluent 호출의 반환 타입이며 {@code R}은 {@link #build(CommandSender)}가 생성하는
 * 결과 타입입니다. 구현체의 변수 치환은 context를 받아 결과를 만들 때 적용됩니다.
 *
 * @param <S> fluent builder의 구체 타입
 * @param <R> builder가 생성하는 결과 타입
 */
@SuppressWarnings("unused")
public interface SnowComponent<S extends SnowComponent<S, R>, R> {
    /**
     * {@code <key>} 변수에 일반 텍스트 값을 지정합니다.
     *
     * <p>구현체는 이 값을 MiniMessage 태그로 해석하지 않도록 이스케이프해야 합니다.
     *
     * @param key 치환할 변수 이름
     * @param value 삽입할 값
     * @return fluent 결과; {@code SnowText}는 새 객체를, 아이템과 GUI는 같은 객체를 반환하므로 항상 반환값을 사용하세요
     */
    S with(String key, Object value);

    /**
     * {@code <key>} 변수에 MiniMessage로 해석할 문자열을 지정합니다.
     *
     * <p>값이 태그로 평가되므로 사용자 입력처럼 신뢰할 수 없는 문자열에는 {@link #with(String, Object)}를 사용하세요.
     *
     * @param key 치환할 변수 이름
     * @param mini 해석할 MiniMessage 조각
     * @return fluent 빌더
     */
    S raw(String key, String mini);

    /**
     * 지정된 sender를 기준으로 변수·치환자를 적용해 결과물을 생성합니다.
     *
     * @param context 플레이어별 값 계산에 사용하는 sender; 필요하지 않으면 {@code null}
     * @return 완성된 결과물
     */
    R build(CommandSender context);

    /**
     * context 없이 결과물을 생성합니다. context별 치환자를 사용하는 구현에서는 context가 {@code null}입니다.
     *
     * @return 완성된 결과물
     */
    default R build() {
        return build(null);
    }

    /**
     * 현재 빌더 설정을 복제합니다.
     *
     * @return 현재 객체의 구성 상태를 복사한 빌더
     */
    S copy();
}
