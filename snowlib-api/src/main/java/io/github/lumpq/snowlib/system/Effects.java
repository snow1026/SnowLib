package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.combat.Modifier;
import io.github.lumpq.snowlib.fx.Motion;
import org.bukkit.entity.LivingEntity;

import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * 기본으로 들어 있는 효과를 만드는 함수 모음입니다. 여기에 없는 설정은 {@link #of(String, Map)}로 yml과 똑같이 적을 수 있습니다.
 *
 * <p>모든 효과에는 {@code target}(대상 바꾸기), {@code if}, {@code chance}, {@code delay}, {@code times}, {@code every}(여러 번 실행)를 함께 적을 수 있습니다.
 */
public final class Effects {
    private Effects() {}

    /**
     * 이름과 설정으로 효과를 만듭니다.
     *
     * @param type yml의 {@code type}
     * @param values yml과 같은 이름의 설정
     * @return 효과
     */
    public static Effect of(String type, Map<String, ?> values) { return SnowProvider.get().systems().effect(type, values); }

    /**
     * 피해를 줍니다.
     *
     * @param type 피해 종류의 ID; {@code null}이면 종류 없음
     * @param amount 양; 숫자나 수식
     * @return 효과
     */
    public static Effect damage(String type, String amount) { return of("damage", type == null ? Map.of("amount", amount) : Map.of("element", type, "amount", amount)); }

    /**
     * 체력을 회복시킵니다.
     *
     * @param amount 양; 숫자나 수식
     * @return 효과
     */
    public static Effect heal(String amount) { return of("heal", Map.of("amount", amount)); }

    /**
     * 게이지를 더하거나 뺍니다.
     *
     * @param gauge 게이지 ID
     * @param amount 양; 숫자나 수식
     * @return 효과
     */
    public static Effect gauge(String gauge, String amount) { return of("gauge", Map.of("gauge", gauge, "amount", amount)); }

    /**
     * 상태를 겁니다.
     *
     * @param status 상태 ID 또는 태그
     * @return 효과
     */
    public static Effect status(String status) { return of("status", Map.of("status", status)); }

    /**
     * 상태를 풉니다. 태그를 적으면 그 태그의 상태를 모두 풉니다.
     *
     * @param status 상태 ID 또는 태그
     * @return 효과
     */
    public static Effect cure(String status) { return of("cure", Map.of("status", status)); }

    /**
     * 시전자 반대쪽으로 밀어냅니다. 음수면 끌어당깁니다.
     *
     * @param strength 세기; 숫자나 수식
     * @return 효과
     */
    public static Effect knockback(String strength) { return of("knockback", Map.of("strength", strength)); }

    /**
     * 바라보는 방향으로 날아갑니다.
     *
     * @param strength 세기; 숫자나 수식
     * @return 효과
     */
    public static Effect dash(String strength) { return of("dash", Map.of("strength", strength)); }

    /**
     * 바라보는 방향으로 순간이동합니다. 벽은 통과하지 않습니다.
     *
     * @param distance 거리; 숫자나 수식
     * @return 효과
     */
    public static Effect blink(String distance) { return of("blink", Map.of("distance", distance)); }

    /**
     * 불을 붙입니다.
     *
     * @param duration 초; 숫자나 수식
     * @return 효과
     */
    public static Effect ignite(String duration) { return of("ignite", Map.of("duration", duration)); }

    /**
     * 소리를 냅니다. 바닐라 소리와 리소스팩 소리를 쓸 수 있습니다.
     *
     * @param sound 소리 이름
     * @return 효과
     */
    public static Effect sound(String sound) { return of("sound", Map.of("sound", sound)); }

    /**
     * 다른 기술을 이어서 씁니다. 대가와 대기시간은 무시합니다.
     *
     * @param ability 기술 ID
     * @return 효과
     */
    public static Effect cast(String ability) { return of("cast", Map.of("ability", ability)); }

    /**
     * 트랙 경험치를 줍니다.
     *
     * @param track 트랙 ID
     * @param amount 양; 숫자나 수식
     * @return 효과
     */
    public static Effect xp(String track, String amount) { return of("xp", Map.of("track", track, "amount", amount)); }

    /**
     * 재화를 줍니다.
     *
     * @param currency 재화 ID
     * @param amount 양; 숫자나 수식
     * @return 효과
     */
    public static Effect currency(String currency, String amount) { return of("currency", Map.of("currency", currency, "amount", amount)); }

    /**
     * 정해진 시간과 중첩으로 상태를 겁니다.
     *
     * @param status 상태 ID
     * @param duration 지속 시간
     * @param stacks 더할 중첩
     * @return 효과
     */
    public static Effect status(String status, Duration duration, int stacks) {
        return of("status", Map.of("status", status, "duration", duration.toMillis() / 1000.0, "stacks", stacks));
    }

    /**
     * 포션 효과를 겁니다.
     *
     * @param effect 포션 효과의 이름
     * @param duration 지속 시간
     * @param level 1부터 시작하는 단계
     * @return 효과
     */
    public static Effect potion(String effect, Duration duration, int level) {
        return of("potion", Map.of("effect", effect, "duration", duration.toMillis() / 1000.0, "level", level));
    }

    /**
     * 파티클을 모양대로 뿌립니다.
     *
     * @param particle 파티클 이름
     * @param shape point, ring, disc, sphere, line, cone, helix
     * @param size 크기
     * @param count 개수
     * @return 효과
     */
    public static Effect particle(String particle, String shape, double size, int count) {
        return of("particle", Map.of("particle", particle, "shape", shape, "size", size, "count", count));
    }

    /**
     * 투사체를 쏘고, 맞은 대상마다 효과를 실행합니다. 속도, 궤적, 관통 같은 나머지 설정은 {@link #of}로 정합니다.
     *
     * @param speed 초당 칸 수
     * @param range 최대 거리
     * @param hit 맞았을 때의 효과
     * @return 효과
     */
    public static Effect projectile(double speed, double range, Effect... hit) {
        return of("projectile", Map.of("speed", speed, "range", range, "hit", List.of(hit)));
    }

    /**
     * 바닥에 장판을 만들어 안에 있는 대상마다 효과를 되풀이합니다.
     *
     * @param radius 반지름
     * @param duration 지속 시간
     * @param every 되풀이 간격
     * @param effects 실행할 효과
     * @return 효과
     */
    public static Effect zone(double radius, Duration duration, Duration every, Effect... effects) {
        return of("zone", Map.of("radius", radius, "duration", duration.toMillis() / 1000.0, "every", every.toMillis() / 1000.0, "effects", List.of(effects)));
    }

    /**
     * 액션을 실행합니다. 플레이어는 시전자이고, 시전자가 몹이면 대상입니다.
     *
     * @param lines yml의 {@code run}에 적는 것과 같은 액션
     * @return 효과
     */
    public static Effect actions(String... lines) { return of("actions", Map.of("run", List.of(lines))); }

    /**
     * 효과를 차례로 실행합니다.
     *
     * @param effects 효과
     * @return 이어진 효과
     */
    public static Effect all(Effect... effects) { return context -> Arrays.stream(effects).forEach(effect -> effect.apply(context)); }

    /**
     * 잠시 뒤에 실행합니다.
     *
     * @param time 기다릴 시간
     * @param effects 효과
     * @return 효과
     */
    public static Effect later(Duration time, Effect... effects) {
        Effect all = all(effects);
        return context -> context.later(Math.max(1, time.toMillis() / 50), () -> all.apply(context));
    }

    /**
     * 대상을 바꿔 실행합니다.
     *
     * @param targeter 새 대상
     * @param effects 효과
     * @return 효과
     */
    public static Effect on(Targeter targeter, Effect... effects) {
        Effect all = all(effects);
        return context -> targeter.find(context).forEach(all::apply);
    }

    /**
     * 기본 효과에 yml의 공통 설정을 붙입니다. 예: {@code Effects.with(Map.of("chance", 30, "delay", 1), Effects.heal("5"))}.
     *
     * @param options {@code if}, {@code chance}, {@code delay}, {@code times}, {@code every}, {@code target}
     * @param effects 효과
     * @return 효과
     */
    public static Effect with(Map<String, ?> options, Effect... effects) {
        Map<String, Object> values = new LinkedHashMap<>(options);
        values.put("effects", List.of(effects));
        return of("group", values);
    }

    // ---- 전투와 연출 ----
    /**
     * 종류를 정하지 않은 피해입니다.
     *
     * @param amount 피해
     * @return 효과
     */
    public static Effect damage(double amount) { return damage(null, String.valueOf(amount)); }

    /**
     * 행동을 빼앗습니다.
     *
     * @param control 효과
     * @param time 지속 시간
     * @return 효과
     */
    public static Effect control(Control control, Duration time) {
        return target((context, target) -> Combat.control(target, control, time, context.caster()));
    }

    /**
     * 보호막을 줍니다.
     *
     * @param amount 막을 피해인 수식
     * @param time 지속 시간
     * @return 효과
     */
    public static Effect shield(String amount, Duration time) { return of("shield", Map.of("amount", amount, "duration", time.toMillis() / 1000.0)); }

    /**
     * 전투 수치를 잠시 바꿉니다.
     *
     * @param modifier 바꿀 수치
     * @param percent 더할 퍼센트인 수식
     * @param time 지속 시간
     * @return 효과
     */
    public static Effect modify(Modifier modifier, String percent, Duration time) {
        return of("modify", Map.of("modifier", modifier.name().toLowerCase(java.util.Locale.ROOT), "percent", percent, "duration", time.toMillis() / 1000.0));
    }

    /**
     * 시전자 쪽으로 끌어당깁니다.
     *
     * @param strength 최대 속도
     * @return 효과
     */
    public static Effect pull(double strength) { return of("pull", Map.of("strength", strength)); }

    /**
     * 위로 띄웁니다.
     *
     * @param height 올라갈 높이
     * @return 효과
     */
    public static Effect lift(double height) { return target((context, target) -> Motion.lift(target, height)); }

    /**
     * 시전자가 효과의 위치로 뜁니다. {@link Targets#cursor}와 함께 {@link #on}으로 씁니다.
     *
     * @param height 솟아오를 높이
     * @return 효과
     */
    public static Effect leap(double height) { return of("leap", Map.of("height", height)); }

    /**
     * 앞으로 광선을 쏘아 맞은 적마다 실행합니다.
     *
     * @param particle 파티클 이름
     * @param range 거리
     * @param width 굵기
     * @param hit 맞은 적에게 실행할 효과
     * @return 효과
     */
    public static Effect beam(String particle, double range, double width, Effect... hit) {
        return of("beam", Map.of("particle", particle, "count", 1, "spread-size", 0, "range", range, "width", width, "effects", List.of(hit)));
    }

    /**
     * 효과의 위치에 원 모양으로 예고한 뒤 안의 적에게 실행합니다.
     *
     * @param radius 반지름
     * @param warning 피할 시간
     * @param hit 안에 있는 적에게 실행할 효과
     * @return 효과
     */
    public static Effect telegraph(double radius, Duration warning, Effect... hit) {
        return of("telegraph", Map.of("radius", radius, "warning", warning.toMillis() / 1000.0, "effects", List.of(hit)));
    }

    /**
     * 대상의 화면을 흔듭니다.
     *
     * @param time 흔들 시간
     * @return 효과
     */
    public static Effect shake(Duration time) { return of("shake", Map.of("duration", time.toMillis() / 1000.0)); }

    /**
     * 대상이 있을 때만 실행하는 효과를 람다로 만듭니다.
     *
     * <pre>{@code
     * .onHit(Effects.target((context, target) -> target.setGlowing(true)))
     * }</pre>
     *
     * @param action 상황과 대상을 받을 작업
     * @return 효과
     */
    public static Effect target(BiConsumer<EffectContext, LivingEntity> action) {
        return context -> {
            if (context.target() != null) action.accept(context, context.target());
        };
    }
}
