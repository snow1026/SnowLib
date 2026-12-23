package io.github.lumpq.snowlib.registry;

import io.github.lumpq.snowlib.config.SnowConfig;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.Optional;

/** SnowLibrary에 load된 플러그인 설정 파일을 관리하는 owner 범위 registry입니다. */
@SuppressWarnings("unused")
public interface ConfigRegistry extends SnowRegistry<SnowConfig> {
    /**
     * 지정 플러그인의 파일명으로 이미 load된 설정을 조회합니다.
     *
     * @param owner 설정 소유 플러그인
     * @param fileName 데이터 폴더 기준 설정 이름
     * @return 일치하는 설정 또는 빈 Optional
     */
    Optional<SnowConfig> get(Plugin owner, String fileName);

    /**
     * 지정 플러그인이 load한 설정의 스냅샷을 반환합니다.
     *
     * @param owner 설정 소유 플러그인
     * @return 해당 플러그인이 load한 설정 컬렉션
     */
    Collection<SnowConfig> of(Plugin owner);

    /**
     * 지정 플러그인이 소유한 모든 설정을 reload합니다.
     *
     * @param owner 설정 소유 플러그인
     */
    void reload(Plugin owner);

    /** 등록된 모든 플러그인의 설정을 reload합니다. */
    void reloadAll();
}
