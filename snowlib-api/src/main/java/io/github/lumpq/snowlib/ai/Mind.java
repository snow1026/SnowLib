package io.github.lumpq.snowlib.ai;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Map;

/**
 * {@link MobBrain}을 넣은 몹 한 마리의 생각입니다. 지금 무엇을 하는지 읽고 직접 움직이게 할 수 있습니다.
 *
 * <p>몹을 소유한 스레드에서만 사용하세요. 몹이 죽거나 청크가 내려가면 끝납니다.
 */
@SuppressWarnings("unused")
public interface Mind {
    /**
     * 몹의 생각을 찾습니다.
     *
     * @param mob 몹
     * @return 생각; {@link MobBrain}을 넣지 않았으면 {@code null}
     */
    static Mind of(Mob mob) { return SnowProvider.get().brains().of(mob); }

    /**
     * 몹을 반환합니다.
     *
     * @return 몹
     */
    Mob mob();

    /**
     * 생각을 넣은 플러그인을 반환합니다.
     *
     * @return 플러그인
     */
    Plugin plugin();

    /**
     * 행동 규칙을 반환합니다.
     *
     * @return 규칙
     */
    MobBrain brain();

    /**
     * 지금 하는 행동의 이름입니다.
     *
     * @return {@code idle}, {@code patrol}, {@code chase}, {@code search}, {@code flee}, {@code return}, {@code follow} 또는 직접 만든 행동의 이름
     */
    String state();

    /**
     * 지금 행동을 시작한 뒤 지난 시간입니다.
     *
     * @return 지난 시간
     */
    Duration time();

    /**
     * 쫓는 대상을 반환합니다.
     *
     * @return 대상; 없으면 {@code null}
     */
    LivingEntity target();

    /**
     * 쫓을 대상을 정합니다. 보이지 않는 곳에 있어도 기억하는 시간만큼 쫓습니다.
     *
     * @param target 대상; {@code null}이면 추격을 그만둠
     */
    void target(LivingEntity target);

    /**
     * 순찰의 중심이자 돌아갈 곳입니다.
     *
     * @return 위치의 복사본
     */
    Location home();

    /**
     * 돌아갈 곳을 바꿉니다.
     *
     * @param home 위치
     */
    void home(Location home);

    /**
     * 걸어가게 합니다. 이미 가는 중인 곳이면 길을 다시 찾지 않으므로 계속 불러도 됩니다.
     *
     * @param to 목적지
     * @param speed 빠르기; 1이 그 몹의 보통 걸음
     * @return 갈 수 있는 길이 있으면 {@code true}
     */
    boolean walk(Location to, double speed);

    /**
     * 걷고 있는지 확인합니다.
     *
     * @return 걷는 중이면 {@code true}
     */
    boolean walking();

    /** 걸음을 멈춥니다. */
    void stop();

    /**
     * 바라보게 합니다.
     *
     * @param at 위치
     */
    void look(Location at);

    /**
     * 볼 수 있는지 확인합니다. 감지 거리, 시야각, 벽, 웅크리기를 따집니다.
     *
     * @param entity 확인할 엔티티
     * @return 보이면 {@code true}
     */
    boolean sees(LivingEntity entity);

    /**
     * 몸과 몸 사이의 거리를 잽니다. 몹의 크기와 관계없이 맞닿으면 0입니다.
     *
     * @param entity 엔티티
     * @return 블록 수; 다른 월드면 {@link Double#MAX_VALUE}
     */
    double distance(LivingEntity entity);

    /**
     * 걸어갈 수 있는 멀어지는 곳으로 움직입니다.
     *
     * @param from 피할 위치
     * @param speed 빠르기
     * @return 갈 곳을 찾았으면 {@code true}
     */
    boolean away(Location from, double speed);

    /**
     * 직접 만든 행동에서 쓸 값을 담아 두는 곳입니다. 몹이 사라지면 함께 사라집니다.
     *
     * @return 바꿀 수 있는 값
     */
    Map<String, Object> memory();

    /** 규칙을 빼고 바닐라의 행동으로 되돌립니다. */
    void remove();
}
