package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.SnowLibrary;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** 네트워크와 점검을 끄고 켠 SnowLibrary. MockBukkit이 하위 클래스를 만들므로 final일 수 없음 */
public class TestLibrary extends SnowLibrary {
    /** MockBukkit이 만듭니다. */
    public TestLibrary() {}

    @Override
    public void onLoad() {
        Path config = getDataFolder().toPath().resolve("config.yml");
        try {
            Files.createDirectories(config.getParent());
            Files.writeString(config, """
                    startup-check: false
                    update-check:
                      enabled: false
                    auto-reload:
                      enabled: false
                    pack:
                      delivery:
                        enabled: false
                    """);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
