package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 바닐라의 코어 셰이더와 후처리 효과를 교체합니다.
 *
 * <pre>{@code
 * ShaderPack.builder(plugin, "blue-text")
 *         .constant("BLUE", 0.8)
 *         .file("1.21.6-1.21.8", "core/rendertype_text.fsh", TextureSource.file(plugin, "shaders/old.fsh"))
 *         .file("26.1+", "core/rendertype_text.fsh", TextureSource.file(plugin, "shaders/new.fsh"))
 *         .register();
 * }</pre>
 *
 * <p>셰이더 형식은 버전마다 크게 다르고 자동으로 변환하지 않습니다. 대상 버전에 맞지 않는 파일을 넣으면 클라이언트가
 * 팩 전체의 적용에 실패할 수 있으니, 시험한 버전만 적으세요. 서버가 새 후처리 효과를 켜는 공식 방법은 없으므로
 * 바닐라가 사용하는 효과를 교체하는 방식만 가능합니다.
 *
 * @param plugin 소유 플러그인
 * @param name 플러그인 안에서 고유한 이름
 * @param files 버전별 파일
 * @param constants 파일의 {@code ${이름}}에 넣을 값
 */
@SuppressWarnings("unused")
public record ShaderPack(Plugin plugin, String name, Map<Target, TextureSource> files, Map<String, String> constants) {
    /**
     * 셰이더 파일의 대상입니다.
     *
     * @param versions {@code 1.21.6}, {@code 1.21.6-1.21.8}, {@code 1.21.6+} 중 하나의 형식
     * @param path {@code core/...}, {@code include/...}, {@code post_effect/...} 등 {@code assets/minecraft} 기준 경로
     */
    public record Target(String versions, String path) {}

    /**
     * 셰이더 묶음을 구성하는 builder를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) {
        return new Builder(plugin, name);
    }

    /** 셰이더 묶음 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final Map<Target, TextureSource> files = new LinkedHashMap<>();
        private final Map<String, String> constants = new LinkedHashMap<>();

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * 특정 버전에서 사용할 파일을 추가합니다.
         *
         * @param versions {@code 1.21.6}, {@code 1.21.6-1.21.8}, {@code 1.21.6+} 중 하나의 형식
         * @param path 교체할 셰이더 경로
         * @param source 파일을 읽을 곳
         * @return fluent builder
         */
        public Builder file(String versions, String path, TextureSource source) {
            files.put(new Target(versions, path), source);
            return this;
        }

        /**
         * 파일의 {@code ${이름}}을 바꿀 값을 지정합니다.
         *
         * @param key 영문, 숫자, {@code _}로 된 이름
         * @param value 넣을 값
         * @return fluent builder
         */
        public Builder constant(String key, Object value) {
            constants.put(key, String.valueOf(value));
            return this;
        }

        /**
         * 셰이더를 서버 팩에 등록합니다. 버전이나 경로가 잘못된 파일은 빌드할 때 경고하고 건너뜁니다.
         *
         * @return 등록된 셰이더 묶음
         * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있는 경우
         */
        public ShaderPack register() {
            ShaderPack pack = new ShaderPack(plugin, name, Map.copyOf(files), Map.copyOf(constants));
            SnowProvider.get().pack().register(pack);
            return pack;
        }
    }
}
