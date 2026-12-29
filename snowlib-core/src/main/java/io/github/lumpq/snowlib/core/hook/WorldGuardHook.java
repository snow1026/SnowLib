package io.github.lumpq.snowlib.core.hook;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.registry.FlagConflictException;
import com.sk89q.worldguard.protection.flags.registry.FlagRegistry;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import io.github.lumpq.snowlib.hook.Guard;
import io.github.lumpq.snowlib.hook.Protection;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** WorldGuard가 있을 때만 불러오는 클래스 */
final class WorldGuardHook implements Guard {
    private static StateFlag abilities;
    private static StateFlag mounts;

    /** WorldGuard는 서버가 켜지기 전에만 플래그를 받음 */
    static void flags() {
        abilities = flag("snow-abilities");
        mounts = flag("snow-mounts");
    }

    private static StateFlag flag(String name) {
        FlagRegistry registry = WorldGuard.getInstance().getFlagRegistry();
        try {
            StateFlag flag = new StateFlag(name, true);
            registry.register(flag);
            return flag;
        } catch (FlagConflictException | IllegalStateException e) { // 서버를 끄지 않고 플러그인만 다시 불러온 경우
            Flag<?> old = registry.get(name);
            return old instanceof StateFlag state ? state : null;
        }
    }

    @Override
    public boolean allows(Player player, Location at, Protection.Action action) {
        LocalPlayer local = WorldGuardPlugin.inst().wrapPlayer(player);
        var platform = WorldGuard.getInstance().getPlatform();
        // 관리자의 우회는 건축처럼 구역이 지키는 일에만 씀. pvp는 WorldGuard도 우회시키지 않음
        if (action != Protection.Action.ATTACK && platform.getSessionManager().hasBypass(local, BukkitAdapter.adapt(Objects.requireNonNull(at.getWorld())))) return true;
        RegionQuery query = platform.getRegionContainer().createQuery();
        var place = BukkitAdapter.adapt(at);
        return switch (action) {
            case BUILD -> query.testBuild(place, local, Flags.BLOCK_BREAK, Flags.BLOCK_PLACE);
            case INTERACT -> query.testBuild(place, local, Flags.INTERACT);
            case ATTACK -> query.testState(place, local, Flags.PVP);
            case ABILITY -> abilities == null || query.testState(place, local, abilities);
            case RIDE -> mounts == null || query.testState(place, local, mounts);
        };
    }

    @Override
    public List<String> regions(Location at) {
        List<String> result = new ArrayList<>();
        for (ProtectedRegion region : WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery().getApplicableRegions(BukkitAdapter.adapt(at))) result.add(region.getId());
        return result;
    }
}
