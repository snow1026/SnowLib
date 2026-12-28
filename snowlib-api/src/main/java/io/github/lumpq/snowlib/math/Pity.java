package io.github.lumpq.snowlib.math;

import io.github.lumpq.snowlib.data.DataMap;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 실패할수록 확률이 올라가고, 정한 횟수에는 반드시 성공하는 추첨입니다(천장).
 *
 * <pre>{@code
 * Pity legendary = Pity.of(0.6).rising(74, 6).guaranteed(90); // 74번째부터 6%p씩, 90번째는 확정
 * if (legendary.roll(player.getUniqueId())) giveLegendary(player);
 * }</pre>
 *
 * <p>실패 횟수는 메모리에만 있습니다. 서버를 다시 켜도 남기려면 {@link #saved(Plugin, String)}를 쓰세요. 여러 스레드에서 불러도
 * 안전합니다.
 */
public final class Pity {
    private final double base;
    private final Map<UUID, Integer> failures = new ConcurrentHashMap<>();
    private int from = Integer.MAX_VALUE;
    private double step;
    private int hard = Integer.MAX_VALUE;
    private DataMap<Integer> store;

    private Pity(double base) {
        this.base = base;
    }

    /**
     * 기본 확률로 만듭니다.
     *
     * @param percent 기본 성공 확률(퍼센트)
     * @return 새 추첨
     */
    public static Pity of(double percent) { return new Pity(percent); }

    /**
     * 정한 횟수부터 시도할 때마다 확률을 올립니다.
     *
     * @param attempt 확률이 오르기 시작하는 시도 번호. 1부터 셈
     * @param percent 한 번마다 더할 퍼센트
     * @return 이 추첨
     */
    public Pity rising(int attempt, double percent) {
        from = attempt;
        step = percent;
        return this;
    }

    /**
     * 반드시 성공하는 시도 번호를 정합니다.
     *
     * @param attempt 1부터 센 시도 번호
     * @return 이 추첨
     */
    public Pity guaranteed(int attempt) {
        hard = attempt;
        return this;
    }

    /**
     * 실패 횟수를 저장해 서버를 다시 켜도 이어지게 합니다.
     *
     * @param plugin 소유 플러그인; 데이터 폴더의 {@code data.db}에 저장
     * @param name 영문, 숫자, _로 적은 이름
     * @return 이 추첨
     */
    public Pity saved(Plugin plugin, String name) {
        store = DataMap.of(plugin, "pity_" + name, Integer.class);
        return this;
    }

    /**
     * 연속으로 실패했을 때의 다음 확률을 계산합니다.
     *
     * @param failed 지금까지 연속으로 실패한 횟수
     * @return 다음 시도의 성공 확률(퍼센트)
     */
    public double chance(int failed) {
        int attempt = failed + 1;
        if (attempt >= hard) return 100;
        return Math.clamp(base + (attempt >= from ? (attempt - from + 1) * step : 0), 0, 100);
    }

    /**
     * 한 번 시도합니다. 성공하면 실패 횟수가 0으로 돌아갑니다.
     *
     * @param id 플레이어 같은 대상의 ID
     * @return 성공했는지 여부
     */
    public boolean roll(UUID id) {
        boolean[] won = new boolean[1];
        if (store != null) {
            synchronized (this) {
                int count = count(id);
                won[0] = Chance.percent(chance(count));
                count(id, won[0] ? 0 : count + 1);
            }
            return won[0];
        }
        failures.compute(id, (key, failed) -> {
            int count = failed == null ? 0 : failed;
            won[0] = Chance.percent(chance(count));
            return won[0] ? null : count + 1;
        });
        return won[0];
    }

    /**
     * 연속으로 실패한 횟수를 반환합니다.
     *
     * @param id 대상의 ID
     * @return 실패 횟수
     */
    public int count(UUID id) { return store != null ? store.get(id.toString()).orElse(0) : failures.getOrDefault(id, 0); }

    /**
     * 실패 횟수를 정합니다. 저장한 값을 되돌릴 때 씁니다.
     *
     * @param id 대상의 ID
     * @param failed 실패 횟수. 0이면 처음부터
     */
    public void count(UUID id, int failed) {
        if (store != null) {
            if (failed <= 0) store.remove(id.toString());
            else store.put(id.toString(), failed);
        } else if (failed <= 0) failures.remove(id);
        else failures.put(id, failed);
    }
}
