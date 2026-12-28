package io.github.lumpq.snowlib.core.platform;

import io.github.lumpq.snowlib.ai.RiderInput;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** 플레이어가 누르고 있는 이동 키. 1.21.2부터는 API로, 그보다 낮으면 서버 안의 값으로 읽음 */
final class RiderKeys {
    private static Method current;
    private static Method[] keys;
    private static Method handle;
    private static Field[] steer;
    private static boolean ready;

    private RiderKeys() {}

    private static synchronized void prepare(Player player) {
        if (ready) return;
        ready = true;
        try {
            current = Player.class.getMethod("getCurrentInput");
            Class<?> input = current.getReturnType();
            keys = new Method[] {input.getMethod("isForward"), input.getMethod("isBackward"), input.getMethod("isLeft"), input.getMethod("isRight"), input.getMethod("isJump"), input.getMethod("isSprint")};
            return;
        } catch (ReflectiveOperationException e) {
            current = null;
        }
        try {
            handle = player.getClass().getMethod("getHandle");
            Class<?> living = Class.forName("net.minecraft.world.entity.LivingEntity", false, player.getClass().getClassLoader());
            Field jumping = living.getDeclaredField("jumping");
            jumping.setAccessible(true);
            steer = new Field[] {living.getField("zza"), living.getField("xxa"), jumping};
        } catch (ReflectiveOperationException | RuntimeException e) {
            handle = null; // 이름이 다른 서버(Spigot 1.21.1). 보는 방향으로만 감
        }
    }

    static RiderInput read(Player player) {
        prepare(player);
        try {
            if (current != null) {
                Object input = current.invoke(player);
                return new RiderInput(on(0, input) - on(1, input), on(2, input) - on(3, input), on(4, input) > 0, on(5, input) > 0);
            }
            if (handle != null) {
                Object self = handle.invoke(player);
                return new RiderInput(Math.signum(steer[0].getFloat(self)), Math.signum(steer[1].getFloat(self)), steer[2].getBoolean(self), false);
            }
        } catch (ReflectiveOperationException e) {
            return RiderInput.NONE;
        }
        return new RiderInput(player.getLocation().getPitch() > 60 ? 0 : 1, 0, false, false); // 아래를 보면 멈춤
    }

    private static int on(int key, Object input) throws ReflectiveOperationException { return (boolean) keys[key].invoke(input) ? 1 : 0; }
}
