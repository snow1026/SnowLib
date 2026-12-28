package io.github.lumpq.snowlib;

import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.system.CustomEnchant;
import io.github.lumpq.snowlib.system.Pet;
import io.github.lumpq.snowlib.world.RoomLayout;
import io.github.lumpq.snowlib.action.SnowAction;
import io.github.lumpq.snowlib.combat.BossFight;
import io.github.lumpq.snowlib.combat.KeyCombo;
import io.github.lumpq.snowlib.combat.Waves;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.content.CustomItem;
import io.github.lumpq.snowlib.data.DataMap;
import io.github.lumpq.snowlib.data.PlayerData;
import io.github.lumpq.snowlib.data.SnowDatabase;
import io.github.lumpq.snowlib.event.EventBuilder;
import io.github.lumpq.snowlib.event.EventSubscription;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.flow.Channel;
import io.github.lumpq.snowlib.flow.Countdown;
import io.github.lumpq.snowlib.flow.Flow;
import io.github.lumpq.snowlib.flow.Limiter;
import io.github.lumpq.snowlib.flow.MatchQueue;
import io.github.lumpq.snowlib.flow.StateMachine;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.input.SnowForm;
import io.github.lumpq.snowlib.input.SnowInput;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowExecutor;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowSequence;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.system.Ability;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.system.Gauge;
import io.github.lumpq.snowlib.system.Objective;
import io.github.lumpq.snowlib.system.Stat;
import io.github.lumpq.snowlib.system.Status;
import io.github.lumpq.snowlib.system.Track;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.trade.Mailbox;
import io.github.lumpq.snowlib.trade.Shop;
import io.github.lumpq.snowlib.util.Cooldowns;
import io.github.lumpq.snowlib.world.BlockEdit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 플러그인 하나에 묶인 도구 모음입니다. 메서드마다 플러그인을 넘기지 않아도 되고, 여기서 만든 것은 플러그인이 꺼질 때 함께 정리됩니다.
 *
 * <pre>{@code
 * public final class MyPlugin extends JavaPlugin {
 *     private final SnowKit kit = SnowKit.of(this);
 *
 *     @Override
 *     public void onEnable() {
 *         kit.command("heal", command -> command.playerOnly().executes(ctx -> SnowPlayer.of(ctx.player()).heal()));
 *         kit.on(PlayerJoinEvent.class, event -> SnowPlayer.of(event.getPlayer()).title("<gold>환영합니다", ""));
 *         kit.every(Duration.ofMinutes(5), task -> SnowText.of("<yellow>저장했습니다").broadcast());
 *     }
 * }
 * }</pre>
 *
 * @param plugin 소유 플러그인
 */
public record SnowKit(Plugin plugin) {
    /**
     * 플러그인의 도구 모음을 만듭니다. 플러그인의 필드에서 바로 만들어도 됩니다.
     *
     * @param plugin 소유 플러그인
     * @return 도구 모음
     */
    public static SnowKit of(Plugin plugin) { return new SnowKit(plugin); }

    // ---- 이벤트와 명령어 ----
    /**
     * 이벤트를 받습니다.
     *
     * @param type 이벤트 클래스
     * @param handler 할 일
     * @param <E> 이벤트 타입
     * @return 그만 받을 때 쓰는 구독
     */
    public <E extends Event> EventSubscription on(Class<E> type, Consumer<E> handler) { return SnowEvents.on(plugin, type, handler); }

    /**
     * 우선순위, 조건, 횟수를 정해 이벤트를 받습니다.
     *
     * @param type 이벤트 클래스
     * @param <E> 이벤트 타입
     * @return 이벤트 builder
     */
    public <E extends Event> EventBuilder<E> events(Class<E> type) { return SnowEvents.on(plugin, type); }

    /**
     * 조건에 맞는 이벤트를 한 번 기다립니다.
     *
     * @param type 이벤트 클래스
     * @param filter 조건
     * @param timeout 최대로 기다릴 시간
     * @param <E> 이벤트 타입
     * @return 이벤트; 시간이 지나면 빈 값
     */
    public <E extends Event> CompletableFuture<Optional<E>> waitFor(Class<E> type, Predicate<E> filter, Duration timeout) { return SnowEvents.waitFor(plugin, type, filter, timeout); }

    /**
     * 명령어를 만들어 바로 등록합니다.
     *
     * @param name 이름
     * @param setup 명령어를 채울 함수
     * @return 등록한 명령어
     */
    public Commands command(String name, Consumer<Commands> setup) {
        Commands command = Commands.of(name);
        setup.accept(command);
        SnowRegistry.registerCommand(plugin, command);
        return command;
    }

    /**
     * 치환자를 등록합니다.
     *
     * @param key {@code <이름>}에 쓸 이름
     * @param resolver 보는 사람과 인자를 받아 글을 반환할 함수
     */
    public void placeholder(String key, BiFunction<CommandSender, List<String>, String> resolver) { SnowRegistry.registerPlaceholder(plugin, key, resolver); }

    /**
     * yml에서 쓸 수 있는 액션을 등록합니다.
     *
     * @param name 액션의 이름
     * @param action 할 일
     */
    public void action(String name, SnowAction action) { SnowRegistry.actions().register(plugin, name, action); }

    // ---- 시간 ----
    /** {@return 이 플러그인의 스케줄러} */
    public SnowScheduler scheduler() { return SnowScheduler.of(plugin); }

    /**
     * 전역 스레드에서 나중에 한 번 실행합니다.
     *
     * @param time 기다릴 시간
     * @param task 할 일
     * @return 취소할 수 있는 작업
     */
    public SnowTask later(Duration time, Runnable task) { return scheduler().global().after(time, task); }

    /**
     * 전역 스레드에서 되풀이합니다. 첫 번째도 간격만큼 기다립니다.
     *
     * @param time 간격
     * @param task 자신을 취소할 수 있는 작업을 받을 할 일
     * @return 취소할 수 있는 작업
     */
    public SnowTask every(Duration time, Consumer<SnowTask> task) {
        long ticks = Math.max(1, time.toMillis() / 50);
        return scheduler().global().runTimer(ticks, ticks, task);
    }

    /**
     * 엔티티를 다루는 실행기입니다.
     *
     * @param entity 엔티티
     * @return 실행기
     */
    public SnowExecutor entity(org.bukkit.entity.Entity entity) { return scheduler().entity(entity); }

    /**
     * 비동기로 값을 구하고 이어서 처리합니다.
     *
     * @param work 값을 구할 함수
     * @param <T> 값의 타입
     * @return 이어 붙일 수 있는 흐름
     */
    public <T> Flow<T> async(Supplier<T> work) { return Flow.async(plugin, work); }

    /** {@return 시간 순서대로 이어지는 일} */
    public SnowSequence sequence() { return SnowSequence.of(plugin); }

    /**
     * 카운트다운을 만듭니다.
     *
     * @param seconds 셀 시간(초)
     * @return 시작 전의 카운트다운
     */
    public Countdown countdown(int seconds) { return Countdown.of(plugin, seconds); }

    /**
     * 상태 머신을 만듭니다.
     *
     * @param type 상태로 쓸 타입
     * @param <S> 상태의 타입
     * @return 새 상태 머신
     */
    public <S> StateMachine<S> states(Class<S> type) { return StateMachine.of(plugin); }

    /**
     * 잠시 집중해야 끝나는 행동을 만듭니다.
     *
     * @param entity 행동할 엔티티
     * @param time 걸리는 시간
     * @return 시작 전의 행동
     */
    public Channel channel(LivingEntity entity, Duration time) { return Channel.of(plugin, entity, time); }

    /**
     * 자주 일어나는 일을 줄이는 제한기를 만듭니다.
     *
     * @param time 간격
     * @return 새 제한기
     */
    public Limiter limiter(Duration time) { return Limiter.of(plugin, time); }

    /**
     * 이 플러그인만 쓰는 대기시간 저장소를 가져옵니다.
     *
     * @param name 이름. 다른 플러그인과 겹쳐도 됨
     * @return 저장소
     */
    public Cooldowns cooldowns(String name) { return Cooldowns.of(plugin.getName() + ":" + name); }

    // ---- 화면과 입력 ----
    /**
     * GUI를 만듭니다.
     *
     * @param title MiniMessage 제목
     * @return 새 GUI
     */
    public SnowGui gui(String title) { return SnowGui.of(plugin, title); }

    /**
     * 상점을 만듭니다.
     *
     * @param title MiniMessage 제목
     * @return 새 상점
     */
    public Shop shop(String title) { return Shop.of(plugin, title); }

    /**
     * 여러 값을 입력받는 폼을 만듭니다.
     *
     * @param title 제목
     * @return 새 폼
     */
    public SnowForm form(String title) { return SnowForm.of(plugin, title); }

    /**
     * 플레이어에게 글을 하나 입력받습니다.
     *
     * @param player 플레이어
     * @param prompt 안내
     * @return 입력한 글; 취소하면 빈 값
     */
    public CompletableFuture<Optional<String>> ask(Player player, String prompt) { return SnowInput.of(plugin, prompt).ask(player); }

    // ---- 저장 ----
    /**
     * 설정 파일을 읽습니다.
     *
     * @param file 데이터 폴더 기준 파일 이름
     * @return 읽은 설정
     */
    public SnowConfig config(String file) { return SnowConfig.of(plugin, file).load(); }

    /**
     * SQLite 저장소를 엽니다.
     *
     * @param file 데이터 폴더 기준 파일 이름
     * @return 저장소. 같은 파일이면 같은 저장소
     */
    public SnowDatabase database(String file) { return SnowDatabase.sqlite(plugin, file); }

    /**
     * 플레이어마다의 데이터를 만듭니다. 접속할 때 읽고 나갈 때 저장합니다.
     *
     * @param name 데이터 이름
     * @param type 데이터 타입
     * @param defaults 처음 값
     * @param <T> 데이터 타입
     * @return 데이터 저장소
     */
    public <T> PlayerData<T> players(String name, Class<T> type, Supplier<T> defaults) { return PlayerData.builder(plugin, name, type, defaults).build(); }

    /**
     * 이름으로 찾는 데이터를 만듭니다. 워프나 상점처럼 개수가 많지 않은 데이터에 씁니다.
     *
     * @param name 데이터 이름
     * @param type 데이터 타입
     * @param <T> 데이터 타입
     * @return 데이터 저장소
     */
    public <T> DataMap<T> data(String name, Class<T> type) { return DataMap.of(plugin, name, type); }

    /**
     * 우편함을 {@code data.db}에 만듭니다.
     *
     * @param name 우편함의 이름
     * @return 우편함
     */
    public Mailbox mailbox(String name) { return Mailbox.of(plugin, database("data.db"), name); }

    /**
     * 이 플러그인의 키를 만듭니다.
     *
     * @param name 이름
     * @return 키
     */
    public NamespacedKey key(String name) { return new NamespacedKey(plugin, name.toLowerCase(Locale.ROOT)); }

    // ---- 게임 ----
    /**
     * 능력치를 정의합니다.
     *
     * @param name 이름
     * @return builder
     */
    public Stat.Builder stat(String name) { return Stat.builder(plugin, name); }

    /**
     * 게이지를 정의합니다.
     *
     * @param name 이름
     * @return builder
     */
    public Gauge.Builder gauge(String name) { return Gauge.builder(plugin, name); }

    /**
     * 상태를 정의합니다.
     *
     * @param name 이름
     * @return builder
     */
    public Status.Builder status(String name) { return Status.builder(plugin, name); }

    /**
     * 기술을 정의합니다.
     *
     * @param name 이름
     * @return builder
     */
    public Ability.Builder ability(String name) { return Ability.builder(plugin, name); }

    /**
     * 트랙을 정의합니다.
     *
     * @param name 이름
     * @return builder
     */
    public Track.Builder track(String name) { return Track.builder(plugin, name); }

    /**
     * 재화를 정의합니다.
     *
     * @param name 이름
     * @return builder
     */
    public Currency.Builder currency(String name) { return Currency.builder(plugin, name); }

    /**
     * 목표를 정의합니다.
     *
     * @param name 이름
     * @return builder
     */
    public Objective.Builder objective(String name) { return Objective.builder(plugin, name); }

    /**
     * 커스텀 아이템을 정의합니다.
     *
     * @param name 이름
     * @return builder
     */
    public CustomItem.Builder item(String name) { return CustomItem.builder(plugin, name); }

    /**
     * 번역 파일을 읽습니다.
     *
     * @param standard 기본 언어; 예: {@code ko_kr}
     * @param more JAR에 함께 넣은 다른 언어
     * @return 번역
     */
    public SnowLang lang(String standard, String... more) { return SnowLang.load(plugin, standard, more); }

    /**
     * 커스텀 인챈트를 만듭니다.
     *
     * @param name 이름
     * @return 새 builder
     */
    public CustomEnchant.Builder enchant(String name) { return CustomEnchant.builder(plugin, name); }

    /**
     * 펫을 만듭니다.
     *
     * @param name 이름
     * @return 새 builder
     */
    public Pet.Builder pet(String name) { return Pet.builder(plugin, name); }

    /**
     * 커스텀 몹을 만듭니다.
     *
     * @param name 이름
     * @param type 바탕이 되는 바닐라 몹
     * @return 새 builder
     */
    public CustomMob.Builder mob(String name, String type) { return CustomMob.builder(plugin, name, type); }

    /** {@return 방을 이어 만드는 새 배치} */
    public RoomLayout rooms() { return RoomLayout.of(plugin); }

    /** {@return 클릭 순서로 기술을 쓰는 조합 묶음} */
    public KeyCombo combo() { return KeyCombo.of(plugin); }

    /**
     * 보스전을 만듭니다.
     *
     * @param boss 이미 소환한 보스
     * @return 시작 전의 보스전
     */
    public BossFight boss(LivingEntity boss) { return BossFight.of(plugin, boss); }

    /**
     * 웨이브를 만듭니다.
     *
     * @param count 웨이브의 수
     * @return 시작 전의 웨이브
     */
    public Waves waves(int count) { return Waves.of(plugin, count); }

    /**
     * 대기열을 만듭니다.
     *
     * @param teams 팀의 수
     * @param size 한 팀의 인원
     * @return 새 대기열
     */
    public MatchQueue queue(int teams, int size) { return MatchQueue.of(plugin, teams, size); }

    /** {@return 많은 블록을 나누어 바꾸는 작업} */
    public BlockEdit edit() { return BlockEdit.of(plugin); }
}
