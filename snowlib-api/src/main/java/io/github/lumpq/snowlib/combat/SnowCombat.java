package io.github.lumpq.snowlib.combat;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * 전투 상태를 기억하는 서비스입니다. 보통은 {@link Combat}의 정적 메서드를 쓰세요.
 *
 * <p>모든 값은 메모리에만 있고, 엔티티가 죽거나 나가면 사라집니다.
 */
public interface SnowCombat {
    /**
     * 서버의 피해를 그대로 줍니다. 갑옷, 피해 단계, 피해 이벤트가 모두 적용됩니다. {@link LivingEntity#damage(double)}과 같지만
     * {@code snowlib-test}에서도 이벤트가 호출됩니다.
     *
     * @param target 대상
     * @param amount 피해
     * @param source 때린 엔티티; 없으면 {@code null}
     */
    void strike(LivingEntity target, double amount, Entity source);

    /**
     * 행동을 빼앗습니다.
     *
     * @param target 대상
     * @param control 효과
     * @param time 지속 시간
     * @param source 건 엔티티; 없으면 {@code null}
     * @return 걸렸으면 {@code true}
     */
    boolean control(LivingEntity target, Control control, Duration time, LivingEntity source);

    /**
     * 빼앗은 행동을 돌려줍니다.
     *
     * @param target 대상
     * @param control 풀 효과; {@code null}이면 모두
     */
    void release(LivingEntity target, Control control);

    /**
     * 남은 시간을 구합니다.
     *
     * @param target 대상
     * @param control 효과
     * @return 남은 시간; 걸려 있지 않으면 0
     */
    Duration remaining(LivingEntity target, Control control);

    /**
     * 피해를 대신 받는 보호막을 줍니다.
     *
     * @param target 대상
     * @param key 출처. 같은 출처는 바뀜
     * @param amount 막을 피해. 0 이하면 지움
     * @param time 지속 시간
     */
    void shield(LivingEntity target, String key, double amount, Duration time);

    /**
     * 남은 보호막을 모두 더합니다.
     *
     * @param target 대상
     * @return 막을 수 있는 피해
     */
    double shield(LivingEntity target);

    /**
     * 전투 수치를 잠시 바꿉니다.
     *
     * @param target 대상
     * @param modifier 바꿀 수치
     * @param key 출처. 같은 출처는 바뀜
     * @param percent 더할 퍼센트. 0이면 지움
     * @param time 지속 시간
     */
    void modify(LivingEntity target, Modifier modifier, String key, double percent, Duration time);

    /**
     * 바뀐 전투 수치를 모두 더합니다.
     *
     * @param target 대상
     * @param modifier 수치
     * @return 퍼센트
     */
    double modifier(LivingEntity target, Modifier modifier);

    /**
     * 모든 피해를 막습니다.
     *
     * @param target 대상
     * @param time 지속 시간
     */
    void protect(LivingEntity target, Duration time);

    /**
     * 피해를 막는 중인지 확인합니다.
     *
     * @param target 대상
     * @return 막는 중이면 {@code true}
     */
    boolean isProtected(LivingEntity target);

    /**
     * 마지막으로 다른 엔티티와 피해를 주고받은 뒤 지난 시간입니다.
     *
     * @param entity 엔티티
     * @return 지난 시간; 싸운 적이 없으면 아주 긴 시간
     */
    Duration sinceFight(LivingEntity entity);

    /**
     * 마지막으로 공격한 엔티티를 찾습니다.
     *
     * @param victim 맞은 엔티티
     * @return 공격자; 없거나 사라졌으면 {@code null}
     */
    LivingEntity lastAttacker(LivingEntity victim);

    /**
     * 정한 시간 안에 이어진 타격 횟수입니다.
     *
     * @param attacker 공격자
     * @param window 다음 타격까지 허용할 시간
     * @return 이어진 횟수; 시간이 지났으면 0
     */
    int combo(LivingEntity attacker, Duration window);

    /**
     * 이 엔티티에게 준 피해를 공격자마다 더한 값입니다. 죽을 때의 이벤트 안에서도 읽을 수 있습니다.
     *
     * @param victim 맞은 엔티티
     * @return 많이 준 순서의 피해량
     */
    Map<UUID, Double> contributions(LivingEntity victim);

    /**
     * 몹의 적대감 표를 가져옵니다.
     *
     * @param mob 몹
     * @return 적대감 표
     */
    Threat threat(Mob mob);

    /**
     * 한쪽이 다른 쪽의 적인지 확인합니다. 같은 그룹이나 자기 소환수는 적이 아니며, PVP가 꺼진 월드의 플레이어끼리도 적이 아닙니다.
     *
     * @param entity 기준 엔티티
     * @param other 확인할 엔티티
     * @return 적이면 {@code true}
     */
    boolean enemies(LivingEntity entity, LivingEntity other);
}
