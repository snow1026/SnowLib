package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;

/**
 * 플레이어가 한 일을 {@link Objective}와 {@link Track}에 알립니다.
 *
 * <p>kill, break, place, craft, smelt, enchant, pickup, fish, breed, consume, damage, damaged, death, talk, region, cast, level, objective, currency, move, playtime은 라이브러리가 알립니다.
 * 직접 만든 일도 같은 방법으로 알리면 yml의 {@code type}에 바로 쓸 수 있습니다.
 *
 * <pre>{@code
 * Activity.report(player, "ride_boat", "river", 1);
 * }</pre>
 */
public final class Activity {
    private Activity() {}

    /**
     * 한 일을 알립니다.
     *
     * @param player 플레이어
     * @param type 한 일의 종류
     * @param subject 대상의 ID; yml의 {@code match}와 비교함
     * @param amount 양
     */
    public static void report(Player player, String type, String subject, double amount) { SnowProvider.get().systems().report(player, type, subject, amount); }
}
