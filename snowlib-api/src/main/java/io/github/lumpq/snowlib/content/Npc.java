package io.github.lumpq.snowlib.content;

import java.util.Objects;
import io.github.lumpq.snowlib.pack.MobTexture;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;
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
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 NPC
     */
    public static Npc fromId(String id) { return new Npc(SnowProvider.get().content().resolve("npcs", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("npcs", id); }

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

    /**
     * 코드로 NPC를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @param at 서 있을 위치와 방향
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name, Location at) { return new Builder(plugin, name, at); }

    /** {@link Npc}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    public static final class Builder extends ContentBuilder<Npc, Builder> {
        private Builder(Plugin plugin, String name, Location at) {
            super(plugin, "npcs", name, Npc::new);
            set("location.world", Objects.requireNonNull(at.getWorld()).getName());
            set("location.x", at.getX());
            set("location.y", at.getY());
            set("location.z", at.getZ());
            set("location.yaw", (double) at.getYaw());
            set("location.pitch", (double) at.getPitch());
        }

        /**
         * 머리 위에 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 모습을 정합니다. 정하지 않으면 주민입니다.
         *
         * @param entityType {@code villager} 같은 몹이나 {@code player}
         * @return 이 builder
         */
        public Builder type(String entityType) { return set("type", entityType); }

        /**
         * 플레이어 모습으로 만듭니다. 1.21.9보다 낮은 서버에서는 주민으로 보입니다.
         *
         * @param skin 플레이어 이름이나 textures 값
         * @return 이 builder
         */
        public Builder skin(String skin) { return set("type", "player").set("skin", skin); }

        /**
         * 리소스팩의 모델을 씁니다.
         *
         * @param texture 모델
         * @return 이 builder
         */
        public Builder model(MobTexture texture) { return set("model", texture.id()); }

        /**
         * 이 거리 안의 플레이어를 바라보게 합니다.
         *
         * @param range 거리; 0이면 바라보지 않음
         * @return 이 builder
         */
        public Builder look(double range) { return set("look", range); }

        /**
         * 장비를 입힙니다.
         *
         * @param slot {@code hand}, {@code head} 같은 칸
         * @param item 재료나 커스텀 아이템의 ID
         * @return 이 builder
         */
        public Builder equipment(String slot, String item) { return set("equipment." + slot, item); }

        /**
         * 우클릭하면 시작할 대화를 정합니다.
         *
         * @param dialogue 대화의 ID
         * @return 이 builder
         */
        public Builder dialogue(String dialogue) { return set("dialogue", dialogue); }

        /**
         * 우클릭했을 때 실행할 액션을 더합니다. 코드로 처리하려면 {@link NpcInteractEvent}를 쓰세요.
         *
         * @param actions 액션
         * @return 이 builder
         */
        public Builder onRightClick(String... actions) { return add("right-click", (Object[]) actions); }

        /**
         * 좌클릭했을 때 실행할 액션을 더합니다.
         *
         * @param actions 액션
         * @return 이 builder
         */
        public Builder onLeftClick(String... actions) { return add("left-click", (Object[]) actions); }
    }
}
