package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * 서버 리소스팩에 들어 있는 소리입니다. OGG Vorbis 파일만 사용할 수 있습니다.
 *
 * <pre>{@code
 * // plugins/MyPlugin/sounds/boss/roar.ogg → myplugin:boss.roar
 * PackSound roar = PackSound.fromPath(plugin, "sounds/boss/roar.ogg");
 * roar.play(boss.getLocation(), 1f, 1f);
 * }</pre>
 *
 * <p>거리와 방향이 적용되려면 모노 파일이어야 합니다. 스테레오 파일은 어디서든 같은 크기로 들립니다.
 *
 * @param id {@code namespace:이름} 형식의 ID; 폴더는 {@code .}으로 구분
 */
@SuppressWarnings("unused")
public record PackSound(String id) {
    /**
     * ID로 소리를 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code boss.roar} 또는 {@code boss/roar}; namespace를 생략하면 SnowLibrary 폴더의 소리를 뜻함
     * @return 해당 ID의 소리
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static PackSound fromId(String id) {
        return new PackSound(SnowProvider.get().pack().resolveId(id).replace('/', '.'));
    }

    /**
     * 플러그인 data folder의 OGG 파일을 등록합니다. ID는 확장자와 맨 앞의 {@code sounds/}를 뺀 경로입니다.
     *
     * @param plugin 소리를 소유할 플러그인
     * @param path data folder 기준 경로
     * @return 등록된 소리
     * @throws IllegalArgumentException OGG가 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static PackSound fromPath(Plugin plugin, String path) {
        return builder(plugin, TextureNames.strip(path, "sounds/")).source(TextureSource.file(plugin, path)).build();
    }

    /**
     * 플러그인 JAR 안의 OGG 파일을 등록합니다.
     *
     * @param plugin 소리를 소유할 플러그인
     * @param path JAR 기준 경로
     * @return 등록된 소리
     * @throws IllegalArgumentException OGG가 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static PackSound fromResource(Plugin plugin, String path) {
        return builder(plugin, TextureNames.strip(path, "sounds/")).source(TextureSource.resource(plugin, path)).build();
    }

    /**
     * 자막이나 음량을 정하는 builder를 만듭니다.
     *
     * @param plugin 소리를 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) {
        return new Builder(plugin, name);
    }

    /**
     * 한 플레이어에게만 들리도록 플레이어 위치에서 재생합니다.
     *
     * @param player 들을 플레이어
     * @param volume 음량
     * @param pitch 재생 속도(0.5~2)
     */
    public void play(Player player, float volume, float pitch) {
        player.playSound(player.getLocation(), id, SoundCategory.MASTER, volume, pitch);
    }

    /**
     * 주변 플레이어 모두에게 들리도록 재생합니다. 그 위치를 소유한 스레드에서 호출해야 합니다.
     *
     * @param location 소리가 나는 위치
     * @param volume 음량; 1보다 크면 더 멀리까지 들림
     * @param pitch 재생 속도(0.5~2)
     */
    public void play(Location location, float volume, float pitch) {
        Objects.requireNonNull(location.getWorld(), "world").playSound(location, id, SoundCategory.MASTER, volume, pitch);
    }

    /**
     * 플레이어에게 들리는 이 소리를 멈춥니다.
     *
     * @param player 대상 플레이어
     */
    public void stop(Player player) {
        player.stopSound(id);
    }

    /**
     * 소리의 재생 설정입니다.
     *
     * @param subtitle 자막; 없으면 {@code null}
     * @param volume 기본 음량
     * @param pitch 기본 재생 속도
     * @param stream 긴 음악처럼 재생하면서 읽을지 여부
     * @param alternatives 재생할 때마다 무작위로 섞을 다른 소리
     * @param replaces 이 소리로 바꿀 바닐라 소리 이름
     */
    public record Options(String subtitle, double volume, double pitch, boolean stream, List<PackSound> alternatives, List<String> replaces) {}

    /** 소리 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final List<PackSound> alternatives = new ArrayList<>();
        private final List<String> replaces = new ArrayList<>();
        private TextureSource source;
        private String subtitle;
        private double volume = 1;
        private double pitch = 1;
        private boolean stream;

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * OGG 파일을 읽을 곳을 지정합니다.
         *
         * @param value 파일 source
         * @return fluent builder
         */
        public Builder source(TextureSource value) {
            source = value;
            return this;
        }

        /**
         * 자막을 지정합니다. 문장을 그대로 적거나 언어 파일의 key를 적을 수 있습니다.
         *
         * @param value 자막
         * @return fluent builder
         */
        public Builder subtitle(String value) {
            subtitle = value;
            return this;
        }

        /**
         * 기본 음량과 속도를 지정합니다. 재생할 때 준 값과 곱해집니다.
         *
         * @param volume 0보다 큰 음량
         * @param pitch 0보다 큰 재생 속도
         * @return fluent builder
         */
        public Builder defaults(double volume, double pitch) {
            this.volume = volume;
            this.pitch = pitch;
            return this;
        }

        /**
         * 긴 음악처럼 재생하면서 읽습니다. 몇 초가 넘는 소리에 사용하세요.
         *
         * @return fluent builder
         */
        public Builder stream() {
            stream = true;
            return this;
        }

        /**
         * 재생할 때마다 이 소리와 무작위로 섞을 소리를 추가합니다.
         *
         * @param values 함께 등록한 다른 소리
         * @return fluent builder
         */
        public Builder alternatives(PackSound... values) {
            alternatives.addAll(Arrays.asList(values));
            return this;
        }

        /**
         * 바닐라 소리를 이 소리로 바꿉니다.
         *
         * @param names 바닐라 소리 이름(예: {@code entity.zombie.ambient})
         * @return fluent builder
         */
        public Builder replaces(String... names) {
            for (String name : names) replaces.add(name.toLowerCase(Locale.ROOT).replaceFirst("^minecraft:", ""));
            return this;
        }

        /**
         * 소리를 서버 팩에 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 소리
         * @throws NullPointerException source를 지정하지 않은 경우
         * @throws IllegalArgumentException OGG가 아니거나 음량·속도·이름이 잘못된 경우
         */
        public PackSound build() {
            Objects.requireNonNull(source, "source(...)를 먼저 지정하세요.");
            Options options = new Options(subtitle, volume, pitch, stream, List.copyOf(alternatives), List.copyOf(replaces));
            return new PackSound(SnowProvider.get().pack().registerSound(plugin, name, source, options));
        }
    }
}
