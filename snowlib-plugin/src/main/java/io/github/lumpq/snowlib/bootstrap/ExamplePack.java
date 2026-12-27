package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.core.SnowImpl;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.bukkit.plugin.Plugin;

/** JAR의 example-pack을 pack과 content 폴더에 설치하거나 제거함. 사용자가 고친 파일은 건드리지 않음 */
final class ExamplePack {
    private static final String ROOT = "example-pack/";

    /**
     * @param changed 복사하거나 지운 파일 수
     * @param kept 내용이 달라 그대로 둔 파일
     */
    record Result(int changed, List<String> kept) {}

    private ExamplePack() {}

    static Result install(Plugin plugin) throws IOException {
        int changed = 0;
        List<String> kept = new ArrayList<>();
        for (String path : index(plugin)) {
            byte[] data = read(plugin, path);
            Path file = target(plugin, path);
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.write(file, data);
                changed++;
            } else if (!Arrays.equals(Files.readAllBytes(file), data)) {
                kept.add(path);
            }
        }
        return new Result(changed, kept);
    }

    /**
     * 예시 HUD를 다른 이름으로 복사함.
     *
     * @return 새 yml. 같은 이름의 파일이 이미 있으면 null
     */
    static Path createHud(Plugin plugin, String name) throws IOException {
        String source = "hud/example/status";
        Path folder = SnowImpl.get().pack().folder("hud");
        Path file = folder.resolve(name + ".yml");
        if (Files.exists(file) || Files.exists(folder.resolve(name))) return null;
        for (String path : index(plugin)) {
            if (!path.startsWith(source + "/")) continue;
            Path image = folder.resolve(name + path.substring(source.length()));
            Files.createDirectories(image.getParent());
            Files.write(image, read(plugin, path));
        }
        String text = new String(read(plugin, source + ".yml"), StandardCharsets.UTF_8)
                .replaceFirst("(?m)^# 화면 HUD의 예시입니다.*\\R", "# 이미지는 이 파일과 이름이 같은 폴더에 있습니다. PNG를 바꾸거나 요소를 더하고 지워 보세요.\n")
                .replaceFirst("(?m)^# /snowlib hud create.*\\R", "")
                .replaceFirst("(?m)^auto: false.*$", "auto: true                           # false면 /snowlib hud show 나 hud 액션으로 켤 때만 표시")
                .replaceFirst("(?m)^hide: \\[effects].*$", "hide: [health, food, armor, air, effects] # 가릴 바닐라 요소. experience, hotbar 등도 쓸 수 있음");
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        return file;
    }

    static Result remove(Plugin plugin) throws IOException {
        int changed = 0;
        List<String> kept = new ArrayList<>();
        for (String path : index(plugin)) {
            Path file = target(plugin, path);
            if (!Files.exists(file)) continue;
            if (!Arrays.equals(Files.readAllBytes(file), read(plugin, path))) {
                kept.add(path);
                continue;
            }
            Files.delete(file);
            changed++;
            removeEmpty(file.getParent(), folder(plugin, path));
        }
        return new Result(changed, kept);
    }

    /** 비게 된 폴더를 종류별 폴더 바로 아래까지 지움 */
    private static void removeEmpty(Path folder, Path stop) throws IOException {
        while (folder.startsWith(stop) && !folder.equals(stop)) {
            try {
                Files.delete(folder);
            } catch (DirectoryNotEmptyException e) {
                return;
            }
            folder = folder.getParent();
        }
    }

    /** config.yml에서 폴더를 바꿨더라도 그 위치에 설치함. content는 pack 폴더 밖에 있음 */
    private static Path target(Plugin plugin, String path) { return folder(plugin, path).resolve(path.substring(path.indexOf('/') + 1)); }

    private static Path folder(Plugin plugin, String path) {
        String kind = path.substring(0, path.indexOf('/'));
        return kind.equals("content") ? plugin.getDataFolder().toPath().resolve(kind) : SnowImpl.get().pack().folder(kind);
    }

    /** 빌드할 때 만든 파일 목록 */
    private static List<String> index(Plugin plugin) throws IOException {
        return new String(read(plugin, "index.txt"), StandardCharsets.UTF_8).lines().filter(line -> !line.isBlank()).toList();
    }

    private static byte[] read(Plugin plugin, String path) throws IOException {
        try (InputStream in = plugin.getResource(ROOT + path)) {
            if (in == null) throw new FileNotFoundException(ROOT + path);
            return in.readAllBytes();
        }
    }
}
