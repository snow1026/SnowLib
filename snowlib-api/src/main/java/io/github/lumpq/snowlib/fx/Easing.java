package io.github.lumpq.snowlib.fx;

import java.util.function.DoubleUnaryOperator;

/**
 * 움직임의 빠르기를 바꾸는 함수입니다. 0~1의 진행도를 넣으면 바뀐 진행도가 나옵니다.
 *
 * <pre>{@code
 * double y = Maths.lerp(0, 5, Easing.OUT_BACK.at(progress));
 * }</pre>
 */
public enum Easing {
    /** 일정한 빠르기 */
    LINEAR(t -> t),
    /** 천천히 시작 */
    IN(t -> t * t),
    /** 천천히 끝 */
    OUT(t -> 1 - (1 - t) * (1 - t)),
    /** 천천히 시작하고 천천히 끝 */
    IN_OUT(t -> t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2),
    /** 아주 천천히 시작 */
    IN_CUBIC(t -> t * t * t),
    /** 아주 천천히 끝 */
    OUT_CUBIC(t -> 1 - Math.pow(1 - t, 3)),
    /** 뒤로 당겼다가 출발 */
    IN_BACK(t -> 2.70158 * t * t * t - 1.70158 * t * t),
    /** 살짝 지나쳤다가 돌아옴 */
    OUT_BACK(t -> 1 + 2.70158 * Math.pow(t - 1, 3) + 1.70158 * Math.pow(t - 1, 2)),
    /** 용수철처럼 흔들리며 멈춤 */
    OUT_ELASTIC(t -> t <= 0 ? 0 : t >= 1 ? 1 : Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * 2 * Math.PI / 3) + 1),
    /** 바닥에 튕기며 멈춤 */
    OUT_BOUNCE(Easing::bounce);

    private final DoubleUnaryOperator function;

    Easing(DoubleUnaryOperator function) {
        this.function = function;
    }

    /**
     * 진행도를 바꿉니다.
     *
     * @param progress 0~1. 벗어난 값은 제한함
     * @return 바뀐 진행도. 종류에 따라 0보다 작거나 1보다 클 수 있음
     */
    public double at(double progress) { return function.applyAsDouble(Math.clamp(progress, 0, 1)); }

    private static double bounce(double t) {
        double n = 7.5625;
        double d = 2.75;
        if (t < 1 / d) return n * t * t;
        if (t < 2 / d) return n * (t -= 1.5 / d) * t + 0.75;
        if (t < 2.5 / d) return n * (t -= 2.25 / d) * t + 0.9375;
        return n * (t -= 2.625 / d) * t + 0.984375;
    }
}
