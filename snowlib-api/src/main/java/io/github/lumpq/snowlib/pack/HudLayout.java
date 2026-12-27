package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.display.Hud;
import org.bukkit.plugin.Plugin;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 리소스팩의 이미지로 체력 바, 게이지, 버프 목록 등을 화면의 원하는 자리에 그리는 HUD를 등록합니다.
 *
 * <p>{@code plugins/SnowLibrary/pack/hud}의 yml과 설정 이름이 같습니다. yml 파일을 그대로 등록하거나 코드로 만들 수 있습니다.
 *
 * <pre>{@code
 * HudLayout.register(this, "status", TextureSource.resource(this, "hud/status.yml"));
 *
 * HudLayout.builder(this, "mana")
 *         .images(TextureSource.resource(this, "hud/mana")) // 이미지가 든 폴더
 *         .element("bar", Map.of("type", "bar", "x", 10, "y", -60, "full", "full", "empty", "empty", "value", "gauge mana"))
 *         .set("elements.text.text", "<gauge:mana>")
 *         .set("elements.text.x", 50)
 *         .set("elements.text.y", -60)
 *         .register();
 * }</pre>
 *
 * <p>등록한 HUD는 {@link Hud}로 켜고 끕니다. 팩에 들어가므로 플러그인이 켜질 때 등록하세요. 나중에 등록하면 {@link SnowPack#build()}를 호출해야 보입니다.
 */
@SuppressWarnings("unused")
public final class HudLayout {
    private HudLayout() {}

    /**
     * yml 파일로 HUD를 등록합니다. 이미지는 yml과 이름이 같은 폴더나 yml이 있는 폴더에서 찾습니다.
     *
     * <p>{@code effects} 폴더의 이미지는 자동으로 찾지 못하므로 효과 목록 요소의 {@code images}에 적으세요. 폴더 전체를 쓰려면
     * {@link PluginPack.Builder#components(String)}가 편합니다.
     *
     * @param plugin HUD를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param source HUD yml
     * @return 등록된 HUD
     * @throws IllegalArgumentException yml이 아니거나 이름에 사용할 수 없는 문자가 있는 경우
     */
    public static Hud register(Plugin plugin, String name, TextureSource source) { return SnowProvider.get().pack().registerHud(plugin, name, source, null); }

    /**
     * 코드로 HUD를 구성하는 builder를 만듭니다.
     *
     * @param plugin HUD를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** HUD builder입니다. 설정 이름은 {@code pack/hud}의 yml과 같습니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final Map<String, Object> settings = new LinkedHashMap<>();
        private TextureSource images = TextureSource.of("hud", path -> null);

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * 이미지를 찾을 폴더를 지정합니다.
         *
         * @param folder {@code TextureSource.resource(plugin, "hud/mana")}처럼 폴더를 가리키는 source
         * @return fluent builder
         */
        public Builder images(TextureSource folder) {
            images = folder;
            return this;
        }

        /**
         * yml과 같은 이름의 설정을 넣습니다. {@code .}으로 하위 항목을 가리킵니다.
         *
         * @param path {@code anchor}, {@code elements.hp.x} 등
         * @param value 숫자, 글, 참과 거짓, 목록, 맵
         * @return fluent builder
         */
        @SuppressWarnings("unchecked")
        public Builder set(String path, Object value) {
            Map<String, Object> target = settings;
            String[] part = path.split("\\.");
            for (int i = 0; i < part.length - 1; i++) {
                Object child = target.get(part[i]);
                Map<String, Object> next = child instanceof Map<?, ?> map ? new LinkedHashMap<>((Map<String, Object>) map) : new LinkedHashMap<>();
                target.put(part[i], next);
                target = next;
            }
            target.put(part[part.length - 1], value);
            return this;
        }

        /**
         * 화면 요소를 추가합니다. 먼저 추가한 것이 아래에 그려집니다.
         *
         * @param name 요소의 이름
         * @param values {@code type}, {@code x}, {@code y}, {@code value} 등
         * @return fluent builder
         */
        public Builder element(String name, Map<String, ?> values) { return set("elements." + name, values); }

        /**
         * 가릴 바닐라 화면 요소를 지정합니다. 효과 아이콘을 뺀 나머지는 팩을 쓰는 모든 플레이어에게서 사라집니다.
         *
         * @param names {@code health}, {@code food}, {@code armor}, {@code air}, {@code experience}, {@code hotbar}, {@code effects} 등
         * @return fluent builder
         */
        public Builder hide(String... names) { return set("hide", List.of(names)); }

        /**
         * 접속한 모두에게 표시할지 지정합니다. 기본값은 {@code true}입니다.
         *
         * @param value {@code false}면 {@link Hud#show}를 호출한 플레이어에게만 표시
         * @return fluent builder
         */
        public Builder automatic(boolean value) { return set("auto", value); }

        /**
         * HUD를 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 HUD
         * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있는 경우
         */
        public Hud register() { return SnowProvider.get().pack().registerHud(plugin, name, images, settings); }
    }
}
