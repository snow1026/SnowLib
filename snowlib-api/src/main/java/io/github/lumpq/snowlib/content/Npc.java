package io.github.lumpq.snowlib.content;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Entity;

import java.util.List;

/**
 * 제자리에 서서 말을 걸 수 있는 NPC입니다. {@code plugins/SnowLibrary/content/npcs}의 yml이나 {@code /snowlib npc}로 만듭니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record Npc(String id) {
    /**
     * ID로 NPC를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 NPC를 뜻함
     * @return 해당 ID의 NPC
     */
    public static Npc fromId(String id) { return new Npc(SnowProvider.get().pack().resolveId(id)); }

    /**
     * 엔티티가 어떤 NPC인지 확인합니다.
     *
     * @param entity 확인할 엔티티
     * @return NPC; 아니면 {@code null}
     */
    public static Npc of(Entity entity) { return SnowProvider.get().content().npcOf(entity); }

    /**
     * 등록된 모든 NPC를 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<Npc> all() { return SnowProvider.get().content().npcs(); }

    /**
     * 월드에 나타나 있는 엔티티를 찾습니다. 청크가 다시 로드되면 다른 엔티티로 바뀝니다.
     *
     * @return NPC 엔티티; 청크가 로드되지 않았으면 {@code null}
     */
    public Entity entity() { return SnowProvider.get().content().npcEntity(this); }
}
