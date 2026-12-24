package io.github.lumpq.snowlib.registry;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.gui.GuiSource;
import io.github.lumpq.snowlib.gui.SnowGui;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Optional;

/**
 * GUI와 YAML 페이지 데이터 공급자를 플러그인 이름 범위로 관리하는 registry입니다.
 * GUI 전체 key는 {@code plugin-name:gui-id} 형식입니다.
 */
@SuppressWarnings({"unused","UnusedReturnValue"})
public interface GuiRegistry extends SnowRegistry<SnowGui> {
    /**
     * 지정 ID를 GUI에 설정하고 소유 플러그인의 registry에 등록합니다.
     *
     * @param owner GUI 소유 플러그인
     * @param name plugin 범위 GUI ID
     * @param gui 등록할 GUI
     */
    void register(Plugin owner, String name, SnowGui gui);

    /**
     * owner 범위에서 GUI를 조회합니다.
     *
     * @param owner GUI 소유 플러그인
     * @param name GUI ID
     * @return GUI 또는 빈 Optional
     */
    Optional<SnowGui> get(Plugin owner, String name);

    /**
     * 플레이어에게 owner 범위의 GUI를 엽니다.
     *
     * @param player GUI를 열 플레이어
     * @param owner GUI 소유 플러그인
     * @param name GUI ID
     * @return GUI가 등록되어 열기 요청을 했으면 {@code true}
     */
    boolean open(Player player, Plugin owner, String name);

    /**
     * 완전한 {@code plugin-name:gui-id} key로 GUI를 엽니다.
     *
     * @param player GUI를 열 플레이어
     * @param key 완전한 GUI key
     * @return GUI가 등록되어 열기 요청을 했으면 {@code true}
     */
    boolean open(Player player, String key);

    /**
     * 설정 구역을 GUI로 생성·등록하고 설정 reload 시 재생성하도록 listener를 연결합니다.
     *
     * <p>reload하면 새 GUI 객체로 교체되므로 반환값을 보관하지 말고 {@link #open(Player, Plugin, String)}으로 여세요.
     * 코드에서 추가한 handler도 새 객체에는 남지 않습니다. 구역이 삭제되었으면 등록이 해제되며, 이미 열린 창은 그대로 유지됩니다.
     *
     * @param config 이미 load된 설정 객체
     * @param path GUI 정의 구역
     * @return 생성·등록된 GUI
     * @throws IllegalArgumentException 지정 경로가 section이 아닌 경우
     */
    SnowGui define(SnowConfig config, String path);

    /**
     * 설정 최상위의 각 section을 GUI로 정의하고 reload와 연결합니다.
     *
     * @param config load된 GUI 설정
     */
    void defineAll(SnowConfig config);

    /**
     * YAML GUI pagination에서 참조할 동적 목록 공급자를 등록합니다.
     *
     * @param owner 공급자 소유 플러그인
     * @param name pagination.source에서 사용할 ID
     * @param source 항목을 제공하는 callback 객체
     */
    void source(Plugin owner, String name, GuiSource source);

    /**
     * owner 범위의 페이지 source를 조회합니다.
     *
     * @param owner 공급자 소유 플러그인
     * @param name 공급자 ID
     * @return source 또는 빈 Optional
     */
    Optional<GuiSource> source(Plugin owner, String name);
}
