package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

/**
 * 몹 위에 씌우는 3D 모델입니다. 몹을 투명하게 만들고 모델을 Item Display로 태워 보여 줍니다.
 *
 * <pre>{@code
 * MobTexture golem = MobTexture.fromPath(plugin, "mobs/golem.bbmodel");
 * golem.apply(entity);
 * MobTexture.clear(entity);
 * }</pre>
 *
 * <p>모델은 몹이 보는 방향을 따라 돌지만 걷기 같은 애니메이션은 아직 없습니다. 적용 정보는 몹에 저장되므로 청크가 다시
 * 로드되거나 서버가 재시작되어도 유지됩니다.
 *
 * <p>모델을 태운 상태에서는 Bukkit의 {@code Entity.teleport}가 실패할 수 있습니다. 순간이동하려면 먼저 {@link #clear(Entity)}를
 * 호출하고 이동한 뒤 다시 적용하세요. 투명해진 몹도 들고 있는 아이템과 갑옷은 보입니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record MobTexture(String id) implements Texture {
    /**
     * ID로 모델을 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 모델을 뜻함
     * @return 해당 ID의 모델
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static MobTexture fromId(String id) {
        return new MobTexture(SnowProvider.get().pack().resolveId(id));
    }

    /**
     * 플러그인 data folder의 bbmodel 또는 모델 JSON을 등록합니다. ID는 확장자와 맨 앞의 {@code mobs/}를 뺀 경로입니다.
     *
     * @param plugin 모델을 소유할 플러그인
     * @param path data folder 기준 경로
     * @return 등록된 모델
     * @throws IllegalArgumentException 모델 파일이 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static MobTexture fromPath(Plugin plugin, String path) {
        return from(plugin, TextureNames.strip(path, "mobs/"), TextureSource.file(plugin, path));
    }

    /**
     * 플러그인 JAR 안의 bbmodel 또는 모델 JSON을 등록합니다.
     *
     * @param plugin 모델을 소유할 플러그인
     * @param path JAR 기준 경로
     * @return 등록된 모델
     * @throws IllegalArgumentException 모델 파일이 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static MobTexture fromResource(Plugin plugin, String path) {
        return from(plugin, TextureNames.strip(path, "mobs/"), TextureSource.resource(plugin, path));
    }

    /**
     * 직접 만든 source의 모델을 등록합니다.
     *
     * @param plugin 모델을 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param source bbmodel 또는 JSON을 읽는 source
     * @return 등록된 모델
     * @throws IllegalArgumentException 모델 파일이 아니거나 이름에 사용할 수 없는 문자가 있는 경우
     */
    public static MobTexture from(Plugin plugin, String name, TextureSource source) {
        return new MobTexture(SnowProvider.get().pack().registerMob(plugin, name, source));
    }

    /**
     * 몹에 이 모델을 적용합니다. 이미 다른 모델이 있으면 바꿉니다. 몹을 소유한 스레드에서 호출해야 합니다.
     *
     * @param entity 모델을 씌울 엔티티
     * @throws IllegalArgumentException 플레이어인 경우
     */
    public void apply(Entity entity) {
        SnowProvider.get().pack().applyMob(entity, this);
    }

    /**
     * 몹에서 모델을 제거하고 다시 보이게 합니다. 모델이 없으면 아무 일도 하지 않습니다. 몹을 소유한 스레드에서 호출해야 합니다.
     *
     * @param entity 모델을 제거할 엔티티
     */
    public static void clear(Entity entity) {
        SnowProvider.get().pack().applyMob(entity, null);
    }
}
