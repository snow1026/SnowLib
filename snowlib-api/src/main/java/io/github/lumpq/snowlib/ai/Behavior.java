package io.github.lumpq.snowlib.ai;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 몹이 할 수 있는 행동 하나입니다. {@link MobBrain.Builder#behavior(Behavior)}로 더하면 기본 행동과 함께 우선순위대로 고릅니다.
 *
 * <p>기본 행동의 우선순위는 도망({@code flee}) 100, 돌아가기({@code return}) 80, 추격({@code chase}) 60, 수색({@code search}) 40,
 * 따라가기({@code follow}) 30, 순찰({@code patrol}) 10입니다. 매번 {@link #wants(Mind)}가 참인 것 중 가장 높은 하나만 실행합니다.
 *
 * <pre>{@code
 * Behavior.of("sleep", 20, mind -> mind.mob().getWorld().getTime() > 13000, mind -> mind.walk(bed, 0.8));
 * }</pre>
 */
public interface Behavior {
    /**
     * 상태 이름입니다. {@link Mind#state()}와 {@link MobStateEvent}에 쓰입니다.
     *
     * @return 이름
     */
    String name();

    /**
     * 우선순위입니다.
     *
     * @return 클수록 먼저 고름
     */
    int priority();

    /**
     * 지금 이 행동을 하고 싶은지 확인합니다. 자주 부르므로 가벼워야 합니다.
     *
     * @param mind 몹의 생각
     * @return 하고 싶으면 {@code true}
     */
    boolean wants(Mind mind);

    /**
     * 이 행동을 하는 동안 4틱마다 실행합니다.
     *
     * @param mind 몹의 생각
     */
    void tick(Mind mind);

    /**
     * 이 행동을 시작할 때 한 번 실행합니다.
     *
     * @param mind 몹의 생각
     */
    default void start(Mind mind) {}

    /**
     * 다른 행동으로 바뀔 때 한 번 실행합니다.
     *
     * @param mind 몹의 생각
     */
    default void stop(Mind mind) {}

    /**
     * 간단한 행동을 만듭니다.
     *
     * @param name 상태 이름
     * @param priority 우선순위
     * @param wants 하고 싶은 때
     * @param tick 하는 동안 4틱마다 할 일
     * @return 행동
     */
    static Behavior of(String name, int priority, Predicate<Mind> wants, Consumer<Mind> tick) {
        return new Behavior() {
            @Override public String name() { return name; }

            @Override public int priority() { return priority; }

            @Override public boolean wants(Mind mind) { return wants.test(mind); }

            @Override public void tick(Mind mind) { tick.accept(mind); }
        };
    }
}
