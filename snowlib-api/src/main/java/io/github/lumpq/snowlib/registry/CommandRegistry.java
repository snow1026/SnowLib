package io.github.lumpq.snowlib.registry;

import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.plugin.Plugin;

import java.util.Optional;

/** 서버 명령어로 등록된 {@link Commands}를 관리하는 owner 범위 registry입니다. */
public interface CommandRegistry extends SnowRegistry<Commands> {
    /**
     * 지정 플러그인이 등록한 명령어를 해제합니다.
     *
     * @param owner 명령어 소유 플러그인
     * @param name 명령어 이름(별칭이 아닌 등록 이름)
     * @return 해제된 항목이 있으면 {@code true}
     */
    boolean unregister(Plugin owner, String name);

    /**
     * 지정 플러그인 범위에서 명령어 builder를 조회합니다.
     *
     * @param owner 명령어 소유 플러그인
     * @param name 등록 이름
     * @return 등록된 명령어 또는 빈 Optional
     */
    Optional<Commands> get(Plugin owner, String name);
}
