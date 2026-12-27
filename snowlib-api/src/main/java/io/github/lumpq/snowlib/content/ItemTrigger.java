package io.github.lumpq.snowlib.content;

import java.util.Locale;
import java.util.Optional;

/** 커스텀 아이템이 반응하는 동작입니다. yml에서는 {@code right-click}처럼 소문자와 {@code -}로 적습니다. */
public enum ItemTrigger {
    /** 들고 오른쪽 클릭. 웅크린 상태의 동작을 따로 정하지 않았으면 웅크려도 실행됩니다. */
    RIGHT_CLICK,
    /** 웅크리고 오른쪽 클릭 */
    SHIFT_RIGHT_CLICK,
    /** 들고 왼쪽 클릭. 웅크린 상태의 동작을 따로 정하지 않았으면 웅크려도 실행됩니다. */
    LEFT_CLICK,
    /** 웅크리고 왼쪽 클릭 */
    SHIFT_LEFT_CLICK,
    /** 들고 엔티티를 직접 때림 */
    HIT,
    /** 들고 엔티티를 죽임 */
    KILL,
    /** 들고 블록을 부숨 */
    BREAK,
    /** 먹거나 마심 */
    CONSUME;

    /**
     * yml에서 쓰는 이름을 반환합니다.
     *
     * @return {@code right-click} 형식의 이름
     */
    public String key() { return name().toLowerCase(Locale.ROOT).replace('_', '-'); }

    /**
     * yml 이름으로 찾습니다.
     *
     * @param key {@code right-click} 형식의 이름; 대소문자를 구분하지 않음
     * @return 해당하는 동작
     */
    public static Optional<ItemTrigger> of(String key) {
        for (ItemTrigger trigger : values()) if (trigger.key().equalsIgnoreCase(key)) return Optional.of(trigger);
        return Optional.empty();
    }
}
