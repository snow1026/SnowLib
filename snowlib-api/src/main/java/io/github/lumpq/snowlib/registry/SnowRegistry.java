package io.github.lumpq.snowlib.registry;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.config.SnowConfig;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * SnowLibrary 기능을 이름과 소유 플러그인으로 조회·등록하는 공통 registry 계약입니다.
 *
 * <p>registry ID와 key 비교는 대소문자를 구분하지 않습니다. owner 범위 registry의 완전한 키는
 * {@code plugin-name:key} 형식입니다. 전역 registry에서는 같은 key를 하나의 owner만 차지할 수 있습니다.
 *
 * @param <T> registry에 등록되는 값의 타입
 */
@SuppressWarnings("unused")
public interface SnowRegistry<T> {
    /**
     * registry 종류를 식별하는 값을 반환합니다.
     *
     * @return 이 registry 종류의 안정적인 식별자
     */
    String id();

    /**
     * registry가 보관하는 값의 런타임 클래스를 반환합니다.
     *
     * @return 값의 타입
     */
    Class<T> type();

    /**
     * key로 값을 조회합니다. owner 범위 registry는 {@code plugin-name:key} 전체 키를 받을 수 있습니다.
     *
     * @param key 조회할 키(대소문자 무시)
     * @return 해당 값; 없으면 빈 Optional
     */
    Optional<T> get(String key);

    /**
     * 현재 등록된 값의 스냅샷을 반환합니다.
     *
     * @return 수정할 수 없는 현재 값 컬렉션
     */
    Collection<T> values();

    /**
     * 현재 등록 키의 스냅샷을 반환합니다.
     *
     * @return 수정할 수 없는 key 집합
     */
    Set<String> keys();

    /**
     * registry에 key가 있는지 확인합니다.
     *
     * @param key 조회할 키
     * @return key가 등록되어 있으면 {@code true}
     */
    boolean contains(String key);

    /**
     * key의 소유 플러그인을 조회합니다.
     *
     * @param key 조회할 키
     * @return 값이 등록되어 있으면 소유 플러그인, 없으면 빈 Optional
     */
    Optional<Plugin> owner(String key);

    /**
     * 값에서 key를 추출해 지정 플러그인의 소유로 등록합니다.
     *
     * <p>같은 owner가 이미 등록한 값은 새 값으로 대체됩니다. 전역 registry에서는 다른 플러그인이 차지한 키를 등록할 수 없습니다.
     *
     * @param owner 등록 항목을 소유할 플러그인
     * @param value 등록할 값
     * @throws IllegalStateException 다른 플러그인이 이미 같은 키를 등록한 경우
     */
    void register(Plugin owner, T value);

    /**
     * key로 항목을 제거합니다.
     *
     * @param key 제거할 registry key
     * @return 항목이 존재해 제거되었으면 {@code true}
     */
    boolean unregister(String key);

    // ---- 바로가기 ----
    /**
     * 현재 SnowLibrary의 명령어 registry를 반환합니다.
     *
     * @return 공유 명령어 registry
     */
    static CommandRegistry commands() { return SnowProvider.get().commands(); }

    /**
     * 현재 SnowLibrary의 설정 registry를 반환합니다.
     *
     * @return 공유 설정 registry
     */
    static ConfigRegistry configs() { return SnowProvider.get().configs(); }

    /**
     * 현재 SnowLibrary의 placeholder registry를 반환합니다.
     *
     * @return 공유 placeholder registry
     */
    static PlaceholderRegistry placeholders() { return SnowProvider.get().placeholders(); }

    /**
     * 현재 SnowLibrary의 GUI registry를 반환합니다.
     *
     * @return 공유 GUI registry
     */
    static GuiRegistry guis() { return SnowProvider.get().guis(); }

    /**
     * 현재 SnowLibrary의 action registry를 반환합니다.
     *
     * @return 공유 action registry
     */
    static ActionRegistry actions() { return SnowProvider.get().actions(); }

    /**
     * 사용자 정의 registry를 생성하거나 같은 ID의 기존 인스턴스를 반환합니다.
     *
     * @param id registry의 전역 ID
     * @param type 등록할 값의 런타임 타입
     * @param keyOf 값에서 키를 추출하는 함수
     * @param <V> registry 값 타입
     * @return 전역 공유 registry
     */
    static <V> CustomRegistry<V> custom(String id, Class<V> type, Function<V, String> keyOf) {
        return SnowProvider.get().custom(id, type, keyOf);
    }

    /**
     * 명령어 builder를 등록합니다.
     *
     * @param owner 명령어 소유 플러그인
     * @param command 완성된 명령어 builder
     */
    static void registerCommand(Plugin owner, Commands command) {
        commands().register(owner, command);
    }

    /**
     * 소유 플러그인의 명령어를 이름으로 제거합니다.
     *
     * @param owner 명령어 소유 플러그인
     * @param name 명령어 이름
     * @return 실제 제거된 경우 {@code true}
     */
    static boolean unregisterCommand(Plugin owner, String name) {
        return commands().unregister(owner, name);
    }

    /**
     * 일반 텍스트 placeholder를 등록합니다.
     *
     * @param owner placeholder 소유 플러그인
     * @param key 태그 이름
     * @param resolver sender 및 태그 인자를 받아 치환 문자열을 반환
     */
    static void registerPlaceholder(Plugin owner, String key,
                                    BiFunction<CommandSender, List<String>, String> resolver) {
        placeholders().register(owner, key, resolver);
    }

    /**
     * 소유 플러그인과 파일명으로 이미 load된 설정을 조회합니다.
     *
     * @param owner 설정 소유 플러그인
     * @param fileName 설정 파일명
     * @return 등록된 설정; 아직 load되지 않았거나 없는 경우 빈 Optional
     */
    static Optional<SnowConfig> config(Plugin owner, String fileName) {
        return configs().get(owner, fileName);
    }
}
