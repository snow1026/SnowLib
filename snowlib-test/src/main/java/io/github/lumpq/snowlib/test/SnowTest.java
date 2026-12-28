package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.core.platform.PlatformLoader;
import io.github.lumpq.snowlib.util.SnowTime;
import io.github.lumpq.snowlib.world.Sight;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.simulate.entity.PlayerSimulation;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * 서버를 켜지 않고 SnowLibrary를 쓰는 플러그인을 시험합니다. MockBukkit의 가짜 서버에 진짜 SnowLibrary를 켜므로 기술, 피해, 상태,
 * GUI, 명령어, 번역, 몹의 행동이 서버에서와 같은 코드로 돌아갑니다.
 *
 * <pre>{@code
 * @Test
 * void fireball() {
 *     try (SnowTest test = SnowTest.start()) {
 *         MyPlugin plugin = test.load(MyPlugin.class);
 *         PlayerMock player = test.player("Snow");
 *         Zombie zombie = test.spawn(Zombie.class, 5, 0); // 플레이어에서 동쪽으로 5칸
 *         Ability.fromId("fireball").learn(player, 1);
 *         Ability.fromId("fireball").cast(player);
 *         test.pass(Duration.ofSeconds(2));                // 기다리지 않고 2초를 보냄
 *         assertTrue(zombie.getHealth() < 20);
 *     }
 * }
 * }</pre>
 *
 * <p>시간은 {@link #tick(int)}과 {@link #pass(Duration)}으로만 흐릅니다. 대기시간과 상태의 남은 시간도 함께 흐르므로 실제로 기다릴
 * 필요가 없습니다.
 *
 * <p>MockBukkit의 {@code damage()}는 이벤트 없이 체력만 줄입니다. 바닐라 피해는 {@link #hit(LivingEntity, LivingEntity, double)}이나
 * {@link io.github.lumpq.snowlib.combat.Combat#damage(LivingEntity, LivingEntity, double)}로 주세요. MockBukkit이 아직 지원하지
 * 않는 메서드를 부르면 JUnit이 실패가 아니라 건너뜀(skipped)으로 표시하므로 결과에서 건너뛴 시험이 없는지 확인하세요.
 *
 * <p>물리 계산과 클라이언트 화면은 없습니다. 밀려나거나 떨어지지 않고, 블록은 모두 꽉 찬 정육면체로 보며, 리소스팩은 만들지만 보내지
 * 않습니다. MockBukkit은 플러그인의 하위 클래스를 만들므로 시험할 플러그인의 메인 클래스는 {@code final}일 수 없습니다.
 */
@SuppressWarnings("unused")
public final class SnowTest implements AutoCloseable {
    private static final Logger ROOT = Logger.getLogger(""); // 서버와 플러그인의 로그가 모두 지나감

    private final ServerMock server;
    private final WorldMock world;
    private final TestPlatform platform = new TestPlatform();
    private final List<LogRecord> logs = new ArrayList<>();
    private final Handler collector = new Handler() {
        @Override
        public void publish(LogRecord record) {
            if (record.getLevel().intValue() >= Level.WARNING.intValue()) synchronized (logs) {
                logs.add(record);
            }
        }

        @Override public void flush() {}

        @Override public void close() {}
    };
    private final long began = System.currentTimeMillis();
    private long ticks;

    private SnowTest() {
        server = MockBukkit.mock();
        SnowTime.source(() -> began + ticks * 50);
        Sight.eyes(new TestEyes());
        ROOT.addHandler(collector);
        world = new TestWorld(server);
        server.addWorld(world);
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) world.loadChunk(x, z);
        PlatformLoader.use(platform);
        MockBukkit.loadWith(TestLibrary.class, new ByteArrayInputStream("""
                name: SnowLibrary
                version: test
                main: io.github.lumpq.snowlib.test.TestLibrary
                api-version: '1.21'
                """.getBytes(StandardCharsets.UTF_8)));
        tick(2);
    }

    /**
     * 가짜 서버와 SnowLibrary를 켭니다. 끝나면 {@link #close()}를 불러야 하므로 {@code try}와 함께 쓰세요.
     *
     * @return 시험 환경
     */
    public static SnowTest start() { return start(Map.of()); }

    /**
     * SnowLibrary의 config.yml을 바꿔 가짜 서버를 켭니다.
     *
     * @param config 설정의 경로와 값. 예: {@code Map.of("network.enabled", true)}
     * @return 켜진 서버
     */
    public static SnowTest start(Map<String, ?> config) {
        TestLibrary.extra = Map.copyOf(config);
        try {
            return new SnowTest();
        } catch (RuntimeException | Error e) {
            reset();
            throw e;
        }
    }

    /**
     * 플러그인을 켭니다. {@code plugin.yml}은 클래스 경로에서 찾습니다.
     *
     * @param type 메인 클래스
     * @param <T> 메인 클래스
     * @return 켜진 플러그인
     */
    public <T extends JavaPlugin> T load(Class<T> type) {
        T plugin = MockBukkit.load(type);
        tick(1);
        Snow.get().pack().build(); // 플러그인이 등록한 텍스처와 HUD까지 포함
        tick(1);
        return plugin;
    }

    /**
     * MockBukkit의 가짜 서버입니다. 여기에 없는 것은 직접 다룰 수 있습니다.
     *
     * @return 서버
     */
    public ServerMock server() { return server; }

    /**
     * 평평한 기본 월드입니다.
     *
     * @return 월드
     */
    public WorldMock world() { return world; }

    /**
     * 0, 0에서 이만큼 떨어진 바닥 위의 위치입니다.
     *
     * @param x 동쪽으로
     * @param z 남쪽으로
     * @return 블록 가운데
     */
    public Location at(int x, int z) { return new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1, z + 0.5); }

    /**
     * 서바이벌 모드의 플레이어를 0, 0에 접속시킵니다. 남쪽을 봅니다.
     *
     * @param name 이름
     * @return 플레이어
     */
    public PlayerMock player(String name) {
        PlayerMock player = server.addPlayer(name);
        player.setGameMode(GameMode.SURVIVAL);
        player.teleport(at(0, 0));
        tick(2);
        messages(player); // 접속 알림은 시험과 관계없음
        return player;
    }

    /**
     * 엔티티를 소환합니다.
     *
     * @param type 종류; 예: {@code Zombie.class}
     * @param x 0, 0에서 동쪽으로
     * @param z 0, 0에서 남쪽으로
     * @param <T> 종류
     * @return 엔티티
     */
    public <T extends Entity> T spawn(Class<T> type, int x, int z) { return world.spawn(at(x, z), type); }

    // ---- 시간 ----
    /**
     * 틱을 보냅니다. 예약한 작업과 시간이 함께 흐릅니다.
     *
     * @param count 틱 수
     * @throws AssertionError SnowLibrary의 스케줄러로 예약한 작업에서 오류가 난 경우
     */
    public void tick(int count) {
        for (int i = 0; i < count; i++) {
            ticks++;
            platform.walker.tick();
            server.getScheduler().performOneTick();
            platform.clock.tick();
        }
    }

    /**
     * 시간을 보냅니다.
     *
     * @param time 시간; 1틱(0.05초) 단위로 올림
     */
    public void pass(Duration time) { tick((int) Math.ceilDiv(time.toMillis(), 50)); }

    /**
     * 조건이 맞을 때까지 시간을 보냅니다. 비동기 작업을 기다릴 때도 쓸 수 있습니다.
     *
     * @param limit 게임 안에서 기다릴 가장 긴 시간
     * @param condition 기다릴 조건
     * @return 시간 안에 맞았으면 {@code true}
     */
    public boolean until(Duration limit, BooleanSupplier condition) {
        for (long left = Math.ceilDiv(limit.toMillis(), 50); left >= 0; left--) {
            if (condition.getAsBoolean()) return true;
            tick(1);
            try {
                Thread.sleep(1); // 저장소처럼 다른 스레드에서 도는 작업에 차례를 줌
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    // ---- 플레이어가 하는 일 ----
    /**
     * 때립니다. SnowLibrary의 피해 단계와 전투 상태가 모두 적용됩니다.
     *
     * @param attacker 공격자
     * @param victim 맞는 쪽
     * @param damage 피해
     * @return 실제로 줄어든 체력
     */
    public double hit(LivingEntity attacker, LivingEntity victim, double damage) {
        double before = victim.getHealth();
        victim.setNoDamageTicks(0);
        platform.strike(victim, damage, attacker);
        return before - victim.getHealth();
    }

    /**
     * 열린 창의 칸을 누릅니다.
     *
     * @param player 플레이어
     * @param slot 칸; {@link io.github.lumpq.snowlib.gui.SnowGui#slot(int, int)}으로 구할 수 있음
     * @return 클릭 이벤트
     */
    public InventoryClickEvent click(PlayerMock player, int slot) { return click(player, slot, ClickType.LEFT); }

    /**
     * 열린 창의 칸을 누릅니다.
     *
     * @param player 플레이어
     * @param slot 칸
     * @param type 누르는 방법
     * @return 클릭 이벤트
     */
    public InventoryClickEvent click(PlayerMock player, int slot, ClickType type) {
        InventoryClickEvent event = new PlayerSimulation(player).simulateInventoryClick(player.getOpenInventory(), type, slot);
        tick(1);
        return event;
    }

    /**
     * 열린 창의 아이템을 봅니다.
     *
     * @param player 플레이어
     * @param slot 칸
     * @return 아이템; 비어 있으면 {@code null}
     */
    public ItemStack item(PlayerMock player, int slot) { return player.getOpenInventory().getItem(slot); }

    /**
     * 열린 창의 제목을 봅니다.
     *
     * @param player 플레이어
     * @return 색을 뺀 제목
     */
    public String title(PlayerMock player) { return plain(player.getOpenInventory().title()); }

    /**
     * 명령어를 실행합니다.
     *
     * @param player 플레이어
     * @param line {@code /}를 뺀 명령어
     * @return 찾아서 실행했으면 {@code true}
     */
    public boolean command(PlayerMock player, String line) {
        boolean found = player.performCommand(line);
        tick(1);
        return found;
    }

    /**
     * 지난번에 읽은 뒤 받은 채팅을 읽습니다.
     *
     * @param player 플레이어
     * @return 색을 뺀 글, 받은 순서
     */
    public List<String> messages(PlayerMock player) {
        List<String> result = new ArrayList<>();
        for (Component next = player.nextComponentMessage(); next != null; next = player.nextComponentMessage()) result.add(plain(next));
        return result;
    }

    /**
     * 지난번에 읽은 뒤 액션바에 표시된 글을 읽습니다.
     *
     * @param player 플레이어
     * @return 색을 뺀 글, 표시된 순서
     */
    public List<String> actionBars(PlayerMock player) {
        List<String> result = new ArrayList<>();
        for (Component next = player.nextActionBar(); next != null; next = player.nextActionBar()) result.add(plain(next));
        return result;
    }

    // ---- 확인 ----
    /**
     * 받은 채팅에 이 글이 있는지 확인합니다. 읽은 채팅은 비워집니다.
     *
     * @param player 플레이어
     * @param part 들어 있어야 하는 글
     * @throws AssertionError 없는 경우; 받은 채팅을 모두 알려 줌
     */
    public void assertMessage(PlayerMock player, String part) {
        List<String> all = messages(player);
        if (all.stream().noneMatch(line -> line.contains(part))) throw new AssertionError(player.getName() + "이(가) '" + part + "'을(를) 받지 못했습니다. 받은 글: " + all);
    }

    /**
     * 지금까지 콘솔에 나온 경고와 오류입니다. 잘못 적은 yml도 여기에 나옵니다.
     *
     * @return 글 목록
     */
    public List<String> warnings() {
        synchronized (logs) {
            return logs.stream().map(record -> record.getMessage() + (record.getThrown() == null ? "" : " (" + record.getThrown() + ")")).toList();
        }
    }

    /**
     * 경고나 오류가 없었는지 확인합니다.
     *
     * @throws AssertionError 있었던 경우
     */
    public void assertNoWarnings() {
        List<String> all = warnings();
        if (!all.isEmpty()) throw new AssertionError("콘솔에 경고가 있습니다:\n- " + String.join("\n- ", all));
    }

    private static String plain(Component text) { return PlainTextComponentSerializer.plainText().serialize(text); }

    private static void reset() {
        for (Handler handler : ROOT.getHandlers()) if (handler.getClass().getEnclosingClass() == SnowTest.class) ROOT.removeHandler(handler);
        if (MockBukkit.isMocked()) MockBukkit.unmock();
        PlatformLoader.use(null);
        SnowTime.source(null);
        Sight.eyes(null);
    }

    /** 서버를 끄고 시계를 되돌립니다. */
    @Override
    public void close() { reset(); }
}
