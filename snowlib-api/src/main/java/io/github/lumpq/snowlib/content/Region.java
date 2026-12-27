package io.github.lumpq.snowlib.content;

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
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 구역을 뜻함
     * @return 해당 ID의 구역
     */
    public static Region fromId(String id) { return new Region(SnowProvider.get().pack().resolveId(id)); }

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
}
