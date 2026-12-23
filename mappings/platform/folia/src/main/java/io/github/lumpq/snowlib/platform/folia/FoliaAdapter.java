package io.github.lumpq.snowlib.platform.folia;

import io.github.lumpq.snowlib.platform.paper.PaperAdapter;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.plugin.Plugin;

/** 텍스트, 커맨드 처리는 Paper와 동일하고 스케줄러만 Folia용 */
@SuppressWarnings("unused")
public final class FoliaAdapter extends PaperAdapter {
    @Override
    public String name() { return "folia"; }

    @Override
    public SnowScheduler createScheduler(Plugin owner) {
        return new FoliaScheduler(owner);
    }
}
