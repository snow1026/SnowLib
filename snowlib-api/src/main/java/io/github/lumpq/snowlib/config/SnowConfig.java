package io.github.lumpq.snowlib.config;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * 플러그인 데이터 폴더의 YAML 설정 파일을 읽고 수정하는 API입니다.
 *
 * <p>새 인스턴스는 파일을 읽기 전 상태입니다. 기본값과 reload listener를 설정한 다음
 * {@link #load()}를 호출해 파일을 읽고 SnowLibrary 설정 registry에 등록하세요.
 *
 * <pre>{@code
 * SnowConfig config = SnowConfig.of(plugin, "config.yml")
 *         .defaults("prefix", "<gray>[Example]</gray> ", "메시지 접두사")
 *         .defaults("shop.enabled", true)
 *         .load();
 * boolean enabled = config.getBoolean("shop.enabled", true);
 * }</pre>
 *
 * <p>YAML 문법 오류로 파일을 읽지 못하면 오류를 기록하고, 사용자의 파일을 덮어쓰지 않도록 다시 읽기에 성공할 때까지
 * {@link #save()}를 무시합니다. {@link #reload()}가 실패한 경우에는 이전 값을 계속 사용합니다.
 */
@SuppressWarnings("unused")
public interface SnowConfig {
    /**
     * 플러그인 데이터 폴더의 설정 객체를 생성합니다. 파일을 읽으려면 반환값에서 {@link #load()}를 호출해야 합니다.
     *
     * @param plugin 파일 소유 플러그인
     * @param fileName 데이터 폴더 기준 파일명 또는 상대 경로
     * @return 아직 load되지 않은 설정 객체
     * @throws IllegalStateException SnowLibrary가 활성화되지 않은 경우
     */
    static SnowConfig of(Plugin plugin, String fileName) {
        return SnowProvider.get().config(plugin, fileName);
    }

    /**
     * 파일에 없는 경로에 기본값을 등록합니다. 기존 사용자 값은 덮어쓰지 않습니다.
     *
     * <p>주석은 해당 경로에 값이 처음 추가될 때 함께 기록됩니다. 기본값은 {@link #load()} 전에 등록하세요.
     *
     * @param path YAML 경로(예: {@code messages.prefix})
     * @param value 기본값으로 기록할 YAML 호환 객체
     * @param comments 값에 붙일 주석 줄
     * @return fluent 설정 객체
     */
    SnowConfig defaults(String path, Object value, String... comments);

    /**
     * 성공한 reload 후 호출할 listener를 추가합니다.
     *
     * <p>최초 {@link #load()}에서는 호출되지 않습니다. listener의 예외는 로그에 기록하고 다음 listener를 계속 실행합니다.
     *
     * @param listener 설정 재읽기와 기본값 적용이 완료된 뒤 실행할 callback
     * @return fluent 설정 객체
     */
    SnowConfig onReload(Runnable listener);

    /**
     * 설정 파일을 준비하고 읽은 뒤 기본값을 병합하여 registry에 등록합니다.
     *
     * <p>같은 이름의 클래스 경로 리소스가 있으면 초기 파일로 복사합니다.
     *
     * @return load된 설정 객체
     */
    SnowConfig load();

    /** 파일을 다시 읽고 성공하면 기본값을 적용한 뒤 reload listener를 실행합니다. */
    void reload();

    /** 현재 YAML 상태를 디스크에 저장합니다. 마지막 읽기가 문법 오류로 실패했다면 저장하지 않습니다. */
    void save();

    /**
     * registry에 등록될 때 사용하는 설정 파일명을 반환합니다.
     *
     * @return 설정 파일명
     */
    String name();

    /**
     * 설정 파일의 소유 플러그인을 반환합니다.
     *
     * @return 소유 플러그인
     */
    Plugin plugin();

    /**
     * 내부 YAML 구성 객체를 반환합니다.
     *
     * <p>반환된 객체를 직접 변경한 경우 변경 사항을 영구 반영하려면 {@link #save()}를 호출해야 합니다.
     * {@link #reload()}는 새 객체로 교체하므로 반환값을 필드에 보관하지 마세요.
     *
     * @return 현재 설정의 YAML 객체
     */
    YamlConfiguration yaml();

    /**
     * 경로의 값을 요청 타입으로 변환해 읽고, 없거나 변환할 수 없으면 기본값을 반환합니다.
     *
     * @param path YAML 경로
     * @param type 요청하는 값 타입
     * @param def 값이 없거나 호환되지 않을 때 사용할 기본값
     * @param <T> 요청 타입
     * @return 변환된 값 또는 기본값
     */
    <T> T read(String path, Class<T> type, T def);

    /**
     * 문자열 값을 읽습니다.
     *
     * @param path YAML 경로
     * @param def 경로가 없거나 문자열로 변환할 수 없을 때 반환할 값
     * @return 설정 문자열 또는 기본값
     */
    String getString(String path, String def);

    /**
     * 정수 값을 읽습니다.
     *
     * @param path YAML 경로
     * @param def 정수로 변환할 수 없을 때 반환할 값
     * @return 설정 정수 또는 기본값
     */
    int getInt(String path, int def);

    /**
     * long 값을 읽습니다.
     *
     * @param path YAML 경로
     * @param def long으로 변환할 수 없을 때 반환할 값
     * @return 설정 long 또는 기본값
     */
    long getLong(String path, long def);

    /**
     * 실수 값을 읽습니다.
     *
     * @param path YAML 경로
     * @param def 실수로 변환할 수 없을 때 반환할 값
     * @return 설정 실수 또는 기본값
     */
    double getDouble(String path, double def);

    /**
     * boolean 값을 읽습니다.
     *
     * @param path YAML 경로
     * @param def boolean으로 변환할 수 없을 때 반환할 값
     * @return 설정 boolean 또는 기본값
     */
    boolean getBoolean(String path, boolean def);

    /**
     * 문자열 목록을 읽습니다.
     *
     * @param path YAML 경로
     * @return 문자열 목록; 항목이 없으면 빈 목록
     */
    List<String> getStringList(String path);

    /**
     * YAML 경로가 설정에 존재하는지 확인합니다.
     *
     * @param path YAML 경로
     * @return 경로가 존재하면 {@code true}
     */
    boolean contains(String path);

    /**
     * enum 상수 이름을 대소문자 구분 없이 변환해 읽습니다.
     *
     * @param path YAML 경로
     * @param type enum 클래스
     * @param def 값이 없거나 상수와 일치하지 않을 때 사용할 값
     * @param <E> enum 타입
     * @return 변환된 상수 또는 기본값
     */
    <E extends Enum<E>> E getEnum(String path, Class<E> type, E def);

    /**
     * 기간을 읽습니다. 숫자는 초 단위이며 문자열은 {@code 1d2h30m10s} 형식을 사용합니다.
     *
     * @param path YAML 경로
     * @param def 값이 없거나 형식이 잘못되었을 때 사용할 값
     * @return 파싱된 기간 또는 기본값
     */
    Duration getDuration(String path, Duration def);

    /**
     * YAML 경로의 하위 설정 구역을 반환합니다.
     *
     * @param path YAML 경로
     * @return 하위 section; 경로가 section이 아니면 {@code null}
     */
    ConfigurationSection section(String path);

    /**
     * 설정 경로 바로 아래의 키 이름을 반환합니다.
     *
     * @param path 기준 구역 경로; 빈 문자열은 최상위 구역
     * @return 바로 아래의 키 이름 집합
     */
    Set<String> keys(String path);

    /**
     * YAML 경로의 값을 메모리상 설정에 기록합니다.
     *
     * <p>디스크에 저장하려면 별도로 {@link #save()}를 호출하세요.
     *
     * @param path YAML 경로
     * @param value YAML 호환 값; {@code null}이면 해당 경로 제거
     */
    void set(String path, Object value);

    /**
     * 경로의 문자열을 {@link SnowText}로 감쌉니다. 최상위 {@code prefix}가 있으면
     * {@code <prefix>}를 MiniMessage 조각으로 치환하도록 지정합니다.
     *
     * @param path 문자열 값의 경로
     * @return 텍스트 객체; 값이 없으면 빈 템플릿
     */
    SnowText text(String path);

    /**
     * 문자열 목록을 각 행의 {@link SnowText} 목록으로 변환합니다.
     *
     * @param path 문자열 목록 경로
     * @return 변환된 텍스트 목록
     */
    List<SnowText> texts(String path);

    /**
     * 설정 구역을 아이템 빌더로 변환합니다. {@code material}을 생략하면 {@code STONE}을 사용하며,
     * 알 수 없는 인챈트·flag·속성 등은 경고 없이 건너뜁니다.
     *
     * @param path 아이템 설정 구역
     * @return 아이템 빌더
     * @throws IllegalArgumentException 지정 경로가 설정 구역이 아니거나 {@code material}을 찾을 수 없는 경우
     */
    SnowItem item(String path);

    /**
     * 설정 구역을 GUI로 변환합니다. 생성만 하며 GUI registry에는 등록하지 않습니다.
     * 등록과 reload 연동이 필요하면 {@code SnowRegistry.guis().define(this, path)}를 사용하세요.
     *
     * @param path GUI 설정 구역
     * @return 구성된 GUI
     * @throws IllegalArgumentException 지정 경로가 존재하지 않는 경우
     */
    SnowGui gui(String path);

    /**
     * 설정의 한 부분을 record로 읽습니다. 파일에 없는 값은 기본값으로 채우고 파일에도 적어 둡니다.
     *
     * <pre>{@code
     * record Arena(int maxPlayers, Duration time, List<String> maps, Reward reward) {}
     * record Reward(double gold, Material item) {}
     *
     * Arena arena = config.record("arena", new Arena(8, Duration.ofMinutes(5), List.of("desert"), new Reward(100, Material.DIAMOND)));
     * }</pre>
     *
     * <p>{@code maxPlayers}는 파일에서 {@code max-players}입니다. 숫자, 글, 참거짓, enum, {@link Duration}, 다른 record와 그 {@link List},
     * {@link java.util.Map}을 쓸 수 있습니다. 값이 바뀌면 {@link #onReload(Runnable)}에서 다시 읽으세요.
     *
     * @param path 경로; 파일 전체면 빈 글
     * @param defaults 기본값
     * @param <R> record 타입
     * @return 읽은 값
     * @throws IllegalArgumentException 형식이 틀린 경우; 어느 값인지 알려 줌
     */
    @SuppressWarnings("unchecked")
    default <R extends Record> R record(String path, R defaults) {
        java.util.Map<String, Object> now = RecordMapper.values(path.isEmpty() ? yaml() : section(path));
        boolean changed = false;
        for (java.util.Map.Entry<?, ?> entry : ((java.util.Map<?, ?>) RecordMapper.write(defaults)).entrySet()) {
            if (now.containsKey(String.valueOf(entry.getKey()))) continue;
            String key = path.isEmpty() ? String.valueOf(entry.getKey()) : path + "." + entry.getKey();
            if (entry.getValue() instanceof java.util.Map<?, ?> child) yaml().createSection(key, child);
            else set(key, entry.getValue());
            changed = true;
        }
        if (changed) save();
        return RecordMapper.read(now, (Class<R>) defaults.getClass(), defaults, path.isEmpty() ? name() : path);
    }

    /**
     * record를 설정에 적습니다. 파일에 남기려면 {@link #save()}를 부르세요.
     *
     * @param path 경로
     * @param value 값
     */
    default void setRecord(String path, Record value) { yaml().createSection(path, (java.util.Map<?, ?>) RecordMapper.write(value)); }

    /**
     * 위치를 읽습니다.
     *
     * @param path {@code world}, {@code x}, {@code y}, {@code z}, {@code yaw}, {@code pitch}가 있는 경로
     * @return 위치; 없거나 월드를 찾을 수 없으면 {@code null}
     */
    default org.bukkit.Location getLocation(String path) {
        ConfigurationSection at = section(path);
        org.bukkit.World world = at == null ? null : org.bukkit.Bukkit.getWorld(at.getString("world", ""));
        return world == null ? null : new org.bukkit.Location(world, at.getDouble("x"), at.getDouble("y"), at.getDouble("z"), (float) at.getDouble("yaw"), (float) at.getDouble("pitch"));
    }

    /**
     * 위치를 적습니다. 파일에 남기려면 {@link #save()}를 부르세요.
     *
     * @param path 경로
     * @param at 위치; {@code null}이면 지움
     */
    default void setLocation(String path, org.bukkit.Location at) {
        set(path, null);
        if (at == null) return;
        set(path + ".world", java.util.Objects.requireNonNull(at.getWorld()).getName());
        set(path + ".x", at.getX());
        set(path + ".y", at.getY());
        set(path + ".z", at.getZ());
        set(path + ".yaw", (double) at.getYaw());
        set(path + ".pitch", (double) at.getPitch());
    }
}
