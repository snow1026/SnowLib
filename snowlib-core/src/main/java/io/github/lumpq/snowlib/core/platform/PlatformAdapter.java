package io.github.lumpq.snowlib.core.platform;

import io.github.lumpq.snowlib.ai.RiderInput;
import io.github.lumpq.snowlib.core.ai.SteerWalker;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;

public interface PlatformAdapter {
    String name();

    SnowScheduler createScheduler(Plugin owner);

    TextAdapter text();

    CommandMap commandMap();

    void unregisterCommand(Command command);

    /** 플레이어가 접속할 때 입력한 서버 주소. 플랫폼이 알려 주지 않으면 null */
    default String virtualHost(Player player) { return null; }

    /** 플레이어가 접속할 때 쓴 포트. 플랫폼이 알려 주지 않으면 서버의 포트 */
    default int virtualPort(Player player) { return org.bukkit.Bukkit.getPort(); }

    /**
     * 게임 포트로 들어온 HTTP 요청에 파일을 돌려줌
     *
     * @param files 요청한 경로의 파일; 없으면 null을 돌려줌. null을 넣으면 그만둠
     * @return 이 서버에서 쓸 수 있는지 여부
     */
    default boolean serveOnGamePort(java.util.function.Function<String, byte[]> files) { return false; }

    /** 여러 값을 한 화면에서 입력받는 방법. 서버가 지원하지 않으면 null */
    default FormBridge forms() { return null; }

    /** 몹을 걷게 하는 방법 */
    default MobWalker walker() { return new SteerWalker(); }

    /** @param source 없으면 null */
    default void strike(LivingEntity target, double amount, Entity source) {
        if (source == null) target.damage(amount);
        else target.damage(amount, source);
    }

    /** 탈것에 탄 플레이어가 누르고 있는 이동 키 */
    default RiderInput input(Player player) { return RiderKeys.read(player); }

    /** 몹의 생각을 멈춤. setAware(true)로 되돌림 */
    default void freeze(Mob mob) { mob.setAware(false); }

    /** 떨어진 아이템을 줍는지 */
    default void pickup(LivingEntity entity, boolean value) { entity.setCanPickupItems(value); }

    /** 플레이어가 멀어져도 사라지지 않게 함 */
    default void keep(LivingEntity entity) { entity.setRemoveWhenFarAway(false); }

    /** 입었을 때 들어가는 칸. 입는 아이템이 아니면 손 */
    default EquipmentSlot slot(Material type) { return type.getEquipmentSlot(); }

    /** 공격력 속성과 무기를 쓰는 바닐라의 근접 공격 */
    default void attack(LivingEntity attacker, Entity target) { attacker.attack(target); }
}
