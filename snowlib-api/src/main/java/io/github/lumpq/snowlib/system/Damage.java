package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.math.Chance;
import org.bukkit.entity.LivingEntity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 계산 중인 피해 한 번입니다. 직접 만들어 줄 수도 있고, 바닐라 공격이 들어올 때 라이브러리가 만들어 단계에 넘기기도 합니다.
 *
 * <pre>{@code
 * Damage.of(20).type("fire").attacker(player).deal(target);
 * }</pre>
 */
public final class Damage {
    private final double base;
    private final Set<String> tags = new HashSet<>();
    private final Map<String, Double> values = new HashMap<>();
    private LivingEntity attacker;
    private LivingEntity victim;
    private String type;
    private double amount;
    private boolean cancelled;
    private boolean knockback = true;
    private double lifesteal;

    private Damage(double base) {
        this.base = base;
        this.amount = base;
    }

    /**
     * 새 피해를 만듭니다.
     *
     * @param amount 계산하기 전의 피해
     * @return 피해
     */
    public static Damage of(double amount) { return new Damage(amount); }

    /** {@return 계산하기 전의 피해} */
    public double base() { return base; }

    /** {@return 지금까지 계산한 피해} */
    public double amount() { return amount; }

    /**
     * 피해를 바꿉니다.
     *
     * @param value 새 값; 0보다 작으면 0
     * @return 이 피해
     */
    public Damage amount(double value) {
        amount = Double.isFinite(value) ? Math.max(0, value) : 0;
        return this;
    }

    /** {@return 피해를 준 엔티티; 없으면 {@code null}} */
    public LivingEntity attacker() { return attacker; }

    /**
     * 피해를 준 엔티티를 정합니다.
     *
     * @param entity 엔티티
     * @return 이 피해
     */
    public Damage attacker(LivingEntity entity) {
        attacker = entity;
        return this;
    }

    /** {@return 피해를 받는 엔티티; {@link #deal} 전에는 {@code null}} */
    public LivingEntity victim() { return victim; }

    /**
     * 피해를 받는 엔티티를 정합니다. 보통은 {@link #deal}이 정합니다.
     *
     * @param entity 엔티티
     * @return 이 피해
     */
    public Damage victim(LivingEntity entity) {
        victim = entity;
        return this;
    }

    /** {@return 피해 종류의 ID; 정하지 않았으면 {@code null}} */
    public String type() { return type; }

    /**
     * 피해 종류를 정합니다.
     *
     * @param id 종류의 ID 또는 짧은 이름
     * @return 이 피해
     */
    public Damage type(String id) {
        type = id == null ? null : DamageType.fromId(id).id();
        return this;
    }

    /**
     * 태그를 붙입니다. 단계끼리 정보를 주고받을 때 씁니다. {@code critical}이 붙으면 치명타로 표시됩니다.
     *
     * @param tag 태그
     * @return 이 피해
     */
    public Damage tag(String tag) {
        tags.add(tag);
        return this;
    }

    /**
     * 태그가 있는지 확인합니다.
     *
     * @param tag 태그
     * @return 있으면 {@code true}
     */
    public boolean has(String tag) { return tags.contains(tag); }

    /** {@return 붙은 태그} */
    public Set<String> tags() { return Set.copyOf(tags); }

    /** {@return 단계의 수식에서 쓸 수 있는 변수; 바꿀 수 있음} */
    public Map<String, Double> values() { return values; }

    /** {@return 공격으로 밀려나는지} */
    public boolean knockback() { return knockback; }

    /**
     * 공격으로 밀려날지 정합니다.
     *
     * @param value 밀려날지 여부
     * @return 이 피해
     */
    public Damage knockback(boolean value) {
        knockback = value;
        return this;
    }

    // ---- 자주 쓰는 계산 ----
    /**
     * 피해를 위아래로 조금 흔듭니다.
     *
     * @param percent 흔들 폭(퍼센트)
     * @return 이 피해
     */
    public Damage vary(double percent) { return amount(Chance.around(amount, percent)); }

    /**
     * 확률로 치명타를 냅니다. 치명타면 {@code critical} 태그가 붙어 피해 숫자와 단계에서 구분할 수 있습니다.
     *
     * @param chance 확률(퍼센트)
     * @param multiplier 치명타일 때 곱할 배수
     * @return 이 피해
     */
    public Damage critical(double chance, double multiplier) { return Chance.percent(chance) ? amount(amount * multiplier).tag("critical") : this; }

    /**
     * 조건이 맞으면 피해를 곱합니다. 뒤에서 공격하거나 상대가 기절했을 때의 추가 피해에 씁니다.
     *
     * <pre>{@code
     * Damage.of(10).attacker(player).bonus(Combat.behind(player, target), 1.5).deal(target);
     * }</pre>
     *
     * @param condition 조건
     * @param multiplier 곱할 배수
     * @return 이 피해
     */
    public Damage bonus(boolean condition, double multiplier) { return condition ? amount(amount * multiplier) : this; }

    /**
     * 준 피해의 일부만큼 공격자를 회복합니다.
     *
     * @param percent 회복할 퍼센트
     * @return 이 피해
     */
    public Damage lifesteal(double percent) {
        lifesteal = percent;
        return this;
    }

    /** 피해를 막습니다. */
    public void cancel() { cancelled = true; }

    /** {@return 막혔는지} */
    public boolean cancelled() { return cancelled; }

    /**
     * 모든 단계를 계산하고 피해를 줍니다. 무적 시간을 무시합니다. 대상을 소유한 스레드에서 호출하세요.
     *
     * @param target 대상
     * @return 실제로 준 피해; 막혔으면 0
     */
    public double deal(LivingEntity target) {
        double dealt = SnowProvider.get().systems().deal(victim(target));
        if (lifesteal > 0 && attacker != null && dealt > 0) Combat.heal(attacker, dealt * lifesteal / 100);
        return dealt;
    }
}
