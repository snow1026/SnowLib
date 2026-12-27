package io.github.lumpq.snowlib.system;

/** yml이나 코드로 정의한 항목 하나를 가리킵니다. 설정을 다시 읽어도 같은 객체를 계속 쓸 수 있습니다. */
public interface SnowEntry {
    /** {@return {@code snowlib:이름} 형식의 전체 ID} */
    String id();

    /** {@return 지금 정의되어 있는지; 정의되지 않은 항목의 다른 메서드를 부르면 {@link IllegalStateException}이 발생함} */
    boolean exists();

    /** {@return 화면에 보일 이름(MiniMessage); 정하지 않았으면 ID의 이름 부분} */
    String displayName();
}
