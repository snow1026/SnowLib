package io.github.lumpq.snowlib.content;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.List;

/**
 * 모델, 능력치, 기술, 드롭을 정한 몹입니다. {@code plugins/SnowLibrary/content/mobs}의 yml로 만듭니다.
 *
 * <pre>{@code
 * LivingEntity boss = CustomMob.fromId("ruby_golem").spawn(location);
 * }</pre>
 *
 * <p>어떤 몹인지는 엔티티에 저장되므로 서버를 다시 시작해도 기술과 드롭이 유지됩니다. 기술을 쓸 때마다
 * {@link CustomMobSkillEvent}가 호출됩니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record CustomMob(String id) {
    /**
     * ID로 몹을 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 몹을 뜻함
     * @return 해당 ID의 몹
     */
    public static CustomMob fromId(String id) { return new CustomMob(SnowProvider.get().pack().resolveId(id)); }

    /**
     * 엔티티가 어떤 커스텀 몹인지 확인합니다.
     *
     * @param entity 확인할 엔티티
     * @return 커스텀 몹; 아니면 {@code null}
     */
    public static CustomMob of(Entity entity) { return SnowProvider.get().content().mobOf(entity); }

    /**
     * 등록된 모든 커스텀 몹을 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<CustomMob> all() { return SnowProvider.get().content().mobs(); }

    /**
     * 몹을 소환합니다. 위치를 소유한 스레드에서 호출해야 합니다.
     *
     * @param location 소환할 위치
     * @return 소환한 몹
     * @throws IllegalArgumentException 등록되지 않은 몹인 경우
     */
    public LivingEntity spawn(Location location) { return SnowProvider.get().content().spawnMob(this, location); }

    /**
     * 레벨을 정해 소환합니다.
     *
     * @param location 위치
     * @param level 레벨; 몹의 {@code attributes}와 {@code stats} 수식에서 {@code level}로 쓰임
     * @return 소환한 몹
     */
    public LivingEntity spawn(Location location, int level) { return SnowProvider.get().content().spawnMob(this, location, level); }

    /**
     * 몹의 레벨을 구합니다.
     *
     * @param entity 엔티티
     * @return 레벨; 커스텀 몹이 아니면 0
     */
    public static int levelOf(Entity entity) { return SnowProvider.get().content().mobLevel(entity); }
}
