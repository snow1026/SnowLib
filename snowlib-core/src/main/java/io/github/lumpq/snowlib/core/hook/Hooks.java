package io.github.lumpq.snowlib.core.hook;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.platform.FormBridge;
import io.github.lumpq.snowlib.hook.Guard;
import io.github.lumpq.snowlib.hook.Protection;
import io.github.lumpq.snowlib.hook.SnowHooks;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 설치된 플러그인을 찾아 연결함. 연결하지 못해도 나머지 기능은 그대로 동작함 */
public final class Hooks implements SnowHooks {
    private record Owned(Plugin plugin, Guard guard) {}

    /** Floodgate의 API. 버전마다 배포 좌표가 바뀌어 빌드에 넣지 않고 이름으로 부름 */
    private record Floodgate(Object api, Method is, Method player, Method send) {
        static Floodgate find(Plugin plugin) throws ReflectiveOperationException {
            ClassLoader loader = plugin.getClass().getClassLoader();
            Class<?> type = Class.forName("org.geysermc.floodgate.api.FloodgateApi", true, loader);
            Class<?> form = Class.forName("org.geysermc.cumulus.form.Form", true, loader);
            return new Floodgate(Objects.requireNonNull(type.getMethod("getInstance").invoke(null)), type.getMethod("isFloodgatePlayer", UUID.class), type.getMethod("getPlayer", UUID.class),
                    type.getMethod("sendForm", UUID.class, form));
        }
    }

    private final Plugin library;
    private final List<Owned> guards = new CopyOnWriteArrayList<>();
    private Floodgate floodgate;
    private FormBridge forms;
    private boolean worldGuard;

    public Hooks(Plugin library) {
        this.library = library;
    }

    /** onLoad에서 부름 */
    public static void load(Logger logger) {
        if (Bukkit.getPluginManager().getPlugin("WorldGuard") == null) return;
        try {
            WorldGuardHook.flags();
        } catch (RuntimeException | LinkageError e) {
            logger.log(Level.WARNING, "WorldGuard에 플래그를 추가하지 못했습니다.", e);
        }
    }

    public void start() {
        if (Bukkit.getPluginManager().isPluginEnabled("WorldGuard")) {
            try {
                Guard guard = new WorldGuardHook();
                guard.regions(Bukkit.getWorlds().getFirst().getSpawnLocation()); // 버전이 맞는지 한 번 불러 봄
                guards.add(new Owned(library, guard));
                worldGuard = true;
                library.getLogger().info("WorldGuard의 구역을 따릅니다.");
            } catch (RuntimeException | LinkageError e) {
                library.getLogger().log(Level.WARNING, "이 버전의 WorldGuard에는 연결할 수 없습니다.", e);
            }
        }
        Plugin found = Bukkit.getPluginManager().getPlugin("floodgate");
        if (found == null || !found.isEnabled()) return;
        try {
            floodgate = Floodgate.find(found);
            forms = new BedrockForms((player, form) -> {
                try {
                    floodgate.send().invoke(floodgate.api(), player.getUniqueId(), form);
                } catch (IllegalAccessException | InvocationTargetException e) {
                    throw new IllegalStateException("Bedrock 화면을 보내지 못했습니다.", e);
                }
            });
            library.getLogger().info("Floodgate로 접속한 Bedrock 플레이어에게 맞춘 화면을 씁니다.");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            library.getLogger().log(Level.WARNING, "이 버전의 Floodgate에는 연결할 수 없습니다.", e);
        }
    }

    public void release(Plugin owner) { guards.removeIf(owned -> owned.plugin() == owner); }

    // ---- 땅 ----
    @Override
    public boolean allows(Player player, Location at, Protection.Action action) {
        if (at.getWorld() == null) throw new IllegalArgumentException("월드가 없는 위치입니다.");
        if (!SnowImpl.get().content().allows(player, at, action)) return false;
        for (Owned owned : guards) {
            try {
                if (!owned.guard().allows(player, at, action)) return false;
            } catch (RuntimeException | LinkageError e) { // 고장 난 연동이 게임을 멈추지 않게 빼 둠
                guards.remove(owned);
                owned.plugin().getLogger().log(Level.SEVERE, "땅을 확인하는 코드에서 오류가 나 더 부르지 않습니다.", e);
            }
        }
        return true;
    }

    @Override
    public List<String> regions(Location at) {
        List<String> result = new ArrayList<>(SnowImpl.get().content().regionsAt(at).stream().map(region -> region.id()).toList());
        for (Owned owned : guards) result.addAll(owned.guard().regions(at));
        return List.copyOf(result);
    }

    @Override
    public void guard(Plugin plugin, Guard guard) { guards.add(new Owned(Objects.requireNonNull(plugin), Objects.requireNonNull(guard))); }

    // ---- Bedrock ----
    @Override
    public boolean bedrock(UUID player) {
        if (player.getMostSignificantBits() == 0) return true; // Floodgate가 만드는 UUID. 프록시에만 설치한 경우에도 알 수 있음
        if (floodgate == null) return false;
        try { // Java 계정과 연결한 플레이어는 원래 UUID를 씀
            return (boolean) floodgate.is().invoke(floodgate.api(), player);
        } catch (IllegalAccessException | InvocationTargetException e) {
            return false;
        }
    }

    @Override
    public String device(UUID player) {
        if (floodgate == null) return "";
        try {
            Object found = floodgate.player().invoke(floodgate.api(), player);
            return found == null ? "" : String.valueOf(found.getClass().getMethod("getDeviceOs").invoke(found));
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }

    /** 플레이어에게 맞는 입력 화면. 없으면 null */
    public FormBridge forms(Player player) { return forms != null && bedrock(player.getUniqueId()) ? forms : SnowImpl.get().adapter().forms(); }

    /** 점검용 */
    public String summary() {
        List<String> names = new ArrayList<>();
        if (worldGuard) names.add("WorldGuard");
        if (floodgate != null) names.add("Floodgate");
        guards.stream().filter(owned -> owned.plugin() != library).forEach(owned -> names.add(owned.plugin().getName()));
        return String.join(", ", names);
    }
}
