package io.github.lumpq.snowlib.display;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * 월드에 떠 있는 글입니다. {@code plugins/SnowLibrary/content/holograms}의 yml, {@code /snowlib hologram}, 코드로 만듭니다.
 *
 * <pre>{@code
 * Hologram.builder(plugin, "welcome", location)
 *         .lines("<gold>환영합니다, <player>님", "<gray>접속 <online>명")
 *         .perPlayer()
 *         .refresh(Duration.ofSeconds(1))
 *         .build();
 * }</pre>
 *
 * <p>Text Display로 표시하며 월드에 저장하지 않습니다. 청크가 로드될 때 다시 나타나고, 등록한 플러그인이 비활성화되면 사라집니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record Hologram(String id) {
    /**
     * ID로 홀로그램을 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 홀로그램
     */
    public static Hologram fromId(String id) { return new Hologram(SnowProvider.get().content().resolve("holograms", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("holograms", id); }

    /**
     * 등록된 모든 홀로그램을 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<Hologram> all() { return SnowProvider.get().content().holograms(); }

    /**
     * 코드로 홀로그램을 만드는 builder를 만듭니다.
     *
     * @param plugin 홀로그램을 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param location 글의 아래쪽 가운데 위치
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name, Location location) { return new Builder(plugin, name, location); }

    /**
     * 글을 바꿉니다. 위치와 모양은 유지됩니다. yml로 만든 홀로그램은 설정을 다시 읽으면 원래 글로 돌아갑니다.
     *
     * @param lines 새 글(MiniMessage)
     * @return 바꿨으면 {@code true}; 등록되지 않았으면 {@code false}
     */
    public boolean lines(String... lines) { return SnowProvider.get().content().updateHologram(this, List.of(lines)); }

    /**
     * 옮깁니다. yml로 만든 홀로그램은 설정을 다시 읽으면 원래 자리로 돌아갑니다.
     *
     * @param to 새 위치
     * @return 옮겼으면 {@code true}; 등록되지 않았으면 {@code false}
     */
    public boolean move(Location to) { return SnowProvider.get().content().moveHologram(this, to); }

    /**
     * 홀로그램을 없앱니다.
     *
     * @return 없앴으면 {@code true}; 등록되지 않았으면 {@code false}
     */
    public boolean remove() { return SnowProvider.get().content().removeHologram(this); }

    /**
     * 홀로그램 정의입니다. 보통 {@link #builder(Plugin, String, Location)}를 사용하세요.
     *
     * @param world 월드 이름; 나중에 로드되는 월드도 가능
     * @param x x 좌표
     * @param y y 좌표
     * @param z z 좌표
     * @param yaw {@code FIXED}일 때 바라볼 방향
     * @param pitch {@code FIXED}일 때 기울기
     * @param lines 줄마다 하나씩 적은 글(MiniMessage)
     * @param perPlayer 플레이어마다 치환자를 따로 계산할지 여부
     * @param refresh 글을 다시 계산할 간격(틱); 0이면 다시 계산하지 않음
     * @param billboard 플레이어를 바라보는 방식
     * @param scale 크기 배율
     * @param background 배경색; {@code null}이면 기본 배경
     * @param shadow 글자 그림자
     * @param seeThrough 벽 너머로 보일지 여부
     * @param lineWidth 줄을 바꿀 폭(픽셀)
     * @param range 보이는 거리(블록)
     * @param permission 볼 수 있는 권한; 없으면 {@code null}
     */
    public record Definition(String world, double x, double y, double z, float yaw, float pitch, List<String> lines, boolean perPlayer, int refresh,
                             Display.Billboard billboard, float scale, Color background, boolean shadow, boolean seeThrough, int lineWidth,
                             double range, String permission) {
        /**
         * 내용을 검사합니다.
         *
         * @throws IllegalArgumentException 크기, 거리, 간격이 범위를 벗어난 경우
         */
        public Definition {
            lines = List.copyOf(lines);
            if (!(scale > 0 && scale <= 32)) throw new IllegalArgumentException("scale은 0보다 크고 32 이하여야 합니다: " + scale);
            if (!(range > 0 && range <= 512)) throw new IllegalArgumentException("range는 0보다 크고 512 이하여야 합니다: " + range);
            if (refresh < 0 || lineWidth < 1) throw new IllegalArgumentException("refresh와 line-width는 음수일 수 없습니다.");
        }

        /**
         * 위치만 바꾼 정의를 만듭니다.
         *
         * @param to 새 위치
         * @return 새 정의
         */
        public Definition at(Location to) {
            return new Definition(java.util.Objects.requireNonNull(to.getWorld()).getName(), to.getX(), to.getY(), to.getZ(), to.getYaw(), to.getPitch(), lines, perPlayer, refresh, billboard, scale, background, shadow,
                    seeThrough, lineWidth, range, permission);
        }

        /**
         * 글만 바꾼 정의를 만듭니다.
         *
         * @param value 새 글
         * @return 새 정의
         */
        public Definition withLines(List<String> value) {
            return new Definition(world, x, y, z, yaw, pitch, value, perPlayer, refresh, billboard, scale, background, shadow, seeThrough, lineWidth, range, permission);
        }
    }

    /** 홀로그램 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final Location location;
        private List<String> lines = List.of();
        private boolean perPlayer;
        private int refresh;
        private Display.Billboard billboard = Display.Billboard.CENTER;
        private float scale = 1;
        private Color background;
        private boolean shadow;
        private boolean seeThrough;
        private int lineWidth = 200;
        private double range = 48;
        private String permission;

        private Builder(Plugin plugin, String name, Location location) {
            this.plugin = plugin;
            this.name = name;
            this.location = location.clone();
            Objects.requireNonNull(location.getWorld(), "월드가 있는 위치가 필요합니다.");
        }

        /**
         * 글을 지정합니다.
         *
         * @param value 줄마다 하나씩 적은 글(MiniMessage)
         * @return fluent builder
         */
        public Builder lines(String... value) {
            lines = List.of(value);
            return this;
        }

        /**
         * 치환자를 보는 플레이어마다 따로 계산합니다. 근처의 플레이어마다 엔티티가 하나씩 생깁니다.
         *
         * @return fluent builder
         */
        public Builder perPlayer() {
            perPlayer = true;
            return this;
        }

        /**
         * 글을 주기적으로 다시 계산합니다.
         *
         * @param interval 간격
         * @return fluent builder
         */
        public Builder refresh(Duration interval) {
            refresh = (int) Math.max(1, interval.toMillis() / 50);
            return this;
        }

        /**
         * 플레이어를 바라보는 방식을 지정합니다. 기본값은 항상 정면을 보는 {@code CENTER}입니다.
         *
         * @param value 방식
         * @return fluent builder
         */
        public Builder billboard(Display.Billboard value) {
            billboard = value;
            return this;
        }

        /**
         * 크기 배율을 지정합니다.
         *
         * @param value 배율
         * @return fluent builder
         */
        public Builder scale(double value) {
            scale = (float) value;
            return this;
        }

        /**
         * 배경색을 지정합니다.
         *
         * @param value 투명도를 포함한 색; 완전히 투명하게 하려면 {@code Color.fromARGB(0)}
         * @return fluent builder
         */
        public Builder background(Color value) {
            background = value;
            return this;
        }

        /**
         * 글자에 그림자를 넣습니다.
         *
         * @return fluent builder
         */
        public Builder shadow() {
            shadow = true;
            return this;
        }

        /**
         * 벽 너머로도 보이게 합니다.
         *
         * @return fluent builder
         */
        public Builder seeThrough() {
            seeThrough = true;
            return this;
        }

        /**
         * 줄을 자동으로 바꿀 폭을 지정합니다.
         *
         * @param pixels 폭(픽셀)
         * @return fluent builder
         */
        public Builder lineWidth(int pixels) {
            lineWidth = pixels;
            return this;
        }

        /**
         * 보이는 거리를 지정합니다.
         *
         * @param blocks 거리(블록)
         * @return fluent builder
         */
        public Builder range(double blocks) {
            range = blocks;
            return this;
        }

        /**
         * 권한이 있는 플레이어에게만 보이게 합니다. 플레이어마다 따로 표시하는 방식으로 바뀝니다.
         *
         * @param value 권한 노드
         * @return fluent builder
         */
        public Builder permission(String value) {
            permission = value;
            return this;
        }

        /**
         * 홀로그램을 등록하고 표시합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 홀로그램
         * @throws IllegalArgumentException 설정이 범위를 벗어나거나 이름에 사용할 수 없는 문자가 있는 경우
         */
        public Hologram build() {
            return SnowProvider.get().content().registerHologram(plugin, name, new Definition(Objects.requireNonNull(location.getWorld()).getName(),
                    location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch(), lines, perPlayer, refresh, billboard,
                    scale, background, shadow, seeThrough, lineWidth, range, permission));
        }
    }
}
