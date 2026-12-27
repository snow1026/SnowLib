package io.github.lumpq.snowlib.data;

import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;

/**
 * 어떤 블록에나 값을 붙여 저장합니다. 상자가 아닌 블록에도 쓸 수 있고, 청크와 함께 저장됩니다.
 *
 * <p>블록이 부서지거나 바뀌어도 저절로 지워지지 않으므로 필요하면 직접 지우세요. 블록을 소유한 스레드에서 호출해야 합니다.
 */
public final class BlockData {
    private BlockData() {}

    /**
     * 값을 읽습니다.
     *
     * @param plugin 값을 저장한 플러그인
     * @param block 블록
     * @param key 영문 소문자, 숫자, _로 된 이름
     * @return 없으면 {@code null}
     */
    public static String get(Plugin plugin, Block block, String key) { return read(block.getChunk(), new NamespacedKey(plugin, "block/" + key)).get(position(block)); }

    /**
     * 값을 저장합니다.
     *
     * @param plugin 소유 플러그인
     * @param block 블록
     * @param key 영문 소문자, 숫자, _로 된 이름
     * @param value 값; {@code null}이면 지움
     */
    public static void set(Plugin plugin, Block block, String key, String value) {
        NamespacedKey name = new NamespacedKey(plugin, "block/" + key);
        Map<String, String> values = read(block.getChunk(), name);
        if (value == null ? values.remove(position(block)) == null : value.equals(values.put(position(block), value))) return;
        PersistentDataContainer data = block.getChunk().getPersistentDataContainer();
        if (values.isEmpty()) {
            data.remove(name);
            return;
        }
        StringBuilder text = new StringBuilder();
        values.forEach((at, saved) -> text.append(at).append('=').append(saved.replace("\\", "\\\\").replace("\n", "\\n")).append('\n'));
        data.set(name, PersistentDataType.STRING, text.toString());
    }

    private static String position(Block block) { return (block.getX() & 15) + "," + block.getY() + "," + (block.getZ() & 15); }

    /** 한 줄에 하나씩: x,y,z=값 */
    private static Map<String, String> read(Chunk chunk, NamespacedKey name) {
        Map<String, String> result = new HashMap<>();
        String text = chunk.getPersistentDataContainer().get(name, PersistentDataType.STRING);
        if (text == null) return result;
        for (String line : text.split("\n")) {
            int equals = line.indexOf('=');
            if (equals > 0) result.put(line.substring(0, equals), unescape(line.substring(equals + 1)));
        }
        return result;
    }

    private static String unescape(String text) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != '\\' || i + 1 == text.length()) result.append(c);
            else result.append(text.charAt(++i) == 'n' ? '\n' : text.charAt(i));
        }
        return result.toString();
    }
}
