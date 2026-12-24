package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.plugin.Plugin;

/**
 * 서버 리소스팩에 들어 있는 TTF 글꼴입니다. Minecraft는 OTF를 읽지 못하므로 TTF로 변환해야 합니다. 글꼴에 없는 글자는 기본 글꼴로 표시됩니다.
 *
 * <p>MiniMessage의 {@code <font:namespace:이름>} 태그를 사용하므로 Paper와 Folia에서만 보입니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record PackFont(String id) {
    /**
     * ID로 글꼴을 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더의 글꼴을 뜻함
     * @return 해당 ID의 글꼴
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static PackFont fromId(String id) {
        return new PackFont(SnowProvider.get().pack().resolveId(id));
    }

    /**
     * 플러그인 data folder의 글꼴을 등록합니다. 크기 등은 같은 이름의 yml을 따릅니다.
     *
     * @param plugin 글꼴을 소유할 플러그인
     * @param path data folder 기준 경로
     * @return 등록된 글꼴
     * @throws IllegalArgumentException TTF나 OTF가 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static PackFont fromPath(Plugin plugin, String path) {
        return from(plugin, TextureNames.strip(path, "font/"), TextureSource.file(plugin, path));
    }

    /**
     * 플러그인 JAR 안의 글꼴을 등록합니다.
     *
     * @param plugin 글꼴을 소유할 플러그인
     * @param path JAR 기준 경로
     * @return 등록된 글꼴
     * @throws IllegalArgumentException TTF나 OTF가 아니거나 경로를 ID로 쓸 수 없는 경우
     */
    public static PackFont fromResource(Plugin plugin, String path) {
        return from(plugin, TextureNames.strip(path, "font/"), TextureSource.resource(plugin, path));
    }

    /**
     * 직접 만든 source의 글꼴을 등록합니다.
     *
     * @param plugin 글꼴을 소유할 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param source 글꼴 파일을 읽을 곳
     * @return 등록된 글꼴
     * @throws IllegalArgumentException TTF나 OTF가 아니거나 이름에 사용할 수 없는 문자가 있는 경우
     */
    public static PackFont from(Plugin plugin, String name, TextureSource source) {
        return new PackFont(SnowProvider.get().pack().registerFont(plugin, name, source));
    }

    /**
     * MiniMessage 문자열을 이 글꼴로 감쌉니다.
     *
     * @param mini 감쌀 MiniMessage
     * @return 글꼴 태그로 감싼 MiniMessage
     */
    public String wrap(String mini) {
        return "<font:" + id + ">" + mini + "</font>";
    }
}
