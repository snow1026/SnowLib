package io.github.lumpq.snowlib.combat;

/**
 * 잠시 행동을 빼앗는 효과입니다. 항목을 정의하지 않고 {@link Combat#control}로 바로 겁니다.
 *
 * <p>이름, 아이콘, 능력치 변화까지 필요하면 {@link io.github.lumpq.snowlib.system.Status}를 정의하세요.
 */
public enum Control {
    /** 이동, 공격, 사용, 기술을 모두 막음 */
    STUN,
    /** 이동만 막음 */
    ROOT,
    /** 기술만 막음 */
    SILENCE,
    /** 공격만 막음 */
    DISARM,
    /** 기절과 같지만 피해를 받으면 깨어남 */
    SLEEP,
    /** 체력을 회복할 수 없음 */
    WOUND;

    /**
     * 이 효과가 행동을 막는지 확인합니다.
     *
     * @param action {@code move}, {@code attack}, {@code interact}, {@code cast}
     * @return 막으면 {@code true}
     */
    public boolean prevents(String action) {
        return switch (this) {
            case STUN, SLEEP -> true;
            case ROOT -> action.equals("move");
            case SILENCE -> action.equals("cast");
            case DISARM -> action.equals("attack");
            case WOUND -> false;
        };
    }
}
