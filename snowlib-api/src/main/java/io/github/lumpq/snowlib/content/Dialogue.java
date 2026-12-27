package io.github.lumpq.snowlib.content;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * 선택지를 고르며 이어지는 대화입니다. {@code plugins/SnowLibrary/content/dialogues}의 yml로 만듭니다.
 *
 * <p>Paper와 Folia 1.21.7 이상에서는 Dialog 화면, 그 외 서버에서는 상자 창으로 보여 줍니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record Dialogue(String id) {
    /**
     * ID로 대화를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 대화를 뜻함
     * @return 해당 ID의 대화
     */
    public static Dialogue fromId(String id) { return new Dialogue(SnowProvider.get().pack().resolveId(id)); }

    /**
     * 등록된 모든 대화를 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<Dialogue> all() { return SnowProvider.get().content().dialogues(); }

    /**
     * 플레이어에게 첫 페이지를 보여 줍니다.
     *
     * @param player 대화할 플레이어
     * @return 시작했으면 {@code true}; 등록되지 않은 대화면 {@code false}
     */
    public boolean start(Player player) { return SnowProvider.get().content().startDialogue(this, player, null); }
}
