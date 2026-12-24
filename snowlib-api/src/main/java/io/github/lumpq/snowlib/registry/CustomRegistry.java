package io.github.lumpq.snowlib.registry;

import org.bukkit.plugin.Plugin;


/**
 * 플러그인이 직접 정의하는 전역 키 공간의 타입화 registry입니다.
 *
 * <p>같은 registry 인스턴스는 여러 플러그인이 공유하지만, 각 항목에는 등록 소유자가 기록됩니다.
 * 소유 플러그인이 비활성화되면 해당 플러그인의 항목이 자동으로 제거됩니다.
 *
 * <pre>{@code
 * record Home(String owner, int x, int y, int z) {}
 *
 * CustomRegistry<Home> homes = SnowRegistry.custom("myplugin:homes", Home.class, Home::owner)
 *         .persist(plugin, "homes.yml", RegistrySerializer.record(Home.class))
 *         .autoSave(plugin, 20 * 60);
 * homes.register(plugin, new Home("Alex", 0, 64, 0));
 * }</pre>
 *
 * @param <T> 저장할 값의 타입
 */
@SuppressWarnings("unused")
public interface CustomRegistry<T> extends SnowRegistry<T> {
    /**
     * key를 직접 지정해 값을 등록합니다.
     *
     * @param owner 항목 소유 플러그인
     * @param key 전역 registry 내에서 고유한 key
     * @param value 등록할 값
     * @throws IllegalStateException 다른 플러그인이 이미 같은 key를 등록한 경우
     */
    void register(Plugin owner, String key, T value);

    /**
     * 지정 플러그인의 registry 항목을 YAML 파일로 영속화하고, 파일이 있으면 즉시 불러옵니다.
     * 파일은 플러그인의 data folder 아래에 생성되며 해당 플러그인 소유 값만 포함합니다.
     * registry key에는 YAML 경로 구분자인 {@code /}를 사용하지 마세요.
     * 플러그인 비활성화 시 자동 저장 후 항목이 제거됩니다.
     *
     * <p>이 자동 저장은 플러그인의 {@code onDisable()}보다 먼저 실행됩니다. {@code onDisable()}에서 바꾼 값은 저장되지 않습니다.
     *
     * <p>읽지 못한 항목은 경고 후 건너뛰지만 파일에는 원본을 유지합니다. 같은 key로 새 값을 등록하면 새 값으로 바뀝니다.
     * 파일 전체를 읽을 수 없으면 {@code .broken}을 붙인 이름으로 옮기고 빈 상태로 시작하며, 옮기지 못하면 저장하지 않습니다.
     *
     * @param owner 저장 파일과 항목의 소유 플러그인
     * @param fileName data folder 기준 상대 파일명
     * @param serializer 값과 YAML 호환 map 사이의 변환기
     * @return chaining을 위한 동일 registry
     */
    CustomRegistry<T> persist(Plugin owner, String fileName, RegistrySerializer<T> serializer);

    /**
     * 지정 플러그인의 값이 주기적으로 저장되도록 예약합니다.
     * YAML 직렬화는 예약된 global scheduler 작업에서 수행하고 실제 파일 쓰기는 비동기로 처리합니다.
     *
     * @param owner 저장 설정이 등록된 플러그인
     * @param ticks 저장 간격(틱); {@link #persist(Plugin, String, RegistrySerializer)}를 먼저 호출해야 함
     * @return chaining을 위한 동일 registry
     * @throws IllegalStateException 해당 owner에 persist가 설정되지 않은 경우
     */
    CustomRegistry<T> autoSave(Plugin owner, int ticks);

    /**
     * 지정 플러그인이 소유한 registry 값을 동기적으로 저장합니다. {@code persist}를 설정하지 않았다면 아무 일도 하지 않습니다.
     *
     * @param owner persist 설정이 등록된 플러그인
     */
    void save(Plugin owner);

    /** 이 registry에서 persist를 설정한 모든 플러그인의 값을 저장합니다. */
    void saveAll();
}
