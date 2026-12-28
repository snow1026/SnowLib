package io.github.lumpq.snowlib.combat;

import org.bukkit.entity.LivingEntity;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * 몹 하나가 누구를 노릴지 정하는 적대감 표입니다. {@link #manage(boolean)}를 켜면 피해량이 적대감으로 쌓이고, 가장 높은 대상을 노립니다.
 *
 * <pre>{@code
 * Threat threat = Combat.threat(boss).manage(true);
 * threat.taunt(tank, Duration.ofSeconds(4));      // 4초 동안 탱커만 노림
 * threat.add(healer, 30);
 * }</pre>
 */
public interface Threat {
    /**
     * 적대감에 따라 대상을 저절로 바꿀지 정합니다.
     *
     * @param value 저절로 바꿀지 여부
     * @return 이 표
     */
    Threat manage(boolean value);

    /**
     * 적대감을 더합니다.
     *
     * @param target 대상
     * @param amount 더할 값. 음수면 줄임
     * @return 이 표
     */
    Threat add(LivingEntity target, double amount);

    /**
     * 적대감을 읽습니다.
     *
     * @param target 대상
     * @return 쌓인 적대감
     */
    double get(LivingEntity target);

    /**
     * 잠시 다른 대상을 무시하고 노리게 합니다. 끝난 뒤에도 노리도록 적대감이 가장 높은 대상과 같아집니다.
     *
     * @param target 노릴 대상
     * @param time 지속 시간
     */
    void taunt(LivingEntity target, Duration time);

    /**
     * 적대감을 모두 봅니다.
     *
     * @return 높은 순서의 복사본
     */
    Map<UUID, Double> all();

    /**
     * 지금 노려야 할 대상을 찾습니다.
     *
     * @return 도발한 대상이나 적대감이 가장 높은 대상; 없으면 {@code null}
     */
    LivingEntity top();

    /** 모두 잊습니다. */
    void clear();
}
