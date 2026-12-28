package io.github.lumpq.snowlib.platform.paper;

import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import io.github.lumpq.snowlib.core.platform.MobWalker;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Mob;

import java.util.EnumSet;
import java.util.Objects;

/** Paper의 길찾기를 씀. 바닐라 목표를 지우지 않고 아무것도 하지 않는 목표로 자리를 차지해, 빼면 그대로 돌아감 */
final class PaperWalker implements MobWalker {
    private static final GoalKey<Mob> MOVE = key("hold_move");
    private static final GoalKey<Mob> TARGET = key("hold_target");

    private static GoalKey<Mob> key(String name) { return GoalKey.of(Mob.class, Objects.requireNonNull(NamespacedKey.fromString("snowlib:" + name))); }

    /** @param key 이동과 대상 고르기는 서로 다른 목록에서 돌아가므로 하나씩 필요함 */
    private record Hold(GoalKey<Mob> key, GoalType type) implements Goal<Mob> {
        @Override public boolean shouldActivate() { return true; }

        @Override public GoalKey<Mob> getKey() { return key; }

        @Override public EnumSet<GoalType> getTypes() { return EnumSet.of(type); }
    }

    @Override
    public void take(Mob mob) {
        release(mob);
        Bukkit.getMobGoals().addGoal(mob, -1, new Hold(MOVE, GoalType.MOVE)); // 물에 뜨기 같은 0번 목표보다 먼저
        Bukkit.getMobGoals().addGoal(mob, -1, new Hold(TARGET, GoalType.TARGET));
        mob.getPathfinder().stopPathfinding();
    }

    @Override
    public void release(Mob mob) {
        Bukkit.getMobGoals().removeGoal(mob, MOVE);
        Bukkit.getMobGoals().removeGoal(mob, TARGET);
    }

    @Override
    public boolean walk(Mob mob, Location to, double speed) { return mob.getPathfinder().moveTo(to, speed); }

    @Override
    public boolean walking(Mob mob) { return mob.getPathfinder().hasPath(); }

    @Override
    public void stop(Mob mob) { mob.getPathfinder().stopPathfinding(); }

    @Override
    public void look(Mob mob, Location at) { mob.lookAt(at, 30, 30); }
}
