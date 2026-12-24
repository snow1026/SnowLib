package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

import java.nio.file.Path;

/**
 * 플러그인이 자기 data folder에 두고 관리하는 리소스팩입니다. 플러그인마다 하나씩 등록할 수 있습니다.
 *
 * <pre>{@code
 * PluginPack.builder(this)
 *         .components("pack")          // pack/items, pack/gui 등을 SnowLibrary와 같은 규칙으로 변환
 *         .assets("combat.zip")        // 이미 완성된 팩
 *         .output("build/pack.zip")    // 이 플러그인의 내용만 담은 팩도 따로 저장
 *         .register();
 * }</pre>
 *
 * <p>서버 팩과 합칠 때의 이름은 {@code plugin:플러그인이름}이며, 우선순위는 서버 관리자가 {@code config.yml}에서 정합니다.
 * 텍스처 하나만 추가하려면 {@link ItemTexture}와 {@link GuiTexture}로 충분합니다.
 *
 * @param plugin 소유 플러그인
 * @param components 변환할 원본 폴더; 없으면 {@code null}
 * @param assets 완성된 팩의 zip 또는 폴더; 없으면 {@code null}
 * @param output 이 플러그인의 내용만 담아 저장할 zip; 따로 만들지 않으면 {@code null}
 * @param mergeIntoServer 서버 팩에 합칠지 여부
 */
@SuppressWarnings("unused")
public record PluginPack(Plugin plugin, Path components, Path assets, Path output, boolean mergeIntoServer) {
    /**
     * 플러그인 팩을 구성하는 builder를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin) {
        return new Builder(plugin);
    }

    /** 플러그인 팩 builder입니다. 모든 경로는 플러그인 data folder 기준입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private Path components;
        private Path assets;
        private Path output;
        private boolean merge = true;

        private Builder(Plugin plugin) {
            this.plugin = plugin;
        }

        /**
         * {@code items}, {@code gui}, {@code sounds}, {@code raw}처럼 SnowLibrary의 {@code pack}과 같은 구조의 폴더를 지정합니다.
         * 필요한 하위 폴더만 있으면 되고, namespace는 플러그인 이름입니다.
         *
         * @param path data folder 기준 폴더
         * @return fluent builder
         * @throws IllegalArgumentException data folder 밖의 경로인 경우
         */
        public Builder components(String path) {
            components = resolve(path);
            return this;
        }

        /**
         * 이미 완성된 리소스팩을 지정합니다. 대상 버전에 맞는 overlay는 자동으로 적용됩니다.
         *
         * @param path data folder 기준 zip 또는 폴더
         * @return fluent builder
         * @throws IllegalArgumentException data folder 밖의 경로인 경우
         */
        public Builder assets(String path) {
            assets = resolve(path);
            return this;
        }

        /**
         * 이 플러그인의 내용만 담은 팩을 따로 저장합니다. 여러 버전을 빌드하도록 설정된 서버에서는 파일 이름 뒤에 버전이 붙습니다.
         *
         * @param path data folder 기준 zip 경로
         * @return fluent builder
         * @throws IllegalArgumentException data folder 밖의 경로이거나 {@code .zip}으로 끝나지 않는 경우
         */
        public Builder output(String path) {
            if (!path.endsWith(".zip")) throw new IllegalArgumentException("출력 파일은 .zip이어야 합니다: " + path);
            output = resolve(path);
            return this;
        }

        /**
         * 서버 팩에 합칠지 정합니다. 기본값은 {@code true}입니다.
         *
         * <p>{@code false}면 이 플러그인이 등록한 {@link ItemTexture}와 {@link GuiTexture}도 서버 팩에서 빠지므로,
         * {@link #output(String)}으로 만든 팩을 플러그인이 직접 보내야 합니다.
         *
         * @param value 서버 팩에 합치려면 {@code true}
         * @return fluent builder
         */
        public Builder mergeIntoServer(boolean value) {
            merge = value;
            return this;
        }

        /**
         * 다음 빌드부터 포함되도록 등록합니다. 같은 플러그인이 먼저 등록한 팩은 대체됩니다.
         *
         * @return 등록된 플러그인 팩
         */
        public PluginPack register() {
            PluginPack pack = new PluginPack(plugin, components, assets, output, merge);
            SnowProvider.get().pack().register(pack);
            return pack;
        }

        private Path resolve(String path) {
            Path root = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
            Path file = root.resolve(path).normalize();
            if (!file.startsWith(root)) throw new IllegalArgumentException("data folder 안의 경로만 사용할 수 있습니다: " + path);
            return file;
        }
    }
}
