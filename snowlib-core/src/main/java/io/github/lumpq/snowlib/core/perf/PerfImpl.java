package io.github.lumpq.snowlib.core.perf;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.perf.PerfReport;
import io.github.lumpq.snowlib.perf.SnowPerf;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAccumulator;
import java.util.concurrent.atomic.LongAdder;

/** 구간마다의 시간을 모음. 재는 중이 아니면 open이 volatile 변수 하나만 읽고 끝남 */
public final class PerfImpl implements SnowPerf {
    private static final Perf.Span NOTHING = () -> {};
    private static final int WINDOW = 100; // TPS를 구하는 틱 수
    private static volatile boolean on;
    private static volatile PerfImpl current;

    private record Key(String kind, String name, boolean async) {}

    private static final class Sum {
        final LongAdder calls = new LongAdder();
        final LongAdder total = new LongAdder();
        final LongAdder self = new LongAdder();
        final LongAccumulator max = new LongAccumulator(Math::max, 0);
    }

    /** 한 번의 측정 */
    private static final class Run {
        final Map<Key, Sum> sums = new ConcurrentHashMap<>();
        final long start = System.nanoTime();
        long tick;
    }

    private static final ThreadLocal<Open> INNER = new ThreadLocal<>();

    private final class Open implements Perf.Span {
        private final String kind;
        private final String name;
        private final Open outer = INNER.get();
        private long inside; // 안쪽 구간이 쓴 시간
        private final long start;

        Open(String kind, String name) {
            this.kind = kind;
            this.name = name;
            INNER.set(this);
            start = System.nanoTime();
        }

        @Override
        public void close() {
            long time = System.nanoTime() - start;
            if (outer == null) INNER.remove();
            else INNER.set(outer);
            if (outer != null) outer.inside += time;
            add(kind, name, time, time - inside);
        }
    }

    private final Plugin plugin;
    private final Set<Run> runs = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> warned = new ConcurrentHashMap<>();
    private final long[] marks = new long[WINDOW];
    private volatile long ticks;
    private volatile double tps = 20;
    private volatile long slow; // 나노초. 0이면 알리지 않음

    public PerfImpl(Plugin plugin) {
        this.plugin = plugin;
        current = this;
    }

    public static void defaults(SnowConfig config) {
        config.defaults("perf.slow-ms", 0, "작업 하나가 이 시간(밀리초)보다 오래 걸리면 콘솔에 알림. 0이면 재지 않음. 늘 켜 둔다면 20쯤을 권장");
    }

    public void start(SnowConfig config) {
        slow = TimeUnit.MILLISECONDS.toNanos(Math.max(0, config.getLong("perf.slow-ms", 0)));
        config.onReload(() -> {
            slow = TimeUnit.MILLISECONDS.toNanos(Math.max(0, config.getLong("perf.slow-ms", 0)));
            refresh();
        });
        refresh();
        SnowScheduler.of(plugin).global().runTimer(1, 1, task -> tick());
    }

    public void stop() {
        on = false;
        runs.clear();
        if (current == this) current = null;
    }

    private void refresh() { on = slow > 0 || !runs.isEmpty(); }

    private void tick() {
        long now = System.nanoTime();
        int at = (int) (ticks % WINDOW);
        long old = marks[at];
        marks[at] = now;
        long count = ++ticks;
        if (old != 0) tps = Math.min(20, WINDOW * 1e9 / (now - old));
        else if (count > 20) tps = Math.min(20, (count - 1) * 1e9 / (now - marks[0]));
    }

    // ---- 재기 ----
    /** 라이브러리 안에서 쓰는 빠른 길. 이름을 만드는 비용도 아끼려면 먼저 {@link #on()}을 확인할 것 */
    public static Perf.Span span(String kind, String name) {
        PerfImpl now = current;
        return on && now != null ? now.new Open(kind, name) : NOTHING;
    }

    public static boolean on() { return on; }

    /** 람다의 이름에서 어느 클래스에서 만들었는지만 남김 */
    public static String origin(Object code) {
        String name = code.getClass().getName();
        int lambda = name.indexOf("$$Lambda");
        if (lambda >= 0) name = name.substring(0, lambda);
        return name.substring(name.lastIndexOf('.') + 1);
    }

    @Override
    public boolean running() { return on; }

    @Override
    public Perf.Span open(String kind, String name) { return span(kind, name); }

    private void add(String kind, String name, long total, long self) {
        boolean async = !ticking();
        if (!runs.isEmpty()) {
            Key key = new Key(kind, name, async);
            for (Run run : runs) {
                Sum sum = run.sums.computeIfAbsent(key, ignored -> new Sum());
                sum.calls.increment();
                sum.total.add(total);
                sum.self.add(self);
                sum.max.accumulate(total);
            }
        }
        long limit = slow;
        if (limit <= 0 || self < limit || async) return;
        long now = System.nanoTime();
        String text = kind + " " + name;
        Long last = warned.get(text);
        if (last != null && now - last < TimeUnit.MINUTES.toNanos(1)) return;
        if (warned.size() > 1000) warned.clear();
        warned.put(text, now);
        plugin.getLogger().warning("느린 작업: " + text + " " + self / 1_000_000 + "ms (한 틱은 50ms)");
    }

    /** 게임을 진행하는 스레드인지. Folia는 구역마다 다른 스레드가 진행함 */
    private static boolean ticking() { return Bukkit.isPrimaryThread(); }

    @Override
    public CompletableFuture<PerfReport> measure(Duration length) {
        if (length.isNegative() || length.isZero() || length.compareTo(Duration.ofHours(1)) > 0) throw new IllegalArgumentException("측정 시간은 1시간까지입니다: " + length);
        Run run = new Run();
        run.tick = ticks;
        runs.add(run);
        refresh();
        CompletableFuture<PerfReport> result = new CompletableFuture<>();
        SnowScheduler.of(plugin).global().after(length, () -> {
            runs.remove(run);
            refresh();
            long time = System.nanoTime() - run.start;
            long passed = ticks - run.tick;
            List<PerfReport.Section> sections = run.sums.entrySet().stream().map(entry -> new PerfReport.Section(entry.getKey().kind(), entry.getKey().name(), entry.getKey().async(),
                    entry.getValue().calls.sum(), entry.getValue().total.sum() / 1e6, entry.getValue().self.sum() / 1e6, entry.getValue().max.get() / 1e6)).sorted(Comparator.comparingDouble(PerfReport.Section::self).reversed()).toList();
            result.complete(new PerfReport(Duration.ofNanos(time), passed, Math.min(20, passed * 1e9 / time), mspt(), sections));
        });
        return result;
    }

    @Override
    public double tps() { return tps; }

    @Override
    public double mspt() {
        try { // Paper에만 있음
            return ((Number) Bukkit.getServer().getClass().getMethod("getAverageTickTime").invoke(Bukkit.getServer())).doubleValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }
}
