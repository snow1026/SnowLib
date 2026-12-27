package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;

/**
 * 조건, 대가, 대기시간, 대상, 효과를 묶은 기술입니다. 플레이어와 몹이 같은 기술을 쓸 수 있습니다. yml에서는 {@code content/abilities}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code lore}, {@code icon}, {@code max-level}, {@code tags}, {@code if}, {@code cost}(게이지 이름: 수식), {@code cooldown}(초, 수식 가능),
 * {@code cooldown-group}, {@code charges}, {@code cast-time}, {@code interrupt}(move, damage), {@code after}(ability, within), {@code target}, {@code require-target},
 * {@code start}(시전을 시작할 때 한 번), {@code run}(발동할 때 한 번), {@code effects}(대상마다), {@code when}(패시브: hit, hurt, kill, cast, sneak, timer), {@code every}, {@code chance}
 */
public interface Ability extends SnowEntry {
    /** 시전 결과입니다. */
    enum Result {
        /** 발동했거나 시전을 시작함 */
        SUCCESS,
        /** 대기시간이 남음 */
        COOLDOWN,
        /** 게이지가 모자람 */
        COST,
        /** {@code if}나 {@code after} 조건이 맞지 않음 */
        CONDITION,
        /** 대상이 없음 */
        NO_TARGET,
        /** 다른 기술을 시전하는 중 */
        BUSY,
        /** 상태 효과가 기술을 막음 */
        PREVENTED,
        /** 이벤트가 취소됨 */
        CANCELLED
    }

    /**
     * ID로 기술을 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static Ability fromId(String id) { return SnowProvider.get().systems().entry(Ability.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<Ability> all() { return SnowProvider.get().systems().entries(Ability.class); }

    /**
     * 코드로 기술을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static EntryBuilder<Ability> builder(Plugin plugin, String name) { return new EntryBuilder<>(plugin, Ability.class, name); }

    /** {@return 최대 레벨} */
    int maxLevel();

    /**
     * 가진 레벨로 기술을 씁니다. 배우지 않았으면 1레벨로 씁니다.
     *
     * @param caster 시전자
     * @return 결과
     */
    default Result cast(LivingEntity caster) { return cast(caster, null, 0); }

    /**
     * 기술을 씁니다. 실패해도 메시지는 보내지 않습니다.
     *
     * @param caster 시전자
     * @param target 대상을 고르는 기준이 되는 상대; 없으면 {@code null}
     * @param level 레벨; 0이면 가진 레벨
     * @return 결과
     */
    Result cast(LivingEntity caster, LivingEntity target, int level);

    /**
     * 가진 레벨을 구합니다. 배운 레벨과 장비, 프로필 등이 준 레벨 중 가장 높은 것입니다.
     *
     * @param entity 엔티티
     * @return 없으면 0
     */
    int level(LivingEntity entity);

    /**
     * 기술을 배우게 합니다. 플레이어 데이터에 저장됩니다.
     *
     * @param player 플레이어
     * @param level 레벨; 0이면 잊음
     */
    void learn(Player player, int level);

    /**
     * 남은 대기시간을 구합니다.
     *
     * @param entity 엔티티
     * @return 바로 쓸 수 있으면 0
     */
    Duration cooldown(LivingEntity entity);

    /**
     * 대기시간을 바꿉니다.
     *
     * @param entity 엔티티
     * @param duration 남은 시간; 0이면 바로 쓸 수 있음
     */
    void cooldown(LivingEntity entity, Duration duration);
}
