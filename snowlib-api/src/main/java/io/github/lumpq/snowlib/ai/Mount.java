package io.github.lumpq.snowlib.ai;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * 어떤 생물이든 이동 키로 몰 수 있는 탈것으로 만듭니다. 안장이나 바닐라의 조종 방식이 필요 없습니다.
 *
 * <pre>{@code
 * Mount.of(plugin, phantom).speed(0.9).fly().onJump(player -> dash(phantom)).ride(player);
 * Mount.of(plugin, bear).speed(0.35).jump(1.2).sprint(1.6).ride(player);
 * }</pre>
 *
 * <p>타는 동안 몹의 생각({@link MobBrain}과 바닐라)은 멈추고, 내리면 돌아옵니다. 내리는 키는 웅크리기입니다.
 */
@SuppressWarnings("unused")
public final class Mount {
    /**
     * 모는 방법입니다.
     *
     * @param speed 한 틱에 움직이는 블록 수
     * @param sprint 달리기 키를 누를 때 곱할 빠르기
     * @param jump 점프의 세기; 1이 플레이어의 점프, 0이면 뛰지 않음
     * @param fly 날 수 있는지 여부
     * @param swim 물속에서 자유롭게 움직이는지 여부
     * @param step 뛰지 않고 오를 수 있는 높이
     * @param onJump 점프 키를 누를 때마다 할 일; 없으면 {@code null}
     * @param onTick 타고 있는 동안 틱마다 할 일; 없으면 {@code null}
     * @param onEnd 내렸을 때 할 일; 없으면 {@code null}
     */
    public record Settings(double speed, double sprint, double jump, boolean fly, boolean swim, double step, Consumer<Player> onJump, BiConsumer<Player, RiderInput> onTick, Consumer<Player> onEnd) {}

    private final Plugin plugin;
    private final LivingEntity entity;
    private double speed = 0.3;
    private double sprint = 1.4;
    private double jump = 1;
    private boolean fly;
    private boolean swim;
    private double step = 1.1;
    private Consumer<Player> onJump;
    private BiConsumer<Player, RiderInput> onTick;
    private Consumer<Player> onEnd;

    private Mount(Plugin plugin, LivingEntity entity) {
        this.plugin = plugin;
        this.entity = entity;
    }

    /**
     * 탈것을 정하기 시작합니다.
     *
     * @param plugin 소유 플러그인
     * @param entity 탈 생물
     * @return 탈것
     */
    public static Mount of(Plugin plugin, LivingEntity entity) { return new Mount(plugin, entity); }

    /**
     * 이 방법으로 몰리고 있는지 확인합니다.
     *
     * @param entity 생물
     * @return 누가 타고 몰고 있으면 {@code true}
     */
    public static boolean ridden(LivingEntity entity) { return SnowProvider.get().brains().ridden(entity); }

    /**
     * 빠르기를 정합니다.
     *
     * @param blocksPerTick 한 틱에 움직이는 블록 수; 기본값 0.3. 걷는 플레이어가 0.22, 좋은 말이 0.7쯤
     * @return 이 탈것
     */
    public Mount speed(double blocksPerTick) {
        speed = blocksPerTick;
        return this;
    }

    /**
     * 달리기 키를 누를 때의 빠르기를 정합니다.
     *
     * @param multiplier 곱할 값; 1이면 달리지 않음
     * @return 이 탈것
     */
    public Mount sprint(double multiplier) {
        sprint = multiplier;
        return this;
    }

    /**
     * 점프의 세기를 정합니다.
     *
     * @param strength 1이면 플레이어와 같은 1.25칸, 0이면 뛰지 않음
     * @return 이 탈것
     */
    public Mount jump(double strength) {
        jump = strength;
        return this;
    }

    /**
     * 날게 합니다. 앞으로 가면 보는 방향으로 날고, 점프 키로 올라갑니다.
     *
     * @return 이 탈것
     */
    public Mount fly() {
        fly = true;
        return this;
    }

    /**
     * 물속을 자유롭게 헤엄치게 합니다. 정하지 않으면 물 위에 떠서 움직입니다.
     *
     * @return 이 탈것
     */
    public Mount swim() {
        swim = true;
        return this;
    }

    /**
     * 뛰지 않고 오를 수 있는 높이를 정합니다.
     *
     * @param blocks 높이; 기본값 1.1
     * @return 이 탈것
     */
    public Mount step(double blocks) {
        step = blocks;
        return this;
    }

    /**
     * 점프 키를 누를 때마다 할 일을 정합니다. 돌진 같은 기술에 씁니다.
     *
     * @param action 탄 플레이어를 받아 할 일
     * @return 이 탈것
     */
    public Mount onJump(Consumer<Player> action) {
        onJump = action;
        return this;
    }

    /**
     * 타고 있는 동안 틱마다 할 일을 정합니다.
     *
     * @param action 플레이어와 누르고 있는 키를 받아 할 일
     * @return 이 탈것
     */
    public Mount onTick(BiConsumer<Player, RiderInput> action) {
        onTick = action;
        return this;
    }

    /**
     * 내렸을 때 할 일을 정합니다. 탈것이 죽거나 플레이어가 나갔을 때도 실행합니다.
     *
     * @param action 할 일
     * @return 이 탈것
     */
    public Mount onEnd(Consumer<Player> action) {
        onEnd = action;
        return this;
    }

    /**
     * 플레이어를 태우고 몰게 합니다. 생물을 소유한 스레드에서 부르세요.
     *
     * @param player 탈 플레이어
     * @return 탔으면 {@code true}; 이미 누가 타고 있거나 다른 플러그인이 막았으면 {@code false}
     */
    public boolean ride(Player player) { return SnowProvider.get().brains().ride(plugin, entity, player, new Settings(speed, sprint, jump, fly, swim, step, onJump, onTick, onEnd)); }
}
