package io.github.lumpq.snowlib.util;

import io.github.lumpq.snowlib.SnowProvider;

import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * UUID별 만료 시각을 관리하는 쿨다운 저장소입니다.
 *
 * <p>각 저장소 ID는 다른 저장소와 상태를 공유하지 않습니다. 보통 키에는 플레이어 UUID를 사용합니다.
 *
 * <pre>{@code
 * Cooldowns heal = Cooldowns.of("myplugin:heal");
 * if (!heal.tryUse(player.getUniqueId(), Duration.ofSeconds(30))) {
 *     player.sendMessage(heal.remaining(player.getUniqueId()).toSeconds() + "초 남았습니다.");
 *     return;
 * }
 * }</pre>
 *
 * <p>여러 스레드에서 호출해도 안전합니다. 상태는 메모리에만 있어 서버를 재시작하면 초기화됩니다.
 */
@SuppressWarnings("unused")
public interface Cooldowns {
    /**
     * 전역 ID로 쿨다운 저장소를 가져오거나 생성합니다.
     *
     * @param id 독립된 저장소를 구분하는 문자열; 모든 플러그인이 공유하므로 플러그인 이름을 접두사로 권장
     * @return 지정 ID의 쿨다운 저장소
     */
    static Cooldowns of(String id) {
        return SnowProvider.get().cooldowns(id);
    }

    /**
     * 서버를 다시 켜도 이어지는 쿨다운을 만듭니다. 하루에 한 번처럼 긴 대기시간에 씁니다. 한 번만 만들어 계속 쓰세요.
     *
     * @param plugin 소유 플러그인; 데이터 폴더의 {@code data.db}에 저장
     * @param name 영문, 숫자, _로 적은 이름
     * @return 저장되는 쿨다운
     */
    static Cooldowns saved(org.bukkit.plugin.Plugin plugin, String name) { return new SavedCooldowns(plugin, name); }

    /**
     * 아직 준비된 UUID에 쿨다운을 즉시 설정합니다.
     *
     * @param id 사용자 식별 UUID
     * @param duration 새 쿨다운 기간
     * @return 만료 상태였거나 등록된 적이 없어 쿨다운을 시작했으면 {@code true}
     */
    boolean tryUse(UUID id, Duration duration);

    /**
     * 해당 UUID의 쿨다운이 만료되어 즉시 사용할 수 있는지 확인합니다.
     *
     * @param id 사용자 식별 UUID
     * @return 현재 사용할 수 있으면 {@code true}
     */
    boolean isReady(UUID id);

    /**
     * UUID의 남은 쿨다운을 조회합니다. 만료 항목은 조회 중 제거됩니다.
     *
     * @param id 사용자 식별 UUID
     * @return 남은 시간; 준비 상태이면 {@link Duration#ZERO}
     */
    Duration remaining(UUID id);

    /**
     * 지정 UUID의 쿨다운을 제거합니다.
     *
     * @param id 초기화할 사용자 UUID
     */
    void reset(UUID id);

    /**
     * 남은 시간을 정합니다.
     *
     * @param id 사용자 식별 UUID
     * @param duration 지금부터의 시간; 0 이하면 초기화
     */
    void set(UUID id, Duration duration);

    /**
     * 남은 시간을 줄이거나 늘립니다. 준비된 상태에서 늘리면 그만큼 새로 기다립니다.
     *
     * @param id 사용자 식별 UUID
     * @param duration 줄일 시간. 음수면 늘림
     */
    default void reduce(UUID id, Duration duration) { set(id, remaining(id).minus(duration)); }

    /**
     * 쓸 수 있으면 대기시간을 시작하고, 아니면 남은 시간을 알려 줍니다.
     *
     * <pre>{@code
     * if (!heal.use(player, Duration.ofSeconds(30), left -> SnowText.of("<red>" + Numbers.time(left) + " 남았습니다").send(player))) return;
     * }</pre>
     *
     * @param player 플레이어
     * @param duration 새 대기시간
     * @param waiting 아직 쓸 수 없을 때 남은 시간을 받을 작업. 1초 미만은 1초로 올림
     * @return 쓸 수 있으면 {@code true}
     */
    default boolean use(Player player, Duration duration, Consumer<Duration> waiting) {
        if (tryUse(player.getUniqueId(), duration)) return true;
        waiting.accept(Duration.ofSeconds((remaining(player.getUniqueId()).toMillis() + 999) / 1000));
        return false;
    }

    /** 이 저장소의 모든 쿨다운을 초기화합니다. */
    void resetAll();
}
