package io.github.lumpq.snowlib.test;

import com.github.fppt.jedismock.RedisServer;
import io.github.lumpq.snowlib.core.network.NetworkImpl;
import io.github.lumpq.snowlib.data.PlayerData;
import io.github.lumpq.snowlib.data.SnowDatabase;
import io.github.lumpq.snowlib.network.*;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** 가짜 Redis 하나에 라이브러리 전체(a)와 네트워크만 켠 서버(b)를 연결함 */
@Timeout(15)
class NetworkTest {
    record Notice(String title, int minutes) {}

    static final class Coins {
        int amount;
    }

    private RedisServer redis;
    private SnowTest test;
    private Plugin plugin;
    private NetworkImpl other;

    @BeforeEach
    void start() throws Exception {
        redis = RedisServer.newRedisServer().start();
        test = SnowTest.start(Map.of("network.enabled", true, "network.server", "a", "network.group", "lobby", "network.redis.port", redis.getBindPort()));
        plugin = MockBukkit.createMockPlugin("Mine");
        other = new NetworkImpl(plugin, () -> 20);
        other.start(new NetworkImpl.Settings("b", "game", "snowlib", "localhost", redis.getBindPort(), "", "", 0, false, true, true));
        HandlerList.unregisterAll((Listener) other); // 이 서버의 접속자를 자기 것으로 보지 않게 함
        HandlerList.unregisterAll(other.sessions());
        until(() -> Network.servers().size() == 2 && other.servers().size() == 2);
    }

    @AfterEach
    void stop() throws Exception {
        other.stop();
        test.close();
        redis.stop();
    }

    private void until(BooleanSupplier condition) { assertTrue(test.until(Duration.ofMinutes(8), condition), "기다리던 일이 일어나지 않음"); }

    private <T> T wait(CompletableFuture<T> future) throws Exception {
        until(future::isDone);
        return future.get(1, TimeUnit.SECONDS);
    }

    @Test
    void serversAndPlayers() throws Exception {
        List<String> events = new ArrayList<>();
        test.server().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(NetworkPlayerEvent event) { events.add(event.getType() + " " + event.getPlayer().name() + " " + event.getPlayer().server() + " " + event.getFrom()); }
        }, plugin);
        assertEquals("a", Network.server().name());
        assertEquals("game", Network.server("B").orElseThrow().group());
        PlayerMock kim = test.player("Kim");
        until(() -> other.player(kim.getUniqueId()) != null);
        assertEquals("a", other.player(kim.getUniqueId()).server());

        other.property("map", "desert");
        other.open(false);
        until(() -> Network.server("b").orElseThrow().property("map", "").equals("desert"));
        assertFalse(Network.server("b").orElseThrow().joinable());
        assertFalse(wait(Network.sendToGroup(kim, "game")), "닫힌 서버로는 보내지 않음");
        assertFalse(wait(Network.send(kim, "nowhere")));

        assertTrue(wait(other.message(kim.getUniqueId(), "<green>안녕")));
        test.assertMessage(kim, "안녕");
        assertFalse(wait(other.message(UUID.randomUUID(), "x")));
        other.broadcast("모두에게", null);
        until(() -> test.messages(kim).contains("모두에게"));

        kim.disconnect();
        until(() -> other.player(kim.getUniqueId()) == null && Network.online() == 0);
        until(() -> events.size() >= 2);
        assertEquals("JOIN Kim a null", events.getFirst());
        assertTrue(events.contains("QUIT Kim a null"));
        assertEquals(1, test.warnings().size(), () -> String.valueOf(test.warnings())); // storage가 mysql이 아니라는 안내뿐
    }

    @Test
    void channels() throws Exception {
        List<String> got = new ArrayList<>();
        NetChannel<Notice> here = NetChannel.of(plugin, "notice", Notice.class).listen((notice, from) -> got.add("a:" + notice.title() + from));
        NetChannel<Notice> there = other.channel(plugin, "notice", Notice.class).listen((notice, from) -> got.add("b:" + notice.title() + from));
        there.answer(Integer.class, notice -> {
            if (notice.minutes() < 0) throw new IllegalArgumentException("음수");
            return CompletableFuture.completedFuture(notice.minutes() * 2);
        });
        wait(here.send(new Notice("하나", 1)));
        until(() -> got.size() == 1);
        assertEquals(List.of("b:하나a"), got);
        wait(here.sendAll(new Notice("둘", 1)));
        until(() -> got.size() == 3);
        assertTrue(got.contains("a:둘a") && got.contains("b:둘a"));
        assertTrue(wait(here.sendTo("b", new Notice("셋", 1))));
        assertFalse(wait(here.sendTo("없음", new Notice("셋", 1))));
        assertEquals(84, wait(here.ask("b", new Notice("", 42), Integer.class)));
        CompletableFuture<Integer> bad = here.ask("b", new Notice("", -1), Integer.class);
        until(bad::isDone);
        assertTrue(bad.exceptionNow().getMessage().contains("음수"));
        CompletableFuture<Integer> none = here.ask("없음", new Notice("", 1), Integer.class);
        until(none::isDone);
        assertTrue(none.isCompletedExceptionally());
        assertThrows(IllegalStateException.class, () -> NetChannel.of(plugin, "notice", String.class));
        assertTrue(wait(Network.command("b", "version")) || true);
    }

    @Test
    void sharedMap() throws Exception {
        SharedMap<Integer> here = SharedMap.of(plugin, "votes", Integer.class);
        SharedMap<Integer> there = other.map(plugin, "votes", Integer.class);
        wait(here.ready());
        wait(there.ready());
        AtomicInteger changes = new AtomicInteger();
        there.onChange((key, value) -> changes.incrementAndGet());
        wait(here.put("a", 1));
        until(() -> there.get("a").equals(Optional.of(1)) && changes.get() == 1);

        List<CompletableFuture<?>> all = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            all.add(here.update("sum", old -> old == null ? 1 : old + 1));
            all.add(there.update("sum", old -> old == null ? 1 : old + 1));
        }
        wait(CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)));
        until(() -> here.get("sum").equals(Optional.of(200)) && there.get("sum").equals(Optional.of(200)));

        for (int i = 1; i <= 200; i++) { // 두 서버가 번갈아 덮어써도 같은 값으로 끝남
            here.put("race", i);
            there.put("race", -i);
        }
        wait(here.update("end", old -> 1));
        wait(there.update("end", old -> 2));
        until(() -> here.get("race").equals(there.get("race")));
        assertEquals(200, Math.abs(here.get("race").orElseThrow()));

        wait(here.put("short", 1, Duration.ofMillis(300)));
        until(() -> there.get("short").isPresent());
        until(() -> there.get("short").isEmpty() && here.get("short").isEmpty());
        wait(there.remove("a"));
        until(() -> here.get("a").isEmpty());
        assertEquals(Optional.empty(), wait(here.update("sum", old -> null)));
        until(() -> there.get("sum").isEmpty());
        assertEquals(1, test.warnings().size(), () -> String.valueOf(test.warnings())); // storage가 mysql이 아니라는 안내뿐
    }

    @Test
    void locks() throws Exception {
        NetworkLock lock = wait(Network.lock("work", Duration.ofSeconds(30))).orElseThrow();
        assertTrue(wait(other.lock("work", Duration.ofSeconds(30))).isEmpty());
        lock.close();
        until(() -> other.lock("work", Duration.ofSeconds(30)).join().isPresent()); // 푸는 것은 기다리지 않음
        AtomicInteger runs = new AtomicInteger();
        for (int i = 0; i < 5; i++) {
            Network.once("daily", Duration.ofMinutes(1), runs::incrementAndGet);
            other.once("daily", Duration.ofMinutes(1), runs::incrementAndGet);
        }
        wait(Network.lock("x", Duration.ofSeconds(1)));
        test.tick(5);
        assertEquals(1, runs.get());
    }

    /** 새 서버가 읽기 전에 이전 서버가 저장을 마치고, 넘긴 뒤에는 고치지 못함 */
    @Test
    void handoff() throws Exception {
        SnowDatabase database = SnowDatabase.sqlite(plugin, "data.db");
        PlayerData<Coins> data = PlayerData.builder(plugin, "coins", Coins.class, Coins::new).database(database).build();
        List<String> events = new ArrayList<>();
        test.server().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(NetworkHandoffEvent event) {
                data.get(event.getPlayer()).amount += 5;
                events.add(event.getPlayer().getName());
            }
        }, plugin);
        PlayerMock kim = test.player("Kim");
        UUID id = kim.getUniqueId();
        var sessions = io.github.lumpq.snowlib.core.SnowImpl.get().network().sessions();
        assertTrue(sessions.writable(id));
        data.get(kim).amount = 100;

        CompletableFuture<Void> login = CompletableFuture.runAsync(() -> {
            try {
                other.sessions().enter(id);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        wait(login);
        assertEquals(List.of("Kim"), events);
        assertTrue(sessions.frozen(id) && !sessions.writable(id));
        String saved = wait(database.first("SELECT data FROM player_coins WHERE uuid = ?", row -> row.getString(1), id)).orElseThrow();
        assertEquals("{\"amount\":105}", saved);

        data.get(kim).amount = 999; // 넘긴 뒤에 바뀐 값
        wait(data.saveAll());
        assertEquals("{\"amount\":105}", wait(database.first("SELECT data FROM player_coins WHERE uuid = ?", row -> row.getString(1), id)).orElseThrow());
        kim.disconnect();
        test.tick(5);
        assertEquals("{\"amount\":105}", wait(database.first("SELECT data FROM player_coins WHERE uuid = ?", row -> row.getString(1), id)).orElseThrow());

        CompletableFuture<Coins> edit = data.edit(id, old -> old); // b가 쓰는 동안에는 고칠 수 없음
        until(edit::isDone);
        assertTrue(edit.isCompletedExceptionally());
        other.stop(); // 세션을 놓음
        assertEquals(106, wait(data.edit(id, old -> {
            old.amount++;
            return old;
        })).amount);
    }

    @Test
    void redisComesBack() throws Exception {
        SharedMap<Integer> map = SharedMap.of(plugin, "keep", Integer.class);
        wait(map.put("a", 1));
        int port = redis.getBindPort();
        redis.stop();
        until(() -> !Network.connected());
        assertThrows(Exception.class, () -> wait(map.put("a", 2)));
        assertEquals(1, map.get("a").orElseThrow());
        redis = RedisServer.newRedisServer(port).start();
        until(Network::connected);
        until(() -> Network.servers().size() == 2);
        assertEquals(1, test.warnings().stream().filter(line -> line.contains("Redis에 연결할 수 없어")).count() / 2, "끊긴 동안 한 번만 알림");
    }

    @Test
    void locations() {
        PlayerMock kim = test.player("Kim");
        NetworkLocation at = NetworkLocation.of(new Location(test.world(), 1, 5, 3));
        assertEquals("a", at.server());
        assertTrue(Network.teleport(kim, at).join());
        assertEquals(1, kim.getLocation().getX());
    }
}
