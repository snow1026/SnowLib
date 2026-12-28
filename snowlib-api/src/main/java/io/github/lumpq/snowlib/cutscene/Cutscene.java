package io.github.lumpq.snowlib.cutscene;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * 플레이어의 시점을 정해진 경로로 움직이는 장면입니다. {@code plugins/SnowLibrary/content/cutscenes}의 yml,
 * {@code /snowlib cutscene point}, 코드로 만듭니다.
 *
 * <pre>{@code
 * Cutscene intro = Cutscene.builder(plugin, "intro")
 *         .point(Duration.ZERO, start)
 *         .point(Duration.ofSeconds(5), end)
 *         .at(Duration.ofSeconds(2), player -> MobTexture.play(boss, "roar"))
 *         .build();
 * intro.play(player).thenAccept(finished -> ...);
 * }</pre>
 *
 * <p>재생하는 동안 플레이어는 관전 모드가 되고, 끝나면 원래 자리와 게임 모드로 돌아갑니다. 도중에 나가거나 서버가 꺼져도 다시 접속할 때
 * 되돌립니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record Cutscene(String id) {
    /**
     * ID로 장면을 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 장면
     */
    public static Cutscene fromId(String id) { return new Cutscene(SnowProvider.get().content().resolve("cutscenes", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("cutscenes", id); }

    /**
     * 등록된 모든 장면을 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<Cutscene> all() { return SnowProvider.get().content().cutscenes(); }

    /**
     * 재생 중인 장면을 멈추고 플레이어를 원래대로 되돌립니다.
     *
     * @param player 대상
     * @return 멈췄으면 {@code true}; 재생 중이 아니면 {@code false}
     */
    public static boolean stop(Player player) { return SnowProvider.get().content().stopCutscene(player); }

    /**
     * 코드로 장면을 정의하는 builder를 만듭니다.
     *
     * @param plugin 장면을 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /**
     * 장면을 재생합니다. 이미 다른 장면을 보고 있으면 그 장면을 멈춥니다.
     *
     * @param player 볼 플레이어
     * @return 끝까지 봤으면 {@code true}, 건너뛰거나 나갔으면 {@code false}로 완료되는 결과. 등록되지 않았거나 월드가 없으면 예외로 완료됨
     */
    public CompletableFuture<Boolean> play(Player player) { return SnowProvider.get().content().playCutscene(this, player); }

    /**
     * 시점이 지나갈 위치입니다.
     *
     * @param tick 시작부터의 시간(틱)
     * @param x x 좌표
     * @param y 눈높이의 y 좌표
     * @param z z 좌표
     * @param yaw 좌우 방향
     * @param pitch 위아래 방향
     */
    public record Point(int tick, double x, double y, double z, float yaw, float pitch) {}

    /**
     * 정해진 시간에 할 일입니다.
     *
     * @param tick 시작부터의 시간(틱)
     * @param actions 실행할 액션
     * @param handler 실행할 코드; 없으면 {@code null}
     */
    public record Cue(int tick, List<String> actions, Consumer<Player> handler) {}

    /**
     * 장면 정의입니다. 보통 {@link #builder(Plugin, String)}를 사용하세요.
     *
     * @param world 월드 이름
     * @param points 시간순으로 정렬된 위치
     * @param cues 시간순으로 정렬된 할 일
     * @param smooth 부드러운 곡선으로 움직일지 여부; {@code false}면 직선
     * @param skippable 웅크려서 건너뛸 수 있는지 여부
     * @param returns 끝나면 원래 자리로 돌아갈지 여부; {@code false}면 마지막 위치에 남음
     */
    public record Definition(String world, List<Point> points, List<Cue> cues, boolean smooth, boolean skippable, boolean returns) {
        /**
         * 시간순으로 정렬하고 검사합니다.
         *
         * @throws IllegalArgumentException 위치가 없거나 같은 시간에 두 위치가 있는 경우
         */
        public Definition {
            points = points.stream().sorted(Comparator.comparingInt(Point::tick)).toList();
            cues = cues.stream().sorted(Comparator.comparingInt(Cue::tick)).toList();
            if (points.isEmpty()) throw new IllegalArgumentException("시점이 지나갈 위치를 하나 이상 지정하세요.");
            for (int i = 1; i < points.size(); i++) {
                if (points.get(i).tick() == points.get(i - 1).tick()) throw new IllegalArgumentException("같은 시간에 두 위치가 있습니다: " + points.get(i).tick() / 20.0 + "초");
            }
        }

        /**
         * 장면의 길이를 반환합니다.
         *
         * @return 마지막 위치나 할 일의 시간(틱)
         */
        public int length() { return Math.max(points.getLast().tick(), cues.isEmpty() ? 0 : cues.getLast().tick()); }
    }

    /** 장면 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final List<Point> points = new ArrayList<>();
        private final List<Cue> cues = new ArrayList<>();
        private String world;
        private boolean smooth = true;
        private boolean skippable = true;
        private boolean returns = true;

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * 시점이 지나갈 위치를 추가합니다.
         *
         * @param time 시작부터의 시간
         * @param eye 눈의 위치와 방향
         * @return fluent builder
         * @throws IllegalArgumentException 앞의 위치와 월드가 다른 경우
         */
        public Builder point(Duration time, Location eye) {
            String next = Objects.requireNonNull(eye.getWorld(), "월드가 있는 위치가 필요합니다.").getName();
            if (world != null && !world.equals(next)) throw new IllegalArgumentException("한 장면은 한 월드 안에서만 움직일 수 있습니다.");
            world = next;
            points.add(new Point(ticks(time), eye.getX(), eye.getY(), eye.getZ(), eye.getYaw(), eye.getPitch()));
            return this;
        }

        /**
         * 정해진 시간에 코드를 실행합니다. 보는 플레이어를 소유한 스레드에서 실행됩니다.
         *
         * @param time 시작부터의 시간
         * @param handler 실행할 코드
         * @return fluent builder
         */
        public Builder at(Duration time, Consumer<Player> handler) {
            cues.add(new Cue(ticks(time), List.of(), handler));
            return this;
        }

        /**
         * 정해진 시간에 액션을 실행합니다.
         *
         * @param time 시작부터의 시간
         * @param actions 실행할 액션
         * @return fluent builder
         */
        public Builder at(Duration time, String... actions) {
            cues.add(new Cue(ticks(time), List.of(actions), null));
            return this;
        }

        /**
         * 곡선 대신 직선으로 움직입니다.
         *
         * @return fluent builder
         */
        public Builder linear() {
            smooth = false;
            return this;
        }

        /**
         * 웅크려서 건너뛸 수 없게 합니다.
         *
         * @return fluent builder
         */
        public Builder unskippable() {
            skippable = false;
            return this;
        }

        /**
         * 끝난 뒤 원래 자리로 돌아가지 않고 마지막 위치에 남습니다.
         *
         * @return fluent builder
         */
        public Builder stay() {
            returns = false;
            return this;
        }

        /**
         * 장면을 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 장면
         * @throws IllegalArgumentException 위치가 없거나 이름에 사용할 수 없는 문자가 있는 경우
         */
        public Cutscene build() {
            return SnowProvider.get().content().registerCutscene(plugin, name, new Definition(world, points, cues, smooth, skippable, returns));
        }

        private static int ticks(Duration time) { return (int) Math.max(0, time.toMillis() / 50); }
    }
}
