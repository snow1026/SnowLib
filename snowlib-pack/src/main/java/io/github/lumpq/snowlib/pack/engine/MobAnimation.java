package io.github.lumpq.snowlib.pack.engine;

import java.util.List;
import java.util.Map;

/**
 * 몹 모델의 움직임 하나.
 *
 * @param length 길이(초)
 * @param tracks 뼈대 번호별 움직임
 */
public record MobAnimation(String name, double length, Loop loop, Map<Integer, Track> tracks) {
    /** 끝까지 재생한 뒤의 동작 */
    public enum Loop { ONCE, HOLD, LOOP }

    /** 값이 앞뒤로 다르면 그 순간에 바로 바뀜 */
    public record Key(double time, double[] before, double[] after, String interpolation) {}

    public record Track(List<Key> rotation, List<Key> position, List<Key> scale) {}

    /** 반복하지 않는 움직임이 끝났는지 */
    public boolean finished(double time) { return loop == Loop.ONCE && time >= length; }

    double clip(double time) {
        if (length <= 0) return 0;
        return loop == Loop.LOOP ? time % length : Math.min(time, length);
    }

    static double[] sample(List<Key> keys, double time, double def) {
        if (keys.isEmpty()) return new double[] {def, def, def};
        if (time < keys.getFirst().time()) return keys.getFirst().before();
        int index = 0;
        while (index + 1 < keys.size() && keys.get(index + 1).time() <= time) index++;
        Key from = keys.get(index);
        if (index + 1 == keys.size() || from.interpolation().equals("step")) return from.after();
        Key to = keys.get(index + 1);
        double t = (time - from.time()) / (to.time() - from.time());
        boolean smooth = from.interpolation().equals("catmullrom") || to.interpolation().equals("catmullrom");
        double[] result = new double[3];
        for (int i = 0; i < 3; i++) {
            double a = from.after()[i];
            double b = to.before()[i];
            if (smooth) {
                double previous = index > 0 ? keys.get(index - 1).after()[i] : a;
                double next = index + 2 < keys.size() ? keys.get(index + 2).before()[i] : b;
                result[i] = 0.5 * (2 * a + (b - previous) * t + (2 * previous - 5 * a + 4 * b - next) * t * t
                        + (3 * a - previous - 3 * b + next) * t * t * t);
            } else {
                result[i] = a + (b - a) * t;
            }
        }
        return result;
    }
}
