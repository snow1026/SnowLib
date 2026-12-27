package io.github.lumpq.snowlib.pack.engine;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** TTF에서 글자 폭만 읽음. 서버에 글꼴 라이브러리가 없어도 동작함 */
final class TtfMetrics {
    private final Map<Integer, Integer> glyphs = new HashMap<>();
    private final int[] advances;
    private final int unitsPerEm;

    private TtfMetrics(ByteBuffer data) throws IOException {
        Map<String, Integer> tables = new HashMap<>();
        for (int i = 0; i < u16(data, 4); i++) {
            byte[] name = new byte[4];
            data.get(12 + i * 16, name);
            tables.put(new String(name, StandardCharsets.ISO_8859_1), data.getInt(12 + i * 16 + 8));
        }
        for (String name : new String[] {"head", "hhea", "hmtx", "cmap"}) if (!tables.containsKey(name)) throw new IOException("글꼴에 " + name + " 표가 없습니다.");
        unitsPerEm = u16(data, tables.get("head") + 18);
        advances = new int[u16(data, tables.get("hhea") + 34)];
        for (int i = 0; i < advances.length; i++) advances[i] = u16(data, tables.get("hmtx") + i * 4);
        int cmap = tables.get("cmap");
        for (int i = 0; i < u16(data, cmap + 2); i++) {
            int platform = u16(data, cmap + 4 + i * 8);
            int table = cmap + data.getInt(cmap + 4 + i * 8 + 4);
            if (platform != 0 && platform != 3) continue;
            if (u16(data, table) == 4) segments(data, table);
            else if (u16(data, table) == 12) groups(data, table);
        }
        if (unitsPerEm == 0 || advances.length == 0 || glyphs.isEmpty()) throw new IOException("글꼴에서 글자 폭을 읽을 수 없습니다.");
    }

    static TtfMetrics read(byte[] data) throws IOException {
        try {
            return new TtfMetrics(ByteBuffer.wrap(data));
        } catch (IndexOutOfBoundsException | java.nio.BufferUnderflowException e) {
            throw new IOException("글꼴 파일이 손상되었습니다.", e);
        }
    }

    /** 클라이언트가 계산하는 폭. 글꼴에 없는 글자는 -1 */
    double advance(int code, double size, double oversample) {
        Integer glyph = glyphs.get(code);
        if (glyph == null) return -1;
        long pixels = Math.round(size * oversample);
        return Math.round((double) advances[Math.min(glyph, advances.length - 1)] * pixels / unitsPerEm) / oversample;
    }

    private void segments(ByteBuffer data, int table) {
        int count = u16(data, table + 6) / 2;
        for (int i = 0; i < count; i++) {
            int end = u16(data, table + 14 + i * 2);
            int start = u16(data, table + 16 + count * 2 + i * 2);
            int delta = u16(data, table + 16 + count * 4 + i * 2);
            int offsetAt = table + 16 + count * 6 + i * 2;
            int offset = u16(data, offsetAt);
            for (int code = start; code <= end && code != 0xFFFF; code++) {
                int glyph = offset == 0 ? code : u16(data, offsetAt + offset + (code - start) * 2);
                if (glyph == 0 && offset != 0) continue;
                glyph = glyph + delta & 0xFFFF;
                if (glyph != 0) glyphs.putIfAbsent(code, glyph);
            }
        }
    }

    private void groups(ByteBuffer data, int table) {
        for (int i = 0; i < data.getInt(table + 12); i++) {
            int start = data.getInt(table + 16 + i * 12);
            int end = Math.min(data.getInt(table + 20 + i * 12), Character.MAX_CODE_POINT);
            int glyph = data.getInt(table + 24 + i * 12);
            for (int code = start; code <= end; code++) glyphs.putIfAbsent(code, glyph + code - start);
        }
    }

    private static int u16(ByteBuffer data, int at) { return data.getShort(at) & 0xFFFF; }
}
