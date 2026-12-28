package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** 진행 중인 인스턴스 하나입니다. */
public interface Instance {
    /**
     * 플레이어가 들어가 있는 인스턴스를 찾습니다.
     *
     * @param player 플레이어
     * @return 없으면 {@code null}
     */
    static Instance of(Player player) {
        return SnowProvider.get().systems().instances().stream().filter(instance -> instance.players().contains(player)).findFirst().orElse(null);
    }

    /** {@return 종류} */
    InstanceType type();

    /** {@return 안에 있는 플레이어} */
    List<Player> players();

    /** {@return 현재 단계의 이름; 끝났으면 {@code null}} */
    String stage();

    /** {@return 시작한 뒤 지난 시간} */
    Duration elapsed();

    /** {@return 남은 부활 횟수; 제한이 없으면 -1} */
    int lives();

    /**
     * 구조물의 모서리를 0, 0, 0으로 보는 위치를 월드의 위치로 바꿉니다.
     *
     * @param x x
     * @param y y
     * @param z z
     * @return 실제 위치
     */
    Location at(double x, double y, double z);

    /** {@return 이 인스턴스가 소환해 아직 살아 있는 몹} */
    List<LivingEntity> mobs();

    /**
     * 구조물이나 방 배치에 표지판으로 적은 표식의 위치를 구합니다.
     *
     * @param name {@code @}를 뺀 표식 이름
     * @return 위치; 없으면 빈 목록
     */
    List<Location> markers(String name);

    /**
     * 표식 하나의 위치를 구합니다.
     *
     * @param name 표식 이름
     * @return 첫 번째 위치; 없으면 {@code null}
     */
    default Location marker(String name) {
        List<Location> all = markers(name);
        return all.isEmpty() ? null : all.getFirst();
    }

    /**
     * 몹을 이 인스턴스의 몹으로 셉니다. {@code clear} 단계에서 함께 잡아야 하고, 끝나면 지워집니다.
     *
     * @param mob 몹
     */
    void track(LivingEntity mob);

    /**
     * 단계를 바꿉니다.
     *
     * @param stage 단계의 이름
     */
    void stage(String stage);

    /**
     * 끝냅니다. {@code end-delay} 뒤에 플레이어를 원래 자리로 돌려보내고 공간을 지웁니다.
     *
     * @param success 성공했는지
     */
    void finish(boolean success);

    /**
     * 플레이어를 원래 자리로 돌려보냅니다. 아무도 남지 않으면 인스턴스가 사라집니다.
     *
     * @param player 플레이어
     */
    void leave(Player player);

    /** {@return 인스턴스가 살아 있는 동안만 쓰는 값; 자유롭게 바꿀 수 있음} */
    Map<String, Object> data();
}
