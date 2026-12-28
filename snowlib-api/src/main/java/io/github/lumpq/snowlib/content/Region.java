package io.github.lumpq.snowlib.content;

import java.time.Duration;
import io.github.lumpq.snowlib.world.Box;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Location;

import java.util.List;

/**
 * 들어오고 나갈 때 액션을 실행하는 직육면체 구역입니다. {@code plugins/SnowLibrary/content/regions}의 yml이나
 * {@code /snowlib region}으로 만듭니다. 땅을 보호하지는 않습니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record Region(String id) {
    /**
     * ID로 구역을 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 구역
     */
    public static Region fromId(String id) { return new Region(SnowProvider.get().content().resolve("regions", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("regions", id); }

    /**
     * 그 위치를 포함하는 구역을 찾습니다.
     *
     * @param location 확인할 위치
     * @return 우선순위가 높은 순서로 정렬된 구역
     */
    public static List<Region> at(Location location) { return SnowProvider.get().content().regionsAt(location); }

    /**
     * 등록된 모든 구역을 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<Region> all() { return SnowProvider.get().content().regions(); }

    /**
     * 위치가 이 구역 안인지 확인합니다.
     *
     * @param location 확인할 위치
     * @return 구역 안이면 {@code true}
     */
    public boolean contains(Location location) { return at(location).contains(this); }

    /**
     * 코드로 구역을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @param box 범위
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name, Box box) { return new Builder(plugin, name, box); }

    /**
     * 안에 있는 플레이어를 찾습니다.
     *
     * @return 접속 중인 플레이어
     */
    public List<Player> players() { return Bukkit.getOnlinePlayers().stream().filter(player -> contains(player.getLocation())).<Player>map(player -> player).toList(); }

    /** {@link Region}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    public static final class Builder extends ContentBuilder<Region, Builder> {
        private Builder(Plugin plugin, String name, Box box) {
            super(plugin, "regions", name, Region::new);
            set("world", box.world().getName());
            set("from", List.of(box.minX(), box.minY(), box.minZ()));
            set("to", List.of(box.maxX(), box.maxY(), box.maxZ()));
        }

        /**
         * {@code <region>} 치환자에 표시할 이름을 정합니다.
         *
         * @param text 이름
         * @return 이 builder
         */
        public Builder name(String text) { return set("name", text); }

        /**
         * 겹쳤을 때의 우선순위를 정합니다.
         *
         * @param value 클수록 우선
         * @return 이 builder
         */
        public Builder priority(int value) { return set("priority", value); }

        /**
         * 허용할지 정합니다.
         *
         * @param flag {@code build}, {@code interact}, {@code pvp}, {@code damage}, {@code mob-damage}, {@code mob-spawn}, {@code explode}, {@code hunger}, {@code drop-items}, {@code keep-inventory}, {@code fly}
         * @param allowed 허용하면 {@code true}
         * @return 이 builder
         */
        public Builder flag(String flag, boolean allowed) { return set("flags." + flag, allowed); }

        /**
         * 들어올 수 있는 조건을 정합니다.
         *
         * @param condition 액션의 {@code if}와 같은 조건
         * @return 이 builder
         */
        public Builder entry(String condition) { return set("entry", condition); }

        /**
         * 들어올 때 실행할 액션을 더합니다. 코드로 처리하려면 {@link RegionEnterEvent}를 쓰세요.
         *
         * @param actions 액션
         * @return 이 builder
         */
        public Builder onEnter(String... actions) { return add("enter", (Object[]) actions); }

        /**
         * 나갈 때 실행할 액션을 더합니다.
         *
         * @param actions 액션
         * @return 이 builder
         */
        public Builder onLeave(String... actions) { return add("leave", (Object[]) actions); }

        /**
         * 안에 있는 동안 되풀이할 액션을 정합니다.
         *
         * @param time 간격; 0.5초 이상
         * @param actions 액션
         * @return 이 builder
         */
        public Builder every(Duration time, String... actions) { return set("every", time).add("run", (Object[]) actions); }

        /**
         * 안에 있는 동안만 보여 줄 HUD를 정합니다.
         *
         * @param huds HUD의 ID
         * @return 이 builder
         */
        public Builder huds(String... huds) { return add("huds", (Object[]) huds); }
    }
}
