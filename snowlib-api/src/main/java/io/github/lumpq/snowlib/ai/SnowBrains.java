package io.github.lumpq.snowlib.ai;

import org.bukkit.entity.Mob;
import org.bukkit.plugin.Plugin;

/** 몹의 생각을 관리하는 서비스입니다. 보통은 {@link MobBrain}과 {@link Mind}의 메서드를 쓰면 됩니다. */
public interface SnowBrains {
    /**
     * 몹에 행동 규칙을 넣습니다. 이미 있으면 바꿉니다.
     *
     * @param plugin 소유 플러그인; 꺼지면 바닐라의 행동으로 돌아감
     * @param mob 몹
     * @param brain 규칙
     * @return 몹의 생각
     */
    Mind attach(Plugin plugin, Mob mob, MobBrain brain);

    /**
     * 몹의 생각을 찾습니다.
     *
     * @param mob 몹
     * @return 생각; 없으면 {@code null}
     */
    Mind of(Mob mob);

    /**
     * 생물에 태우고 이동 키로 몰게 합니다. {@link Mount}를 쓰세요.
     *
     * @param plugin 소유 플러그인
     * @param entity 탈 생물
     * @param player 플레이어
     * @param settings 모는 방법
     * @return 탔으면 {@code true}
     */
    boolean ride(Plugin plugin, org.bukkit.entity.LivingEntity entity, org.bukkit.entity.Player player, Mount.Settings settings);

    /**
     * 누가 몰고 있는지 확인합니다.
     *
     * @param entity 생물
     * @return 몰고 있으면 {@code true}
     */
    boolean ridden(org.bukkit.entity.LivingEntity entity);
}
