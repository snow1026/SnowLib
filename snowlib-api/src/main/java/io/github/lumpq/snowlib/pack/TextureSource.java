package io.github.lumpq.snowlib.pack;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.bukkit.plugin.Plugin;

/**
 * 텍스처와 모델 파일을 읽는 방법입니다. 팩을 빌드할 때마다 다시 읽으므로 파일을 바꾸면 다음 빌드에 반영됩니다.
 *
 * <p>빌드는 비동기 스레드에서 실행되므로 직접 구현할 때는 Bukkit API에 접근하지 마세요.
 */
public interface TextureSource {
    /**
     * 주 파일의 경로를 반환합니다. 확장자로 PNG 이미지, JSON 모델, Blockbench 프로젝트(bbmodel)를 구분합니다.
     *
     * @return {@code /}로 구분한 경로
     */
    String path();

    /**
     * 파일 하나를 읽습니다. 주 파일 외에 모델이 참조하는 이미지와 {@code .png.mcmeta}, {@code .yml}도 요청됩니다.
     *
     * @param path {@link #path()}와 같은 기준의 경로
     * @return 파일 내용; 파일이 없으면 {@code null}
     * @throws IOException 파일은 있지만 읽지 못한 경우
     */
    byte[] read(String path) throws IOException;

    /**
     * 플러그인 data folder의 파일을 사용합니다.
     *
     * @param plugin 파일을 가진 플러그인
     * @param path data folder 기준 경로
     * @return 텍스처 source
     */
    static TextureSource file(Plugin plugin, String path) {
        Path root = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
        return of(path, name -> {
            Path file = root.resolve(name).normalize();
            return file.startsWith(root) && Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
        });
    }

    /**
     * 플러그인 JAR 안의 리소스를 사용합니다.
     *
     * @param plugin 리소스를 가진 플러그인
     * @param path JAR 기준 경로
     * @return 텍스처 source
     */
    static TextureSource resource(Plugin plugin, String path) {
        return of(path, name -> {
            try (InputStream in = plugin.getResource(name)) {
                return in == null ? null : in.readAllBytes();
            }
        });
    }

    /**
     * 메모리에 있는 PNG 파일 내용을 사용합니다.
     *
     * @param png PNG 형식의 바이트
     * @return 텍스처 source
     */
    static TextureSource bytes(byte[] png) {
        byte[] copy = png.clone();
        return of("image.png", name -> name.equals("image.png") ? copy : null);
    }

    /**
     * 코드로 그린 이미지를 사용합니다. 호출 시점의 내용을 복사합니다.
     *
     * @param image 사용할 이미지
     * @return 텍스처 source
     */
    static TextureSource image(BufferedImage image) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(image, "png", out)) throw new IOException("PNG로 바꿀 수 없는 이미지입니다.");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes(out.toByteArray());
    }

    /** 파일 경로를 내용으로 바꾸는 함수입니다. */
    @FunctionalInterface
    interface Reader {
        /**
         * 파일을 읽습니다.
         *
         * @param path 읽을 경로
         * @return 파일 내용; 없으면 {@code null}
         * @throws IOException 읽지 못한 경우
         */
        byte[] read(String path) throws IOException;
    }

    /**
     * 직접 만든 읽기 함수를 사용합니다.
     *
     * @param path 주 파일 경로; {@code .png}, {@code .json}, {@code .bbmodel} 중 하나로 끝나야 함
     * @param reader 경로로 내용을 읽는 함수
     * @return 텍스처 source
     * @throws IllegalArgumentException 지원하지 않는 확장자인 경우
     */
    static TextureSource of(String path, Reader reader) {
        String clean = path.replace('\\', '/');
        String lower = clean.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".png") && !lower.endsWith(".json") && !lower.endsWith(".bbmodel")) {
            throw new IllegalArgumentException("PNG, JSON, bbmodel 파일만 사용할 수 있습니다: " + path);
        }
        Objects.requireNonNull(reader, "reader");
        return new TextureSource() {
            @Override public String path() { return clean; }

            @Override public byte[] read(String name) throws IOException { return reader.read(name); }
        };
    }
}
