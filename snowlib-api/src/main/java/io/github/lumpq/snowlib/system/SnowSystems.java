package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.action.ActionContext;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

/**
 * 능력치, 기술, 목표 같은 게임 구성 요소를 관리하는 서비스입니다.
 *
 * <p>항목을 다루는 일은 {@link Stat}, {@link Ability} 같은 타입의 메서드로 하고, 이 인터페이스는 새로운 종류의 효과, 대상, 계산 변수, 조건을 추가할 때 씁니다.
 * 여기서 추가한 종류는 yml에서도 바로 쓸 수 있으며, 추가한 플러그인이 비활성화되면 함께 사라집니다.
 */
public interface SnowSystems {
    /** {@return config.yml의 {@code systems.enabled}가 켜져 있는지} */
    boolean enabled();

    /**
     * ID로 항목을 가리킵니다. 정의되어 있지 않아도 만들 수 있습니다.
     *
     * @param type 항목의 타입
     * @param id {@code snowlib:이름}, {@code 플러그인:이름} 또는 짧은 이름; 짧은 이름은 snowlib에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 찾음
     * @param <T> 항목의 타입
     * @return 항목
     */
    <T extends SnowEntry> T entry(Class<T> type, String id);

    /**
     * 정의된 항목을 모두 가져옵니다.
     *
     * @param type 항목의 타입
     * @param <T> 항목의 타입
     * @return ID 순서의 목록
     */
    <T extends SnowEntry> List<T> entries(Class<T> type);

    /**
     * 항목을 등록합니다. 보통은 {@link EntryBuilder}를 씁니다.
     *
     * @param plugin 소유 플러그인
     * @param type 항목의 타입
     * @param name 이름
     * @param values yml과 같은 이름의 설정
     * @param <T> 항목의 타입
     * @return 등록한 항목
     */
    <T extends SnowEntry> T register(Plugin plugin, Class<T> type, String name, Map<String, ?> values);

    /**
     * 수식을 읽습니다.
     *
     * @param text 수식
     * @return 계산할 수 있는 수식
     * @throws IllegalArgumentException 문법이 틀린 경우
     */
    Formula formula(String text);

    /**
     * 수식에서 쓸 변수를 추가합니다. {@code prefix}가 {@code guild}이면 {@code guild.level}로 씁니다.
     *
     * @param plugin 소유 플러그인
     * @param prefix 점 앞의 이름
     * @param variable 값을 구하는 함수
     */
    void variable(Plugin plugin, String prefix, Formula.Variable variable);

    /**
     * 수식에서 쓸 함수를 추가합니다.
     *
     * @param plugin 소유 플러그인
     * @param name 함수 이름
     * @param function 계산
     */
    void function(Plugin plugin, String name, Formula.Function function);

    /**
     * 새로운 종류의 효과를 추가합니다.
     *
     * @param plugin 소유 플러그인
     * @param name yml의 {@code type}에 적을 이름
     * @param type 설정을 읽어 효과를 만드는 함수
     */
    void effectType(Plugin plugin, String name, EffectType type);

    /**
     * 새로운 종류의 대상 고르기를 추가합니다.
     *
     * @param plugin 소유 플러그인
     * @param name yml의 {@code type}에 적을 이름
     * @param type 설정을 읽어 대상을 고르는 함수를 만드는 함수
     */
    void targetType(Plugin plugin, String name, TargetType type);

    /**
     * {@code if}와 {@code require}에서 쓸 조건을 추가합니다.
     *
     * @param plugin 소유 플러그인
     * @param name 조건의 첫 단어
     * @param test 실행 정보와 나머지 단어로 참거짓을 정하는 함수
     */
    void condition(Plugin plugin, String name, BiPredicate<ActionContext, List<String>> test);

    /**
     * 이름과 설정으로 효과를 만듭니다. 기본 효과는 {@link Effects}가 더 편합니다.
     *
     * @param type 효과의 종류
     * @param values yml과 같은 이름의 설정
     * @return 효과
     */
    Effect effect(String type, Map<String, ?> values);

    /**
     * 이름과 설정으로 대상을 고르는 함수를 만듭니다. 기본 종류는 {@link Targets}가 더 편합니다.
     *
     * @param type 종류
     * @param values yml과 같은 이름의 설정
     * @return 대상을 고르는 함수
     */
    Targeter targeter(String type, Map<String, ?> values);

    /**
     * 피해 계산 단계를 추가합니다. 같은 이름의 단계가 있으면 바꿉니다.
     *
     * @param plugin 소유 플러그인
     * @param name 단계의 이름; yml 단계를 바꾸려면 {@code snowlib:이름}
     * @param order 작은 순서부터 실행
     * @param stage 계산
     */
    void damageStage(Plugin plugin, String name, int order, DamageStage stage);

    /**
     * 능력치와 기술을 주는 곳을 추가합니다. 0.5초마다, 그리고 {@link #refresh(org.bukkit.entity.LivingEntity)}를 부를 때 다시 물어봅니다.
     *
     * @param plugin 소유 플러그인
     * @param name 다른 곳과 겹치지 않는 이름
     * @param provider 능력치를 주는 함수
     */
    void statProvider(Plugin plugin, String name, StatProvider provider);

    /**
     * 능력치를 바로 다시 모읍니다.
     *
     * @param entity 엔티티
     */
    void refresh(org.bukkit.entity.LivingEntity entity);

    /**
     * 플레이어의 능력치 증감, 재화, 성장, 목표, 펫처럼 저장되는 값을 글로 담습니다. 한 계정에 캐릭터가 여럿일 때 캐릭터마다 따로 저장하는 데 씁니다.
     * 지금 걸린 상태이상은 담지 않습니다.
     *
     * @param player 접속 중인 플레이어
     * @return {@link #importState}로 되돌릴 수 있는 글
     */
    String exportState(Player player);

    /**
     * {@link #exportState}로 담은 값으로 모두 바꿉니다. 지금 값은 사라집니다.
     *
     * @param player 접속 중인 플레이어
     * @param state 담은 글; {@code null}이면 처음 온 플레이어와 같은 값
     * @throws IllegalArgumentException 글이 잘못된 경우. 이때 값은 바뀌지 않습니다.
     */
    void importState(Player player, String state);

    /**
     * 피해 단계를 계산하고 피해를 줍니다. {@link Damage#deal}과 같습니다.
     *
     * @param damage 대상을 정한 피해
     * @return 실제로 준 피해
     */
    double deal(Damage damage);

    /**
     * 플레이어가 한 일을 알립니다. {@link Activity#report}와 같습니다.
     *
     * @param player 플레이어
     * @param type 한 일의 종류
     * @param subject 대상의 ID
     * @param amount 양
     */
    void report(Player player, String type, String subject, double amount);

    /**
     * 정의된 추가 장비 칸을 한 화면에 엽니다.
     *
     * @param player 플레이어
     */
    void openEquipment(Player player);

    /**
     * 진행 중이거나 시작할 수 있는 목표를 한 화면에 엽니다.
     *
     * @param player 플레이어
     */
    void openObjectives(Player player);

    /**
     * 가진 펫을 보고 부르는 창을 엽니다.
     *
     * @param player 플레이어
     */
    void openPets(Player player);

    /**
     * 엔티티가 어떤 펫인지 확인합니다.
     *
     * @param entity 엔티티
     * @return 펫; 아니면 {@code null}
     */
    Pet petOf(org.bukkit.entity.Entity entity);

    /**
     * 펫의 주인을 찾습니다.
     *
     * @param entity 엔티티
     * @return 접속 중인 주인; 펫이 아니면 {@code null}
     */
    Player petOwner(org.bukkit.entity.Entity entity);

    /** {@return 플레이어의 기술 칸을 다루는 객체} */
    AbilityBar abilityBar();

    /**
     * 아이템에 붙은 커스텀 인챈트를 읽습니다. {@link CustomEnchant#of}를 쓰세요.
     *
     * @param item 아이템
     * @return 인챈트와 레벨
     */
    java.util.Map<CustomEnchant, Integer> enchants(org.bukkit.inventory.ItemStack item);

    /** {@return 아이템마다 다른 값을 다루는 객체} */
    ItemDataAccess items();

    /** {@return 플레이어 그룹을 다루는 객체} */
    GroupAccess groups();

    /** {@return 진행 중인 인스턴스 목록} */
    List<Instance> instances();
}
