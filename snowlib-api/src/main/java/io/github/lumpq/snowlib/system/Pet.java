package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 플레이어가 모으고, 부르고, 키우고, 탈 수 있는 펫입니다. 가진 펫과 레벨, 이름은 저장됩니다. yml에서는 {@code content/pets}에 정의합니다.
 *
 * <pre>{@code
 * Pet.builder(plugin, "bear").name("<gold>아기 곰").type("polar_bear")
 *         .stat("defense", "level * 2")            // 데리고 있는 동안 주인에게
 *         .attack("3 + level", Duration.ofSeconds(1))
 *         .levels(20, "50 * level").xp("kill", "level * 2")
 *         .mount(0.35, 1)
 *         .register();
 *
 * Pet.fromId("bear").give(player);
 * Pet.fromId("bear").summon(player);
 * }</pre>
 *
 * <p>설정: {@code name}, {@code lore}, {@code icon}, {@code type}(바닐라 몹) 또는 {@code mob}(커스텀 몹), {@code attributes}, {@code baby}, {@code scale},
 * {@code follow}(near, far, speed), {@code attack}(damage, every, reach, arrow, cast, run), {@code invulnerable}, {@code respawn}, {@code stats},
 * {@code abilities}(주인에게 줌), {@code max-level}, {@code xp}, {@code sources}, {@code mount}(speed, sprint, jump, fly, swim),
 * {@code summon}, {@code dismiss}, {@code level-up}(효과 목록). 수식에서 {@code level}은 펫의 레벨입니다.
 */
@SuppressWarnings("unused")
public interface Pet extends SnowEntry {
    /**
     * ID로 펫을 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static Pet fromId(String id) { return SnowProvider.get().systems().entry(Pet.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<Pet> all() { return SnowProvider.get().systems().entries(Pet.class); }

    /**
     * 코드로 펫을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /**
     * 플레이어가 가진 펫을 찾습니다.
     *
     * @param player 플레이어
     * @return 가진 펫
     */
    static List<Pet> owned(Player player) { return all().stream().filter(pet -> pet.has(player)).toList(); }

    /**
     * 엔티티가 어떤 펫인지 확인합니다.
     *
     * @param entity 엔티티
     * @return 펫; 아니면 {@code null}
     */
    static Pet of(Entity entity) { return SnowProvider.get().systems().petOf(entity); }

    /**
     * 펫의 주인을 찾습니다.
     *
     * @param entity 엔티티
     * @return 접속 중인 주인; 펫이 아니면 {@code null}
     */
    static Player owner(Entity entity) { return SnowProvider.get().systems().petOwner(entity); }

    /**
     * 가진 펫을 보고 부르는 창을 엽니다.
     *
     * @param player 플레이어
     */
    static void openMenu(Player player) { SnowProvider.get().systems().openPets(player); }

    /**
     * 가졌는지 확인합니다.
     *
     * @param player 플레이어
     * @return 가졌으면 {@code true}
     */
    boolean has(Player player);

    /**
     * 펫을 줍니다.
     *
     * @param player 플레이어
     * @return 이미 있으면 {@code false}
     */
    boolean give(Player player);

    /**
     * 펫을 빼앗습니다. 레벨과 이름도 사라집니다.
     *
     * @param player 플레이어
     */
    void take(Player player);

    /**
     * 펫을 부릅니다. 데리고 다닐 수 있는 수를 넘으면 먼저 부른 펫을 돌려보냅니다. 다시 접속하거나 월드를 옮겨도 따라옵니다.
     *
     * @param player 플레이어
     * @return 결과
     */
    Result summon(Player player);

    /**
     * 펫을 돌려보냅니다.
     *
     * @param player 플레이어
     */
    void dismiss(Player player);

    /**
     * 불러낸 펫의 엔티티를 찾습니다.
     *
     * @param player 주인
     * @return 엔티티; 부르지 않았으면 {@code null}
     */
    LivingEntity entity(Player player);

    /**
     * 펫에 탑니다. {@code mount}를 정한 펫만 탈 수 있고, 부르지 않았으면 먼저 부릅니다.
     *
     * @param player 주인
     * @return 탔으면 {@code true}
     */
    boolean ride(Player player);

    /**
     * 레벨을 읽습니다.
     *
     * @param player 주인
     * @return 레벨; 가지지 않았으면 0
     */
    int level(Player player);

    /**
     * 레벨을 정합니다.
     *
     * @param player 주인
     * @param level 레벨
     */
    void level(Player player, int level);

    /**
     * 경험치를 줍니다.
     *
     * @param player 주인
     * @param amount 경험치
     * @return 오른 레벨
     */
    int addXp(Player player, double amount);

    /**
     * 지금 레벨에서 모은 비율을 구합니다.
     *
     * @param player 주인
     * @return 0부터 1까지; 최대 레벨이면 1
     */
    double progress(Player player);

    /**
     * 주인이 지은 이름을 읽습니다.
     *
     * @param player 주인
     * @return 이름; 짓지 않았으면 정의한 이름
     */
    String nickname(Player player);

    /**
     * 이름을 짓습니다. 태그는 글자 그대로 보입니다.
     *
     * @param player 주인
     * @param name 이름; {@code null}이면 정의한 이름으로 되돌림
     */
    void nickname(Player player, String name);

    /** 부르기의 결과입니다. */
    enum Result {
        /** 불렀거나 이미 옆에 있음 */
        SUCCESS,
        /** 가지지 않은 펫 */
        NOT_OWNED,
        /** 쓰러진 뒤 아직 회복하는 중 */
        RESTING,
        /** 이벤트가 취소되었거나 부를 수 없는 상태 */
        CANCELLED
    }

    /** {@link Pet}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends GrantBuilder<Pet, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, Pet.class, name); }

        /**
         * 표시할 이름을 정합니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 창에 표시할 설명을 정합니다.
         *
         * @param lines MiniMessage 설명
         * @return 이 builder
         */
        public Builder lore(String... lines) { return list("lore", (Object[]) lines); }

        /**
         * 창에 표시할 아이템을 정합니다.
         *
         * @param item 재료나 커스텀 아이템의 ID
         * @return 이 builder
         */
        public Builder icon(String item) { return set("icon", item); }

        /**
         * 바닐라 몹의 모습으로 만듭니다.
         *
         * @param entityType {@code wolf} 같은 종류
         * @return 이 builder
         */
        public Builder type(String entityType) { return set("type", entityType); }

        /**
         * 커스텀 몹의 모습과 능력치로 만듭니다.
         *
         * @param customMob {@code content/mobs}의 ID
         * @return 이 builder
         */
        public Builder mob(String customMob) { return set("mob", customMob); }

        /**
         * 바닐라 속성을 정합니다.
         *
         * @param attribute {@code max_health} 같은 속성
         * @param value 숫자나 수식
         * @return 이 builder
         */
        public Builder attribute(String attribute, Object value) { return set("attributes." + attribute, value); }

        /**
         * 새끼로 만듭니다.
         *
         * @return 이 builder
         */
        public Builder baby() { return set("baby", true); }

        /**
         * 주인이 싸우는 상대를 공격하게 합니다. 정하지 않으면 따라다니기만 합니다.
         *
         * @param damage 피해인 숫자나 수식
         * @param every 공격 간격
         * @return 이 builder
         */
        public Builder attack(Object damage, Duration every) { return set("attack.damage", damage).set("attack.every", every); }

        /**
         * 다치고 쓰러질 수 있게 합니다. 정하지 않으면 무적입니다.
         *
         * @param rest 쓰러진 뒤 다시 부를 수 있을 때까지의 시간
         * @return 이 builder
         */
        public Builder mortal(Duration rest) { return set("invulnerable", false).set("respawn", rest); }

        /**
         * 레벨을 정합니다.
         *
         * @param max 최대 레벨
         * @param xp 다음 레벨까지의 경험치인 숫자나 수식
         * @return 이 builder
         */
        public Builder levels(int max, Object xp) { return set("max-level", max).set("xp", xp); }

        /**
         * 데리고 다니는 동안 주인이 한 일로 경험치를 얻게 합니다.
         *
         * @param activity {@code kill}, {@code break} 같은 활동
         * @param xp 경험치인 숫자나 수식
         * @return 이 builder
         */
        public Builder xp(String activity, Object xp) { return add("sources", Map.of("type", activity, "xp", xp)); }

        /**
         * 탈 수 있게 합니다.
         *
         * @param speed 한 틱에 움직이는 블록 수인 숫자나 수식
         * @param jump 점프의 세기인 숫자나 수식; 1이 플레이어의 점프
         * @return 이 builder
         */
        public Builder mount(Object speed, Object jump) { return set("mount.speed", speed).set("mount.jump", jump); }

        /**
         * 타고 날 수 있게 합니다.
         *
         * @param speed 한 틱에 움직이는 블록 수인 숫자나 수식
         * @return 이 builder
         */
        public Builder flyingMount(Object speed) { return set("mount.speed", speed).set("mount.fly", true); }

        /**
         * 불렀을 때 실행합니다. 대상은 주인입니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onSummon(Effect... effects) { return effects("summon", effects); }

        /**
         * 돌려보낼 때 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onDismiss(Effect... effects) { return effects("dismiss", effects); }

        /**
         * 레벨이 올랐을 때 실행합니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onLevelUp(Effect... effects) { return effects("level-up", effects); }
    }
}
