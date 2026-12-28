package io.github.lumpq.snowlib.math;

/**
 * 이길 확률을 바탕으로 점수를 주고받는 Elo 방식의 실력 점수입니다.
 *
 * <pre>{@code
 * double change = Rating.change(winner, loser, 1, 32);
 * winner += change;
 * loser -= change;
 * }</pre>
 */
public final class Rating {
    private Rating() {}

    /**
     * 이길 확률을 예상합니다.
     *
     * @param mine 내 점수
     * @param opponent 상대 점수
     * @return 0~1. 점수가 같으면 0.5, 400점 높으면 약 0.91
     */
    public static double expected(double mine, double opponent) { return 1 / (1 + Math.pow(10, (opponent - mine) / 400)); }

    /**
     * 경기 뒤에 바뀔 점수를 계산합니다. 상대는 같은 크기만큼 반대로 바뀝니다.
     *
     * @param mine 내 점수
     * @param opponent 상대 점수
     * @param score 이기면 1, 비기면 0.5, 지면 0
     * @param weight 한 경기에 오갈 수 있는 최대 점수. 보통 16~40
     * @return 더할 점수
     */
    public static double change(double mine, double opponent, double score, double weight) { return weight * (score - expected(mine, opponent)); }
}
