package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** 이미 완성된 리소스팩(zip 또는 폴더). overlay는 대상 버전에 맞는 것만 펼쳐서 사용함 */
@SuppressWarnings("BooleanMethodIsAlwaysInverted")
public final class ExternalPack {
    private static final Pattern SAFE = Pattern.compile("[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*");
    private static final int MAX_FILES = 200_000;
    private static final int MAX_FILE = 64 * 1024 * 1024;
    private static final long MAX_TOTAL = 1024L * 1024 * 1024;

    private final String name;
    private final Map<String, byte[]> files = new TreeMap<>();
    private JsonObject metadata = new JsonObject();
    private long total;
    private int skipped;

    private ExternalPack(String name) {
        this.name = name;
    }

    public static ExternalPack read(String name, Path source, PackReport report) throws IOException {
        ExternalPack pack = new ExternalPack(name);
        if (Files.isDirectory(source)) pack.readFolder(source);
        else pack.readZip(source);
        pack.unwrap();
        byte[] mcmeta = pack.files.remove("pack.mcmeta");
        if (mcmeta == null) {
            report.warn(name, "pack.mcmeta가 없습니다. assets 폴더만 사용합니다.");
        } else {
            try {
                pack.metadata = JsonParser.parseString(new String(mcmeta, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (RuntimeException e) {
                report.warn(name, "pack.mcmeta를 읽을 수 없어 assets 폴더만 사용합니다: " + e.getMessage());
            }
        }
        if (pack.skipped > 0) report.warn(name, "Minecraft가 읽을 수 없는 이름의 파일 " + pack.skipped + "개를 건너뜁니다.");
        return pack;
    }

    /** 대상 버전에 맞게 펼침. 뒤에 적힌 overlay가 앞의 파일을 덮음 */
    public PackLayer layer(PackTarget target, PackReport report) {
        TreeMap<String, byte[]> result = new TreeMap<>();
        files.forEach((path, data) -> {
            if (path.startsWith("assets/") || path.equals("pack.png")) result.put(path, data);
        });
        try {
            if (metadata.get("pack") instanceof JsonObject pack && !supports(pack, target, true)) {
                report.warn(name, target.version() + "용으로 만든 팩이 아닙니다. 일부가 깨져 보일 수 있습니다.");
            }
            if (metadata.has("filter")) report.warn(name, "pack.mcmeta의 filter는 병합할 때 적용하지 않습니다.");
            if (metadata.get("overlays") instanceof JsonObject overlays && overlays.get("entries") instanceof JsonArray entries) {
                for (JsonElement element : entries) {
                    JsonObject entry = element.getAsJsonObject();
                    if (!supports(entry, target, false)) continue;
                    String prefix = entry.get("directory").getAsString() + "/";
                    files.forEach((path, data) -> {
                        if (path.startsWith(prefix + "assets/")) result.put(path.substring(prefix.length()), data);
                    });
                }
            }
        } catch (RuntimeException e) {
            report.warn(name, "pack.mcmeta의 버전 정보를 읽을 수 없습니다: " + e.getMessage());
        }
        return new PackLayer(name, result);
    }

    /** 팩이 추가한 언어 목록. 없으면 null */
    public JsonObject languages() {
        return metadata.get("language") instanceof JsonObject language ? language : null;
    }

    // ---- 형식 번호 ----
    private static boolean supports(JsonObject source, PackTarget target, boolean unknown) {
        JsonElement old = source.has("supported_formats") ? source.get("supported_formats") : source.get("formats");
        if (source.has("min_format") && (target.usesFormatRange() || old == null)) {
            return inRange(target, source.get("min_format"), source.has("max_format") ? source.get("max_format") : source.get("min_format"));
        }
        if (old instanceof JsonArray range) return inRange(target, range.get(0), range.get(range.size() - 1));
        if (old instanceof JsonObject range) return inRange(target, range.get("min_inclusive"), range.get("max_inclusive"));
        if (old != null) return inRange(target, old, old);
        if (source.has("pack_format")) return inRange(target, source.get("pack_format"), source.get("pack_format"));
        return unknown;
    }

    private static boolean inRange(PackTarget target, JsonElement min, JsonElement max) {
        return compare(target, min, 0) >= 0 && compare(target, max, Integer.MAX_VALUE) <= 0;
    }

    private static int compare(PackTarget target, JsonElement format, int defaultMinor) {
        int major;
        int minor = defaultMinor;
        if (format instanceof JsonArray array) {
            major = array.get(0).getAsInt();
            if (array.size() > 1) minor = array.get(1).getAsInt();
        } else {
            major = format.getAsInt();
        }
        return target.major() != major ? Integer.compare(target.major(), major) : Integer.compare(target.minor(), minor);
    }

    // ---- 읽기 ----
    private void readZip(Path source) throws IOException {
        try (ZipFile zip = new ZipFile(source.toFile())) {
            for (ZipEntry entry : zip.stream().map(ZipEntry.class::cast).toList()) {
                if (entry.isDirectory()) continue;
                try (InputStream in = zip.getInputStream(entry)) {
                    add(entry.getName().replace('\\', '/'), in);
                }
            }
        }
    }

    private void readFolder(Path source) throws IOException {
        List<Path> paths;
        try (Stream<Path> stream = Files.walk(source)) {
            paths = stream.filter(Files::isRegularFile).toList();
        }
        for (Path path : paths) {
            try (InputStream in = Files.newInputStream(path)) {
                add(source.relativize(path).toString().replace('\\', '/'), in);
            }
        }
    }

    /** 압축 파일에 적힌 크기는 믿을 수 없으므로 실제로 읽은 양으로 제한함 */
    private void add(String path, InputStream in) throws IOException {
        byte[] data = in.readNBytes(MAX_FILE + 1);
        total += data.length;
        if (data.length > MAX_FILE || total > MAX_TOTAL || files.size() >= MAX_FILES) {
            throw new IOException("팩이 너무 큽니다 (파일 하나 64MB, 전체 1GB까지).");
        }
        files.put(path, data);
    }

    /** 팩 전체가 폴더 하나로 감싸여 있으면 벗기고, 사용할 수 없는 경로를 뺌 */
    private void unwrap() {
        if (!files.containsKey("pack.mcmeta") && files.keySet().stream().noneMatch(path -> path.startsWith("assets/"))) {
            List<String> roots = files.keySet().stream().filter(path -> path.endsWith("/pack.mcmeta") && path.indexOf('/') == path.lastIndexOf('/')).toList();
            if (roots.size() == 1) {
                String prefix = roots.getFirst().substring(0, roots.getFirst().indexOf('/') + 1);
                Map<String, byte[]> inner = new TreeMap<>();
                files.forEach((path, data) -> {
                    if (path.startsWith(prefix)) inner.put(path.substring(prefix.length()), data);
                });
                files.clear();
                files.putAll(inner);
            }
        }
        files.keySet().removeIf(path -> {
            boolean asset = path.contains("assets/");
            boolean safe = SAFE.matcher(path).matches() && !("/" + path + "/").contains("/../") && !("/" + path + "/").contains("/./");
            if (asset && !safe) skipped++;
            return !safe;
        });
    }
}
