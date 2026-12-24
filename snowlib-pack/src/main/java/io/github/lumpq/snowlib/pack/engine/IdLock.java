package io.github.lumpq.snowlib.pack.engine;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** 한 번 정한 custom model data와 글리프 번호를 파일에 고정함. 파일이 추가되거나 삭제되어도 번호가 밀리지 않음 */
public final class IdLock {
    static final int FIRST_ITEM = 10_000;
    static final int FIRST_GLYPH = 0xE100; // U+E000, U+E001은 PapiBridge가, U+E080~E098은 간격 문자가 사용
    static final int LAST_GLYPH = 0xF8FF;

    private final Path file;
    private final Map<String, Integer> items = new TreeMap<>();
    private final Map<String, Integer> glyphs = new TreeMap<>();
    private final Map<String, Integer> blocks = new TreeMap<>();
    private boolean changed;

    private IdLock(Path file) {
        this.file = file;
    }

    /** 파일이 손상되었으면 번호가 바뀌지 않도록 예외를 던짐 */
    public static IdLock load(Path file) throws IOException {
        IdLock lock = new IdLock(file);
        if (!Files.exists(file)) return lock;
        try {
            Object root = new Yaml(new SafeConstructor(new LoaderOptions())).load(Files.readString(file, StandardCharsets.UTF_8));
            if (root instanceof Map<?, ?> map) {
                read(map.get("items"), lock.items);
                read(map.get("glyphs"), lock.glyphs);
                read(map.get("blocks"), lock.blocks);
            }
        } catch (RuntimeException e) {
            throw new IOException(file.getFileName() + " 파일을 읽을 수 없습니다. 내용을 고치거나 파일을 삭제하세요.", e);
        }
        return lock;
    }

    private static void read(Object section, Map<String, Integer> out) {
        if (section instanceof Map<?, ?> map) {
            map.forEach((key, value) -> out.put(String.valueOf(key), ((Number) value).intValue()));
        }
    }

    public synchronized int item(AssetId id) {
        return assign(items, id.toString(), FIRST_ITEM);
    }

    public synchronized int glyph(AssetId id) { return character(id.toString()); }

    /** 같은 이름의 GUI 이미지와 번호가 겹치지 않도록 구분해서 저장함 */
    public synchronized int icon(AssetId id) { return character("icon " + id); }

    /** 새 블록의 상태 번호 */
    public synchronized int block(AssetId id) {
        if (!blocks.containsKey(id.toString()) && !blocks.isEmpty() && Collections.max(blocks.values()) + 1 >= NoteState.COUNT) {
            throw new IllegalStateException("새 블록은 지운 것을 포함해 " + NoteState.COUNT + "개까지 만들 수 있습니다.");
        }
        return assign(blocks, id.toString(), 0);
    }

    /** 이미 배정한 상태 번호. 없으면 null */
    public synchronized Integer knownBlock(AssetId id) { return blocks.get(id.toString()); }

    private int character(String key) {
        int value = assign(glyphs, key, FIRST_GLYPH);
        if (value > LAST_GLYPH) throw new IllegalStateException("GUI 이미지와 글리프가 너무 많아 글리프 번호를 배정할 수 없습니다.");
        return value;
    }

    private int assign(Map<String, Integer> map, String key, int first) {
        Integer known = map.get(key);
        if (known != null) return known;
        int next = map.isEmpty() ? first : Math.max(first, Collections.max(map.values()) + 1);
        map.put(key, next);
        changed = true;
        return next;
    }

    public synchronized void save() throws IOException {
        if (!changed) return;
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("items", new LinkedHashMap<>(items));
        root.put("glyphs", new LinkedHashMap<>(glyphs));
        root.put("blocks", new LinkedHashMap<>(blocks));
        PackZip.replace(file, ("# 자동 생성 파일입니다. 지우면 이미 지급한 아이템과 설치한 블록의 모양이 바뀔 수 있습니다.\n"
                + new Yaml().dumpAsMap(root)).getBytes(StandardCharsets.UTF_8));
        changed = false;
    }
}
