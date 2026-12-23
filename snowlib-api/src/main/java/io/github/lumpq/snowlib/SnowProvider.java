package io.github.lumpq.snowlib;

/**
 * SnowLibrary 서비스 인스턴스를 보관하는 내부 연결 지점입니다.
 *
 * <p>플러그인 개발자는 직접 {@link #set(Snow)}을 호출하지 말고, 공개 진입점인
 * {@link Snow#get()}을 사용하세요. 서비스가 설정되기 전이나 해제된 뒤의 조회는 실패합니다.
 */
public final class SnowProvider {
    private static Snow snow;

    private SnowProvider() {}

    /**
     * 현재 설치된 SnowLibrary 서비스 인스턴스를 조회합니다.
     *
     * @return 현재 서비스
     * @throws IllegalStateException 서비스가 아직 설정되지 않은 경우
     */
    public static Snow get() {
        if (snow == null) {
            throw new IllegalStateException("SnowLibrary가 활성화되지 않았습니다. plugin.yml의 depend를 확인하세요.");
        }
        return snow;
    }

    /**
     * 라이브러리 bootstrap에서 서비스 인스턴스를 설정하거나 해제합니다.
     *
     * @param value 활성화 시 사용할 서비스; 종료 시 {@code null}
     */
    public static void set(Snow value) {
        snow = value;
    }
}
