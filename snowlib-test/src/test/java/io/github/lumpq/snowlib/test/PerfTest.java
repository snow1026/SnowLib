package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.perf.PerfReport;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(20)
class PerfTest {
    private SnowTest test;

    @AfterEach
    void stop() { test.close(); }

    private static void sleep(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PerfReport.Section section(PerfReport report, String kind, String name) {
        return report.sections().stream().filter(section -> section.kind().equals(kind) && section.name().equals(name)).findFirst().orElseThrow(() -> new AssertionError(kind + " " + name + ": " + report));
    }

    @Test
    void measures() {
        test = SnowTest.start();
        Plugin plugin = MockBukkit.createMockPlugin("Mine");
        SnowRegistry.actions().register(plugin, "slow", (ctx, args) -> sleep(3));
        SnowScheduler.of(plugin).global().runTimer(1, 1, task -> {
            sleep(2);
            Perf.time(plugin, "안쪽", () -> sleep(2));
        });
        assertFalse(Perf.running());
        var future = Perf.measure(Duration.ofMillis(500));
        assertTrue(Perf.running());
        var kim = test.player("Kim");
        SnowRegistry.actions().run("slow", new io.github.lumpq.snowlib.action.ActionContext(kim, plugin, null));
        test.tick(10);
        PerfReport report = future.join();
        assertFalse(Perf.running(), "다 재면 꺼짐");
        PerfReport.Section inner = section(report, "plugin", "Mine 안쪽");
        PerfReport.Section task = section(report, "task", "Mine PerfTest");
        assertTrue(task.total() >= task.self() + inner.self() - 0.01, "안쪽 구간의 시간은 바깥의 직접 쓴 시간에서 빠짐");
        assertTrue(inner.calls() >= 8 && inner.self() >= 8 * 2, String.valueOf(inner));
        assertEquals(1, section(report, "action", "slow").calls());
        assertTrue(report.perTick() > 3);
    }

    @Test
    void warnsAboutSlowWork() {
        test = SnowTest.start(Map.of("perf.slow-ms", 20));
        Plugin plugin = MockBukkit.createMockPlugin("Mine");
        for (int i = 0; i < 3; i++) Perf.time(plugin, "무거운 일", () -> sleep(30));
        assertEquals(1, test.warnings().stream().filter(line -> line.contains("무거운 일")).count(), "같은 일은 1분에 한 번만 알림");
    }
}
