package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.core.version.VersionBridge;
import io.github.lumpq.snowlib.core.version.VersionContext;
import io.github.lumpq.snowlib.core.version.VersionProvider;
import io.github.lumpq.snowlib.nms.v1_21_r7.item.ItemComponents;
import io.github.lumpq.snowlib.nms.v1_21_r7.registry.GameRegistries;

/** 가짜 서버에는 Minecraft 내부 클래스가 없으므로 Bukkit API만 쓰는 부분을 고름 */
public final class TestProvider implements VersionProvider {
    /** 라이브러리가 이름으로 찾아 만듭니다. */
    public TestProvider() {}

    @Override
    public VersionBridge create(VersionContext context) { return VersionBridge.builder("test").items(new ItemComponents()).registries(new GameRegistries()).build(); }
}
