package io.github.lumpq.snowlib.core.reload;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Stream;

/** 저장한 yml을 찾아 다시 읽음. 폴더를 붙잡지 않도록 감시 대신 1초마다 바뀐 때를 비교함 */
public final class AutoReload {
    private static final ThreadLocal<List<String>> REPORT = new ThreadLocal<>();

    private record Stamp(long time, long size) {}

    private final Plugin plugin;
    private final Map<Path, Stamp> known = new ConcurrentHashMap<>();
    private final Map<Path, Stamp> pending = new HashMap<>(); // 살펴보는 스레드만 씀
    private volatile boolean ready;
    private SnowTask task;
    private boolean notify;

    public AutoReload(Plugin plugin) {
        this.plugin = plugin;
    }

    public static SnowConfig defaults(SnowConfig config) {
        return config
                .defaults("auto-reload.enabled", true, "yml을 저장하면 명령어 없이 바로 다시 읽음. SnowLibrary와 이를 쓰는 플러그인의 설정이 대상")
                .defaults("auto-reload.notify", true, "다시 읽은 결과와 잘못된 줄을 접속한 관리자(snowlib.admin)에게도 알림");
    }

    /** 다시 읽는 동안 생긴 문제를 모음. 모으는 중이 아니면 아무 일도 하지 않음 */
    public static void report(String problem) {
        List<String> list = REPORT.get();
        if (list != null) list.add(problem);
    }

    public void start(SnowConfig config) {
        configure(config);
        config.onReload(() -> configure(config));
    }

    private void configure(SnowConfig config) {
        notify = config.getBoolean("auto-reload.notify", true);
        boolean enabled = config.getBoolean("auto-reload.enabled", true);
        if (enabled == (task != null)) return;
        if (task != null) task.cancel();
        ready = false;
        task = enabled ? SnowScheduler.of(plugin).async().runTimer(20, 20, each -> look()) : null;
    }

    /** 라이브러리가 직접 쓴 파일은 바뀐 것으로 보지 않음 */
    public void mark(Path file) {
        if (task == null) return;
        Path path = file.toAbsolutePath().normalize();
        Stamp stamp = stamp(path);
        if (stamp != null) known.put(path, stamp);
        else known.remove(path);
    }

    /** content 폴더를 모두 읽은 뒤 */
    public void markContent() {
        if (task == null) return;
        Set<Path> now = files("content");
        known.keySet().removeIf(path -> path.startsWith(root("content")) && !now.contains(path));
        now.forEach(this::mark);
    }

    private Path root(String folder) { return plugin.getDataFolder().toPath().resolve(folder).toAbsolutePath().normalize(); }

    private Set<Path> files(String folder) {
        Path root = root(folder);
        if (!Files.isDirectory(root)) return Set.of();
        try (Stream<Path> stream = Files.walk(root)) {
            return new HashSet<>(stream.filter(path -> path.toString().toLowerCase(Locale.ROOT).endsWith(".yml")).toList());
        } catch (IOException | java.io.UncheckedIOException e) {
            return Set.of(); // 폴더를 옮기는 중. 다음에 다시 봄
        }
    }

    private static Stamp stamp(Path path) {
        try {
            return new Stamp(Files.getLastModifiedTime(path).toMillis(), Files.size(path));
        } catch (IOException e) {
            return null;
        }
    }

    private void look() {
        Map<Path, SnowConfig> configs = new HashMap<>();
        for (SnowConfig config : SnowRegistry.configs().values()) configs.put(config.plugin().getDataFolder().toPath().resolve(config.name()).toAbsolutePath().normalize(), config);
        Set<Path> all = new HashSet<>(configs.keySet());
        all.addAll(files("content"));
        all.addAll(files("lang"));
        Set<Path> gone = new HashSet<>(known.keySet());
        gone.removeAll(all);
        if (!ready) { // 처음에는 지금 상태를 기억하기만 함
            for (Path path : all) mark(path);
            ready = true;
            return;
        }
        List<Path> changed = new ArrayList<>();
        for (Path path : all) {
            Stamp now = stamp(path);
            if (now == null) {
                if (known.containsKey(path) && (!configs.containsKey(path) || path.startsWith(root("lang")))) gone.add(path);
                continue; // 편집기가 파일을 바꿔 치우는 중이거나 지운 설정
            }
            if (now.equals(known.get(path))) {
                pending.remove(path);
            } else if (configs.containsKey(path) && !known.containsKey(path)) {
                known.put(path, now); // 방금 등록된 설정
            } else if (now.equals(pending.put(path, now))) { // 1초 동안 그대로면 다 쓴 것
                pending.remove(path);
                known.put(path, now);
                changed.add(path);
            }
        }
        for (Path path : gone) if (known.remove(path) != null && (path.startsWith(root("content")) || path.startsWith(root("lang")))) changed.add(path);
        if (!changed.isEmpty()) SnowScheduler.of(plugin).global().run(() -> apply(changed, configs));
    }

    private void apply(List<Path> changed, Map<Path, SnowConfig> configs) {
        List<String> problems = new ArrayList<>();
        REPORT.set(problems);
        try {
            boolean content = false;
            boolean lang = false;
            for (Path path : changed) {
                SnowConfig config = configs.get(path);
                if (config != null && Files.exists(path)) config.reload();
                else if (path.startsWith(root("content"))) content = true;
                else if (path.startsWith(root("lang"))) lang = true;
            }
            if (content) SnowImpl.get().content().reload();
            if (lang) SnowImpl.get().languages().reload();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "바뀐 설정을 적용하지 못했습니다.", e);
            problems.add(String.valueOf(e.getMessage()));
        } finally {
            REPORT.remove();
        }
        String names = String.join(", ", changed.stream().map(this::name).sorted().limit(5).toList()) + (changed.size() > 5 ? " 외 " + (changed.size() - 5) + "개" : "");
        plugin.getLogger().info("바뀐 파일을 다시 읽었습니다: " + names + (problems.isEmpty() ? "" : " (문제 " + problems.size() + "개)"));
        if (!notify) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.hasPermission("snowlib.admin")) continue;
            SnowText.of((problems.isEmpty() ? "<green>✔" : "<red>✘") + " <gray>다시 읽음: <white><files>").with("files", names).send(player);
            problems.stream().limit(5).forEach(problem -> SnowText.of("<yellow>- <problem>").with("problem", problem).send(player));
            if (problems.size() > 5) SnowText.of("<gray>나머지 " + (problems.size() - 5) + "개는 콘솔에 있습니다.").send(player);
        }
    }

    private String name(Path path) {
        Path plugins = plugin.getDataFolder().toPath().toAbsolutePath().normalize().getParent();
        return (path.startsWith(plugins) ? plugins.relativize(path) : path).toString().replace('\\', '/');
    }
}
