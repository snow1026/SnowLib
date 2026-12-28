package io.github.lumpq.snowlib.content;

import java.util.Locale;
import java.util.Map;
import java.time.Duration;
import io.github.lumpq.snowlib.ai.MobBrain;
import io.github.lumpq.snowlib.pack.MobTexture;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BarColor;
import org.bukkit.plugin.Plugin;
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
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 몹
     */
    public static CustomMob fromId(String id) { return new CustomMob(SnowProvider.get().content().resolve("mobs", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("mobs", id); }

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

    /**
     * 코드로 몹을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @param type 바탕이 되는 바닐라 몹; 예: {@code zombie}
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name, String type) { return new Builder(plugin, name, type); }

    /** {@link CustomMob}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    public static final class Builder extends ContentBuilder<CustomMob, Builder> {
        private Builder(Plugin plugin, String name, String type) {
            super(plugin, "mobs", name, CustomMob::new);
            set("type", type);
        }

        /**
         * 머리 위에 표시할 이름을 정합니다. {@code <mob_level>}은 레벨입니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini).set("show-name", true); }

        /**
         * 리소스팩의 모델을 씁니다.
         *
         * @param texture 모델
         * @return 이 builder
         */
        public Builder model(MobTexture texture) { return set("model", texture.id()); }

        /**
         * 소환할 때 고를 레벨의 범위를 정합니다.
         *
         * @param min 최소
         * @param max 최대
         * @return 이 builder
         */
        public Builder level(int min, int max) { return set("level", min + "-" + max); }

        /**
         * 바닐라 속성을 정합니다.
         *
         * @param attribute {@code max_health} 같은 속성
         * @param value 숫자나 {@code level}을 쓰는 수식
         * @return 이 builder
         */
        public Builder attribute(String attribute, Object value) { return set("attributes." + attribute, value); }

        /**
         * 능력치를 정합니다.
         *
         * @param stat 능력치의 이름
         * @param value 숫자나 수식
         * @return 이 builder
         */
        public Builder stat(String stat, Object value) { return set("stats." + stat, value); }

        /**
         * 패시브 기술을 줍니다.
         *
         * @param ability 기술의 이름
         * @param level 레벨인 숫자나 수식
         * @return 이 builder
         */
        public Builder ability(String ability, Object level) { return set("abilities." + ability, level); }

        /**
         * 장비를 입힙니다. 떨어뜨리지 않습니다.
         *
         * @param slot {@code hand}, {@code offhand}, {@code head}, {@code chest}, {@code legs}, {@code feet}
         * @param item 재료나 커스텀 아이템의 ID
         * @return 이 builder
         */
        public Builder equipment(String slot, String item) { return set("equipment." + slot, item); }

        /**
         * 행동 규칙을 정합니다. 청크가 다시 올라와도 자동으로 들어갑니다.
         *
         * @param brain 규칙
         * @return 이 builder
         */
        public Builder brain(MobBrain brain) { return set("brain", brain); }

        /**
         * 떨어뜨릴 것을 더합니다.
         *
         * @param drops {@code diamond 2}나 {@code loot:golem} 형식
         * @return 이 builder
         */
        public Builder drops(String... drops) { return add("drops", (Object[]) drops); }

        /**
         * 떨어뜨릴 경험치를 정합니다.
         *
         * @param amount 경험치
         * @return 이 builder
         */
        public Builder experience(int amount) { return set("experience", amount); }

        /**
         * 가까운 플레이어에게 보스바를 보여 줍니다.
         *
         * @param color 색
         * @param style 모양
         * @param range 보이는 거리
         * @return 이 builder
         */
        public Builder bossBar(BarColor color, BarStyle style, double range) { return set("bossbar.color", color.name().toLowerCase(Locale.ROOT)).set("bossbar.style", style.name().toLowerCase(Locale.ROOT)).set("bossbar.range", range); }

        /**
         * 멀어져도 사라지지 않게 합니다.
         *
         * @return 이 builder
         */
        public Builder persistent() { return set("persistent", true); }

        /**
         * 햇빛에 타지 않게 합니다.
         *
         * @return 이 builder
         */
        public Builder noBurn() { return set("burn", false); }

        /**
         * 일정한 간격으로 기술을 쓰게 합니다. 더 자세한 조건은 {@link #skill}로 정합니다.
         *
         * @param ability 기술의 ID
         * @param every 간격
         * @param range 이 안에 플레이어가 있을 때만
         * @return 이 builder
         */
        public Builder cast(String ability, Duration every, double range) { return set("skills." + ability.replace(':', '_') + ".when", "timer").set("skills." + ability.replace(':', '_') + ".every", every).set("skills." + ability.replace(':', '_') + ".range", range).set("skills." + ability.replace(':', '_') + ".cast", ability); }

        /**
         * yml의 {@code skills}와 같은 설정으로 기술을 더합니다.
         *
         * @param name 기술의 이름
         * @param settings {@code when}, {@code cooldown}, {@code run} 같은 설정
         * @return 이 builder
         */
        public Builder skill(String name, Map<String, ?> settings) { return set("skills." + name, settings); }
    }
}
