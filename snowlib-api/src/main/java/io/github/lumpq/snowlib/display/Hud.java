package io.github.lumpq.snowlib.display;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;

/**
 * 화면에 계속 표시되는 보스바, 액션바, 사이드바입니다. {@code plugins/SnowLibrary/content/huds}의 yml이나 코드로 만듭니다.
 *
 * <pre>{@code
 * Hud.builder(plugin, "status", Hud.Type.SIDEBAR)
 *         .title("<gold>내 정보")
 *         .lines("<gray>체력 <red><health>", "<bar:health:10:■:□>")
 *         .automatic()
 *         .build();
 * }</pre>
 *
 * <p>보스바는 조건에 맞는 것을 모두 표시하고, 액션바와 사이드바는 우선순위가 가장 높은 하나만 표시합니다.
 * 리소스팩의 글리프와 글꼴도 쓸 수 있습니다. Folia는 스코어보드를 지원하지 않아 사이드바가 표시되지 않습니다.
 *
 * <p>체력 바처럼 이미지를 원하는 자리에 그리는 HUD는 {@link io.github.lumpq.snowlib.pack.HudLayout}이나 {@code pack/hud} 폴더로 만들며, 켜고 끄는 방법은 같습니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record Hud(String id) {
    /** 표시할 위치입니다. */
    public enum Type {
        /** 화면 위쪽의 막대 */
        BOSSBAR,
        /** 핫바 위의 한 줄 */
        ACTIONBAR,
        /** 화면 오른쪽의 여러 줄 */
        SIDEBAR
    }

    /**
     * ID로 HUD를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 HUD
     */
    public static Hud fromId(String id) { return new Hud(SnowProvider.get().content().resolve("huds", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("huds", id); }

    /**
     * 등록된 모든 HUD를 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<Hud> all() { return SnowProvider.get().content().huds(); }

    /**
     * 코드로 HUD를 정의하는 builder를 만듭니다.
     *
     * @param plugin HUD를 소유할 플러그인; 비활성화되면 화면에서 사라짐
     * @param name 플러그인 안에서 고유한 이름
     * @param type 표시할 위치
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name, Type type) { return new Builder(plugin, name, type); }

    /**
     * 플레이어에게 표시합니다. 월드와 권한 조건은 그대로 적용됩니다. 나갔다가 다시 접속하면 원래 설정으로 돌아갑니다.
     *
     * @param player 대상
     */
    public void show(Player player) { SnowProvider.get().content().showHud(this, player, true); }

    /**
     * 플레이어에게 표시하지 않습니다.
     *
     * @param player 대상
     */
    public void hide(Player player) { SnowProvider.get().content().showHud(this, player, false); }

    /**
     * HUD 정의입니다. 보통 {@link #builder(Plugin, String, Type)}를 사용하세요.
     *
     * @param type 표시할 위치
     * @param title 사이드바의 제목이나 보스바의 글, 액션바의 글(MiniMessage)
     * @param lines 사이드바의 줄; 최대 15줄
     * @param progress 보스바가 찬 정도. {@code 0.5}, {@code 50%}, {@code <health>/<max_health>} 형식
     * @param color 보스바의 색
     * @param style 보스바의 눈금
     * @param refresh 다시 계산할 간격(틱)
     * @param automatic 접속한 모든 플레이어에게 표시할지 여부
     * @param permission 표시에 필요한 권한; 없으면 {@code null}
     * @param worlds 표시할 월드 이름; 비어 있으면 모든 월드
     * @param priority 클수록 우선
     */
    public record Definition(Type type, String title, List<String> lines, String progress, BarColor color, BarStyle style, int refresh, boolean automatic,
                             String permission, List<String> worlds, int priority) {
        /**
         * 내용을 검사합니다.
         *
         * @throws IllegalArgumentException 줄이 너무 많거나 간격이 1보다 작은 경우
         */
        public Definition {
            lines = List.copyOf(lines);
            worlds = List.copyOf(worlds);
            if (lines.size() > 15) throw new IllegalArgumentException("사이드바는 15줄까지 표시할 수 있습니다: " + lines.size());
            if (refresh < 1) throw new IllegalArgumentException("refresh는 1틱 이상이어야 합니다: " + refresh);
        }
    }

    /** HUD builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final Type type;
        private String title = "";
        private List<String> lines = List.of();
        private String progress = "1";
        private BarColor color = BarColor.WHITE;
        private BarStyle style = BarStyle.SOLID;
        private int refresh = 20;
        private boolean automatic;
        private String permission;
        private List<String> worlds = List.of();
        private int priority;

        private Builder(Plugin plugin, String name, Type type) {
            this.plugin = plugin;
            this.name = name;
            this.type = type;
        }

        /**
         * 사이드바의 제목이나 보스바와 액션바의 글을 지정합니다.
         *
         * @param mini MiniMessage
         * @return fluent builder
         */
        public Builder title(String mini) {
            title = mini;
            return this;
        }

        /**
         * 사이드바의 줄을 지정합니다.
         *
         * @param value 위에서부터 한 줄씩; 최대 15줄
         * @return fluent builder
         */
        public Builder lines(String... value) {
            lines = List.of(value);
            return this;
        }

        /**
         * 보스바가 찬 정도를 지정합니다.
         *
         * @param value {@code 0.5}, {@code 50%}, {@code <health>/<max_health>} 형식; 치환자 사용 가능
         * @return fluent builder
         */
        public Builder progress(String value) {
            progress = value;
            return this;
        }

        /**
         * 보스바의 색과 눈금을 지정합니다.
         *
         * @param color 색
         * @param style 눈금
         * @return fluent builder
         */
        public Builder bar(BarColor color, BarStyle style) {
            this.color = color;
            this.style = style;
            return this;
        }

        /**
         * 다시 계산할 간격을 지정합니다. 기본값은 1초입니다.
         *
         * @param interval 간격
         * @return fluent builder
         */
        public Builder refresh(Duration interval) {
            refresh = (int) Math.max(1, interval.toMillis() / 50);
            return this;
        }

        /**
         * 접속한 모든 플레이어에게 표시합니다. 지정하지 않으면 {@link Hud#show(Player)}를 호출한 플레이어에게만 표시됩니다.
         *
         * @return fluent builder
         */
        public Builder automatic() {
            automatic = true;
            return this;
        }

        /**
         * 표시에 필요한 권한을 지정합니다.
         *
         * @param value 권한 노드
         * @return fluent builder
         */
        public Builder permission(String value) {
            permission = value;
            return this;
        }

        /**
         * 표시할 월드를 지정합니다.
         *
         * @param names 월드 이름
         * @return fluent builder
         */
        public Builder worlds(String... names) {
            worlds = List.of(names);
            return this;
        }

        /**
         * 액션바와 사이드바가 겹칠 때의 우선순위를 지정합니다.
         *
         * @param value 클수록 우선
         * @return fluent builder
         */
        public Builder priority(int value) {
            priority = value;
            return this;
        }

        /**
         * HUD를 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 HUD
         * @throws IllegalArgumentException 줄이 너무 많거나 이름에 사용할 수 없는 문자가 있는 경우
         */
        public Hud build() {
            return SnowProvider.get().content().registerHud(plugin, name,
                    new Definition(type, title, lines, progress, color, style, refresh, automatic, permission, worlds, priority));
        }
    }
}
