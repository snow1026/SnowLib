package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.combat.Find;

import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * 기본으로 들어 있는 대상 고르기를 만드는 함수 모음입니다.
 *
 * <p>모든 종류에 {@code filter}(enemies, allies, players, mobs, all), {@code limit}, {@code sort}(nearest, farthest, lowest-health, random), {@code through-walls}를 함께
 * 적을 수 있습니다. 이 설정은 {@link #of(String, Map)}로 정합니다. 적은 플레이어에게는 자신과 같은 편이 아닌 모든 생물, 몹에게는 플레이어입니다.
 */
public final class Targets {
    private Targets() {}

    /**
     * 이름과 설정으로 만듭니다.
     *
     * @param type yml의 {@code type}
     * @param values yml과 같은 이름의 설정
     * @return 대상을 고르는 함수
     */
    public static Targeter of(String type, Map<String, ?> values) { return SnowProvider.get().systems().targeter(type, values); }

    /**
     * 시전자 자신을 고릅니다.
     *
     * @return 대상을 고르는 함수
     */
    public static Targeter self() { return of("self", Map.of()); }

    /**
     * 지금 대상을 그대로 씁니다. 패시브에서는 때리거나 때린 상대입니다.
     *
     * @return 대상을 고르는 함수
     */
    public static Targeter current() { return of("current", Map.of()); }

    /**
     * 바라보는 엔티티 하나를 고릅니다.
     *
     * @param range 최대 거리
     * @return 대상을 고르는 함수
     */
    public static Targeter looking(double range) { return of("looking", Map.of("range", range)); }

    /**
     * 바라보는 곳의 위치를 고릅니다. 장판이나 소환에 씁니다.
     *
     * @param range 최대 거리
     * @return 대상을 고르는 함수
     */
    public static Targeter cursor(double range) { return of("cursor", Map.of("range", range)); }

    /**
     * 기준 위치 주변의 적을 고릅니다.
     *
     * @param radius 반지름
     * @return 대상을 고르는 함수
     */
    public static Targeter radius(double radius) { return of("radius", Map.of("radius", radius)); }

    /**
     * 바라보는 곳 주변의 적을 고릅니다.
     *
     * @param range 최대 거리
     * @param radius 반지름
     * @return 대상을 고르는 함수
     */
    public static Targeter area(double range, double radius) { return of("area", Map.of("range", range, "radius", radius)); }

    /**
     * 앞쪽 부채꼴 안의 적을 고릅니다.
     *
     * @param range 거리
     * @param angle 각도
     * @return 대상을 고르는 함수
     */
    public static Targeter cone(double range, double angle) { return of("cone", Map.of("range", range, "angle", angle)); }

    /**
     * 앞으로 뻗은 직선에 닿는 적을 고릅니다.
     *
     * @param range 길이
     * @param width 폭
     * @return 대상을 고르는 함수
     */
    public static Targeter line(double range, double width) { return of("line", Map.of("range", range, "width", width)); }

    /**
     * 가장 가까운 적을 고릅니다.
     *
     * @param range 최대 거리
     * @param limit 수
     * @return 대상을 고르는 함수
     */
    public static Targeter nearest(double range, int limit) { return of("nearest", Map.of("range", range, "limit", limit)); }

    /**
     * 바라보는 적에서 시작해 가까운 적으로 이어집니다.
     *
     * @param range 첫 대상까지의 거리
     * @param jumps 이어질 수
     * @param spread 다음 대상까지의 거리
     * @return 대상을 고르는 함수
     */
    public static Targeter chain(double range, int jumps, double spread) { return of("chain", Map.of("range", range, "jumps", jumps, "spread", spread)); }

    /**
     * 같은 그룹의 구성원을 고릅니다. 자신도 포함됩니다.
     *
     * @param group 그룹 종류의 ID
     * @param range 최대 거리
     * @return 대상을 고르는 함수
     */
    public static Targeter group(String group, double range) { return of("group", Map.of("group", group, "range", range)); }

    /**
     * 안쪽을 비운 고리 안입니다.
     *
     * @param inner 안쪽 반지름
     * @param outer 바깥 반지름
     * @return 대상
     */
    public static Targeter ring(double inner, double outer) { return of("ring", Map.of("inner", inner, "radius", outer)); }

    /**
     * 시전자를 마지막으로 때린 엔티티입니다.
     *
     * @return 대상
     */
    public static Targeter attacker() { return of("attacker", Map.of()); }

    /**
     * {@link Find}로 직접 찾습니다. 시전자가 없으면 아무도 고르지 않습니다.
     *
     * <pre>{@code
     * .target(Targets.find(find -> find.radius(8).enemies().weakest().limit(2)))
     * }</pre>
     *
     * @param setup 시전자를 기준으로 한 검색을 채울 함수
     * @return 대상
     */
    public static Targeter find(UnaryOperator<Find> setup) {
        return context -> context.caster() == null ? List.of() : setup.apply(Find.from(context.caster())).list().stream().map(context::at).toList();
    }
}
