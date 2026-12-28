package io.github.lumpq.snowlib.ai;

/**
 * 탈것에 탄 플레이어가 누르고 있는 키입니다.
 *
 * @param forward 앞으로 1, 뒤로 -1
 * @param side 왼쪽 1, 오른쪽 -1
 * @param jump 점프 키
 * @param sprint 달리기 키; 1.21.2보다 낮은 서버에서는 언제나 {@code false}
 */
public record RiderInput(double forward, double side, boolean jump, boolean sprint) {
    /** 아무 키도 누르지 않았습니다. */
    public static final RiderInput NONE = new RiderInput(0, 0, false, false);
}
