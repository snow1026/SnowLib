package io.github.lumpq.snowlib.core.platform;

import org.bukkit.Location;
import org.bukkit.entity.Mob;

/** 몹을 걷게 하는 방법 */
public interface MobWalker {
    /** 바닐라가 스스로 움직이거나 대상을 고르지 않게 함 */
    void take(Mob mob);

    /** 바닐라의 행동을 되돌림 */
    void release(Mob mob);

    /** @return 길을 찾았는지 */
    boolean walk(Mob mob, Location to, double speed);

    boolean walking(Mob mob);

    void stop(Mob mob);

    void look(Mob mob, Location at);
}
