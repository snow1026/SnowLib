package io.github.lumpq.snowlib.core.action;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** set과 add 액션으로 바꾸고 &lt;var:이름&gt;으로 읽는 값. 플레이어 데이터에 저장되어 나갔다 와도 유지됨 */
public final class Variables {
    private static final NamespacedKey KEY = Objects.requireNonNull(NamespacedKey.fromString("snowlib:variables"));

    private Variables() {}

    /** 없으면 null */
    public static String get(Player player, String name) { return read(player).get(name); }

    /** 없거나 숫자가 아니면 0 */
    public static double number(Player player, String name) {
        try {
            double value = Double.parseDouble(read(player).getOrDefault(name, "0"));
            return Double.isFinite(value) ? value : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** @param value null이면 지움 */
    public static void set(Player player, String name, String value) {
        if (!name.matches("[A-Za-z0-9_.-]+")) throw new IllegalArgumentException("변수 이름에는 영문, 숫자, _ . - 만 쓸 수 있습니다: " + name);
        Map<String, String> values = read(player);
        if (value == null) values.remove(name);
        else values.put(name, value.replace('\n', ' '));
        if (values.isEmpty()) {
            player.getPersistentDataContainer().remove(KEY);
            return;
        }
        StringBuilder text = new StringBuilder();
        values.forEach((key, saved) -> text.append(key).append('=').append(saved).append('\n'));
        player.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, text.toString());
    }

    /** 3.0 대신 3 */
    public static String format(double value) {
        return value == Math.rint(value) && Math.abs(value) < 1e15 ? String.valueOf((long) value) : String.valueOf(value);
    }

    /** 한 줄에 하나씩: 이름=값 */
    private static Map<String, String> read(Player player) {
        Map<String, String> result = new LinkedHashMap<>();
        String text = player.getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        if (text != null) {
            for (String line : text.split("\n")) {
                int equals = line.indexOf('=');
                if (equals > 0) result.put(line.substring(0, equals), line.substring(equals + 1));
            }
        }
        return result;
    }
}
