package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.LivingEntity;

import java.util.Map;

/**
 * 글로 적은 계산식입니다. 한 번 읽어 두고 여러 번 계산할 수 있습니다.
 *
 * <pre>{@code
 * Formula damage = Formula.of("(10 + stat.strength * 1.5) * (1 + level / 10)");
 * double value = damage.eval(player, Map.of("level", 3.0));
 * }</pre>
 *
 * <ul>
 *   <li>연산: {@code + - * / % ^}, 비교 {@code > >= < <= == !=}, {@code && || !}, {@code 조건 ? 참 : 거짓}</li>
 *   <li>함수: min, max, clamp, floor, ceil, round, abs, sqrt, pow, log, exp, sin, cos, random(최소, 최대)</li>
 *   <li>변수: {@code health}, {@code max_health}, {@code stat.이름}, {@code gauge.이름}, {@code track.이름}, {@code balance.이름},
 *       {@code status.이름}(중첩 수), {@code var.이름}, {@code attribute.이름}. 앞에 {@code target.}을 붙이면 상대의 값</li>
 *   <li>{@code <placeholder>}도 숫자로 바꿔 씁니다. 이름에 {@code /}가 있으면 {@code {stat.example/power}}처럼 감쌉니다.</li>
 * </ul>
 */
public interface Formula {
    /**
     * 수식을 읽습니다.
     *
     * @param text 수식
     * @return 계산할 수 있는 수식
     * @throws IllegalArgumentException 문법이 틀린 경우
     */
    static Formula of(String text) { return SnowProvider.get().systems().formula(text); }

    /** {@return 원래의 글} */
    String text();

    /**
     * 계산합니다. 알 수 없는 변수와 계산할 수 없는 값은 0이 됩니다.
     *
     * @param self 기준이 되는 엔티티; 없으면 {@code null}
     * @param target 상대 엔티티; 없으면 {@code null}
     * @param values 이번 계산에서만 쓰는 변수
     * @return 결과
     */
    double eval(LivingEntity self, LivingEntity target, Map<String, Double> values);

    /**
     * 엔티티를 기준으로 계산합니다.
     *
     * @param self 기준이 되는 엔티티
     * @return 결과
     */
    default double eval(LivingEntity self) { return eval(self, null, Map.of()); }

    /**
     * 엔티티와 추가 변수로 계산합니다.
     *
     * @param self 기준이 되는 엔티티
     * @param values 이번 계산에서만 쓰는 변수
     * @return 결과
     */
    default double eval(LivingEntity self, Map<String, Double> values) { return eval(self, null, values); }

    /** 수식의 변수 하나를 구하는 함수입니다. */
    @FunctionalInterface
    interface Variable {
        /**
         * 값을 구합니다.
         *
         * @param entity 기준이 되는 엔티티
         * @param name 점 뒤의 이름; 없으면 빈 문자열
         * @return 값
         */
        double value(LivingEntity entity, String name);
    }

    /** 수식에서 부르는 함수입니다. */
    @FunctionalInterface
    interface Function {
        /**
         * 계산합니다.
         *
         * @param args 괄호 안의 값
         * @return 결과
         */
        double apply(double[] args);
    }
}
