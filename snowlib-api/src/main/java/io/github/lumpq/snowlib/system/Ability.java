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
    /** 저절로 발동하는 때입니다. */
    enum Trigger {
        /** 때렸을 때 */
        HIT,
        /** 맞았을 때 */
        HURT,
        /** 처치했을 때 */
        KILL,
        /** 다른 기술을 썼을 때 */
        CAST,
        /** 웅크렸을 때 */
        SNEAK,
        /** 정한 간격마다 */
        TIMER
    }

    /** 시전을 끊는 일입니다. */
    enum Interrupt {
        /** 움직임 */
        MOVE,
        /** 피해 */
        DAMAGE
    }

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
        /** 상태 효과나, 기술을 막은 땅이라 쓸 수 없음 */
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
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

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

    /** {@link Ability}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends EntryBuilder<Ability, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, Ability.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 설명을 정합니다.
         *
         * @param lines MiniMessage 줄
         * @return 이 builder
         */
        public Builder lore(String... lines) { return list("lore", (Object[]) lines); }

        /**
         * 메뉴에 표시할 아이템을 정합니다.
         *
         * @param item 바닐라 이름이나 커스텀 아이템 ID
         * @return 이 builder
         */
        public Builder icon(String item) { return set("icon", item); }

        /**
         * 최고 레벨을 정합니다.
         *
         * @param level 1 이상
         * @return 이 builder
         */
        public Builder maxLevel(int level) { return set("max-level", level); }

        /**
         * 태그를 정합니다.
         *
         * @param tags 묶어서 다룰 때 쓸 이름
         * @return 이 builder
         */
        public Builder tags(String... tags) { return list("tags", (Object[]) tags); }

        /**
         * 쓸 수 있는 조건을 정합니다.
         *
         * @param condition yml의 {@code if}와 같은 조건
         * @return 이 builder
         */
        public Builder condition(String condition) { return set("if", condition); }

        /**
         * 쓸 때 줄어드는 게이지를 정합니다. 여러 번 부를 수 있습니다.
         *
         * @param gauge 게이지의 이름
         * @param amount 숫자나 수식. {@code level}을 쓸 수 있음
         * @return 이 builder
         */
        public Builder cost(String gauge, Object amount) { return set("cost." + gauge, amount); }

        /**
         * 대기시간을 정합니다.
         *
         * @param time {@link Duration}이나 초 단위 수식
         * @return 이 builder
         */
        public Builder cooldown(Object time) { return set("cooldown", time); }

        /**
         * 대기시간을 함께 쓰는 기술끼리 묶습니다.
         *
         * @param group 묶음의 이름
         * @return 이 builder
         */
        public Builder cooldownGroup(String group) { return set("cooldown-group", group); }

        /**
         * 모아 둘 수 있는 횟수를 정합니다.
         *
         * @param count 숫자나 수식
         * @return 이 builder
         */
        public Builder charges(Object count) { return set("charges", count); }

        /**
         * 시전 시간을 정합니다.
         *
         * @param time {@link Duration}이나 초 단위 수식
         * @param interrupts 시전을 끊는 일
         * @return 이 builder
         */
        public Builder castTime(Object time, Interrupt... interrupts) { return set("cast-time", time).list("interrupt", java.util.Arrays.stream(interrupts).map(by -> (Object) by.name().toLowerCase(java.util.Locale.ROOT)).toArray()); }

        /**
         * 다른 기술을 쓴 직후에만 쓸 수 있게 해 연계를 만듭니다.
         *
         * @param ability 먼저 써야 하는 기술
         * @param within 이어서 써야 하는 시간
         * @return 이 builder
         */
        public Builder after(String ability, Duration within) { return set("after.ability", ability).set("after.within", within); }

        /**
         * 대상을 고르는 방법을 정합니다.
         *
         * @param targeter {@link Targets}나 직접 만든 대상
         * @return 이 builder
         */
        public Builder target(Targeter targeter) { return set("target", targeter); }

        /**
         * 대상이 없으면 쓸 수 없게 합니다.
         *
         * @return 이 builder
         */
        public Builder requireTarget() { return set("require-target", true); }

        /**
         * 직접 쓰지 않아도 저절로 발동하게 합니다.
         *
         * @param triggers 발동하는 때
         * @return 이 builder
         */
        public Builder passive(Trigger... triggers) { return list("when", java.util.Arrays.stream(triggers).map(trigger -> (Object) trigger.name().toLowerCase(java.util.Locale.ROOT)).toArray()); }

        /**
         * {@link Trigger#TIMER}의 간격을 정합니다.
         *
         * @param time 간격
         * @return 이 builder
         */
        public Builder every(Duration time) { return set("every", time); }

        /**
         * 저절로 발동할 확률을 정합니다.
         *
         * @param percent 0~100의 숫자나 수식
         * @return 이 builder
         */
        public Builder chance(Object percent) { return set("chance", percent); }

        /**
         * 시전을 시작할 때 시전자에게 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onStart(Effect... effects) { return effects("start", effects); }

        /**
         * 시전을 마치면 시전자에게 한 번 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onCast(Effect... effects) { return effects("run", effects); }

        /**
         * 고른 대상마다 실행합니다.
         *
         * @param effects 실행할 효과. {@code context.target()}이 맞은 대상
         * @return 이 builder
         */
        public Builder onHit(Effect... effects) { return effects("effects", effects); }
    }
}
