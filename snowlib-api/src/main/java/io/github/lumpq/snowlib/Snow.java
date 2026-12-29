package io.github.lumpq.snowlib;

import io.github.lumpq.snowlib.ai.SnowBrains;
import io.github.lumpq.snowlib.combat.SnowCombat;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.content.SnowContent;
import io.github.lumpq.snowlib.data.PlayerData;
import io.github.lumpq.snowlib.data.SnowDatabase;
import io.github.lumpq.snowlib.event.EventBuilder;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.input.FormResult;
import io.github.lumpq.snowlib.input.SnowForm;
import io.github.lumpq.snowlib.input.SnowInput;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.lookup.GameLookup;
import io.github.lumpq.snowlib.pack.SnowPack;
import io.github.lumpq.snowlib.registry.*;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.SnowSystems;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.Cooldowns;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * SnowLibrary의 공개 서비스 진입점입니다.
 *
 * <p>서버에서 SnowLibrary 플러그인이 활성화된 뒤 {@link #get()}으로 서비스에 접근할 수 있습니다.
 * 플러그인별 리소스나 등록 항목을 만드는 메서드에는 해당 플러그인의 {@link Plugin}을 전달해야 하며,
 * 소유 플러그인이 비활성화되면 라이브러리가 관련 작업과 등록 항목을 정리합니다.
 *
 * <p>대부분의 기능은 이 인터페이스의 팩토리 또는 각 API 타입의 정적 편의 메서드로 사용할 수 있습니다.
 */
@SuppressWarnings("unused")
public interface Snow {
    /**
     * 현재 서버에 설치된 SnowLibrary의 서비스 인스턴스를 반환합니다.
     *
     * @return 활성화된 SnowLibrary 서비스
     * @throws IllegalStateException SnowLibrary가 아직 활성화되지 않았거나 이미 비활성화된 경우
     */
    static Snow get() {
        return SnowProvider.get();
    }

    /**
     * 지정한 플러그인에 귀속된 스케줄러를 반환합니다.
     *
     * <p>플러그인이 비활성화될 때 해당 스케줄러에 등록된 작업은 취소됩니다.
     *
     * @param owner 작업을 소유할 플러그인
     * @return 플러그인 범위 스케줄러
     */
    SnowScheduler scheduler(Plugin owner);

    /**
     * 명령어 등록 및 조회용 registry를 반환합니다.
     *
     * @return command registry
     */
    CommandRegistry commands();

    /**
     * 설정 파일 registry를 반환합니다.
     *
     * @return config registry
     */
    ConfigRegistry configs();

    /**
     * MiniMessage 치환자 registry를 반환합니다.
     *
     * @return placeholder registry
     */
    PlaceholderRegistry placeholders();

    /**
     * GUI registry 및 GUI 데이터 공급자 registry를 반환합니다.
     *
     * @return GUI registry
     */
    GuiRegistry guis();

    /**
     * YAML GUI에서 실행할 액션 registry를 반환합니다.
     *
     * @return action registry
     */
    ActionRegistry actions();

    /**
     * 지정 ID의 사용자 정의 registry를 가져오거나 생성합니다.
     *
     * <p>같은 ID를 다시 요청하면 기존 인스턴스를 반환합니다. ID가 이미 다른 타입으로 생성된 경우
     * {@link IllegalStateException}이 발생합니다. 생성된 registry는 여러 플러그인이 공유하므로
     * 항목 키는 registry 전체에서 고유해야 합니다. 기존 인스턴스를 반환할 때 {@code keyOf}는 무시됩니다.
     *
     * @param id registry의 전역 ID
     * @param type 저장할 값의 런타임 타입
     * @param keyOf 값에서 registry 키를 추출하는 함수
     * @param <T> 저장할 값의 타입
     * @return 동일 ID에 해당하는 타입화 registry
     * @throws IllegalStateException 같은 ID가 이미 다른 타입으로 생성된 경우
     */
    <T> CustomRegistry<T> custom(String id, Class<T> type, Function<T, String> keyOf);

    /**
     * 현재 생성된 사용자 정의 registry의 읽기 전용 스냅샷을 반환합니다.
     *
     * @return custom registry 목록
     */
    Collection<CustomRegistry<?>> customRegistries();

    /**
     * 새 명령어 빌더를 생성합니다. 생성만으로는 서버 명령어로 등록되지 않습니다.
     *
     * @param name 명령어 이름
     * @return 구성 가능한 명령어 빌더
     */
    Commands command(String name);

    /**
     * 지정 플러그인의 데이터 폴더에 YAML 설정 객체를 생성합니다.
     * 설정을 읽고 registry에 등록하려면 반환 객체에서 {@link SnowConfig#load()}를 호출하세요.
     *
     * @param plugin 설정 파일을 소유할 플러그인
     * @param fileName 데이터 폴더 기준 파일명 또는 상대 경로
     * @return 아직 load되지 않은 설정 객체
     */
    SnowConfig config(Plugin plugin, String fileName);

    /**
     * 지정한 MiniMessage 템플릿으로 텍스트 객체를 생성합니다.
     *
     * @param mini MiniMessage 템플릿
     * @return 변수 치환 및 출력을 지원하는 텍스트 객체
     */
    SnowText text(String mini);

    /**
     * 새 아이템 builder를 생성합니다.
     *
     * @param material 새 아이템의 재료
     * @return 해당 재료로 시작하는 아이템 builder
     */
    SnowItem item(Material material);

    /**
     * 기존 스택을 복사해 수정할 아이템 빌더를 생성합니다.
     *
     * @param item 복사할 아이템
     * @return 원본과 분리된 아이템 빌더
     */
    SnowItem item(ItemStack item);

    /**
     * MiniMessage 제목을 사용하는 chest GUI 빌더를 생성합니다.
     *
     * @param plugin GUI와 예약 작업을 소유할 플러그인
     * @param title GUI 제목 템플릿
     * @return 구성 가능한 GUI
     */
    SnowGui gui(Plugin plugin, String title);

    /**
     * YAML 설정 구역에서 GUI를 생성합니다. 이 메서드는 GUI를 registry에 등록하지 않습니다.
     *
     * @param plugin GUI와 액션의 소유 플러그인
     * @param section GUI 설정이 들어 있는 구역
     * @return 설정으로 구성된 GUI
     */
    SnowGui gui(Plugin plugin, ConfigurationSection section);

    /**
     * Bukkit listener 클래스를 만들지 않고 이벤트 구독 빌더를 생성합니다.
     *
     * @param plugin 이벤트 listener를 소유할 플러그인
     * @param type 구독할 이벤트 클래스
     * @param <E> 이벤트 타입
     * @return 우선순위와 필터 등을 구성할 이벤트 빌더
     */
    <E extends Event> EventBuilder<E> listen(Plugin plugin, Class<E> type);

    /**
     * 지정 ID의 쿨다운 저장소를 가져오거나 생성합니다.
     *
     * <p>ID는 대소문자를 구분하지 않고 모든 플러그인이 공유합니다. 충돌을 피하려면 {@code myplugin:heal}처럼
     * 플러그인 이름을 접두사로 붙이세요. 저장소는 플러그인이 비활성화되어도 유지되며 서버 재시작 시 사라집니다.
     *
     * @param id 서로 독립된 저장소를 구분하는 ID
     * @return 해당 ID의 쿨다운 저장소
     */
    Cooldowns cooldowns(String id);

    /**
     * 시작 시 감지된 서버 플랫폼을 반환합니다.
     *
     * @return 감지된 플랫폼
     */
    Platform platform();

    /**
     * 실행 중인 서버의 Minecraft 버전을 반환합니다.
     *
     * @return 서버 버전
     */
    MinecraftVersion version();

    /**
     * 소리와 속성을 서버 버전에 관계없이 이름으로 찾는 조회 서비스를 반환합니다.
     *
     * @return 게임 데이터 조회 서비스
     */
    GameLookup lookup();

    /**
     * 서버 리소스팩을 만드는 서비스를 반환합니다.
     *
     * @return 리소스팩 서비스
     */
    SnowPack pack();

    /**
     * 커스텀 아이템, 제작법, 가구를 관리하는 서비스를 반환합니다.
     *
     * @return 콘텐츠 서비스
     */
    SnowContent content();

    /**
     * 능력치, 기술, 목표, 그룹 같은 게임 구성 요소를 관리하는 서비스를 반환합니다.
     *
     * @return 구성 요소 서비스
     */
    SnowSystems systems();

    /**
     * 행동 제한, 보호막, 적대감 같은 전투 상태를 기억하는 서비스를 반환합니다. 보통 {@link io.github.lumpq.snowlib.combat.Combat}을 사용하세요.
     *
     * @return 전투 서비스
     */
    SnowCombat combat();

    /**
     * 몹의 행동 규칙을 관리하는 서비스를 반환합니다. 보통 {@link io.github.lumpq.snowlib.ai.MobBrain}을 사용하세요.
     *
     * @return 행동 서비스
     */
    SnowBrains brains();

    /**
     * 여러 서버를 잇는 서비스를 반환합니다. 보통 {@link io.github.lumpq.snowlib.network.Network}를 쓰세요.
     *
     * @return 네트워크 서비스
     */
    io.github.lumpq.snowlib.network.SnowNetwork network();

    /**
     * 거래 기록 서비스를 반환합니다. 보통 {@link io.github.lumpq.snowlib.ledger.Ledger}를 쓰세요.
     *
     * @return 거래 기록 서비스
     */
    io.github.lumpq.snowlib.ledger.SnowLedger ledger();

    /**
     * 성능 측정 서비스를 반환합니다. 보통 {@link io.github.lumpq.snowlib.perf.Perf}를 쓰세요.
     *
     * @return 성능 측정 서비스
     */
    io.github.lumpq.snowlib.perf.SnowPerf perf();

    /**
     * 다른 플러그인과의 연동 서비스를 반환합니다. 보통 {@link io.github.lumpq.snowlib.hook.Protection}과 {@link io.github.lumpq.snowlib.hook.Bedrock}을 쓰세요.
     *
     * @return 연동 서비스
     */
    io.github.lumpq.snowlib.hook.SnowHooks hooks();

    /**
     * 번역 파일을 읽습니다. 보통 {@link io.github.lumpq.snowlib.text.SnowLang#load(Plugin, String, String...)}를 사용하세요.
     *
     * @param plugin 플러그인
     * @param standard 기본 언어
     * @param more JAR에 함께 넣은 다른 언어
     * @return 번역
     */
    SnowLang lang(Plugin plugin, String standard, List<String> more);

    /**
     * 보는 사람의 언어를 구합니다.
     *
     * @param viewer 볼 사람
     * @return {@code ko_kr} 형식의 언어
     */
    String localeOf(CommandSender viewer);

    /**
     * 클라이언트 설정 대신 쓸 언어를 정합니다.
     *
     * @param player 플레이어
     * @param locale 언어; {@code null}이면 클라이언트 설정을 따름
     */
    void locale(Player player, String locale);

    /**
     * 플레이어에게 글을 입력받습니다. 보통 {@link SnowInput#ask(Player)}를 사용하세요.
     *
     * @param input 입력 설정
     * @param player 입력할 플레이어
     * @return 입력한 글; 취소하면 빈 값
     */
    CompletableFuture<Optional<String>> ask(SnowInput input, Player player);

    /**
     * 플레이어에게 폼을 엽니다. 보통 {@link SnowForm#open(Player)}을 사용하세요.
     *
     * @param form 열 폼
     * @param player 입력할 플레이어
     * @return 입력한 값; 취소하면 빈 값
     */
    CompletableFuture<Optional<FormResult>> open(SnowForm form, Player player);

    /**
     * SQLite 저장소를 엽니다. 보통 {@link SnowDatabase#sqlite(Plugin, String)}를 사용하세요.
     *
     * @param plugin 소유 플러그인
     * @param file data folder 기준 파일 경로
     * @return 저장소
     */
    SnowDatabase sqlite(Plugin plugin, String file);

    /**
     * MySQL 저장소를 엽니다. 보통 {@link SnowDatabase#mysql(Plugin, String, int, String, String, String)}을 사용하세요.
     *
     * @param plugin 소유 플러그인
     * @param host 주소
     * @param port 포트
     * @param database 데이터베이스 이름
     * @param user 사용자
     * @param password 비밀번호
     * @return 저장소
     */
    SnowDatabase mysql(Plugin plugin, String host, int port, String database, String user, String password);

    /**
     * 플레이어 데이터 저장소를 만듭니다. 보통 {@link PlayerData#builder(Plugin, String, Class, Supplier)}를 사용하세요.
     *
     * @param plugin 소유 플러그인
     * @param name 데이터 이름
     * @param type 데이터 타입
     * @param defaults 처음 값
     * @param database 저장할 곳
     * @param autoSave 자동 저장 간격
     * @param writer 값을 글로 바꾸는 함수; JSON이면 {@code null}
     * @param reader 글을 값으로 바꾸는 함수; JSON이면 {@code null}
     * @param <T> 데이터 타입
     * @return 데이터 저장소
     */
    <T> PlayerData<T> playerData(Plugin plugin, String name, Class<T> type, Supplier<T> defaults, SnowDatabase database, Duration autoSave,
                                 Function<T, String> writer, Function<String, T> reader);
}
