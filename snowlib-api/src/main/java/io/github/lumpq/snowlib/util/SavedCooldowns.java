package io.github.lumpq.snowlib.util;

import io.github.lumpq.snowlib.data.DataMap;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** 끝나는 때를 저장해 서버를 다시 켜도 이어지는 쿨다운 */
final class SavedCooldowns implements Cooldowns {
    private final DataMap<Long> until;

    SavedCooldowns(Plugin plugin, String name) {
        until = DataMap.of(plugin, "cd_" + name, Long.class);
        until.ready().thenRun(this::clean);
    }

    private void clean() {
        long now = SnowTime.now();
        for (String key : List.copyOf(until.all().keySet())) if (until.get(key).orElse(0L) <= now) until.remove(key);
    }

    @Override
    public synchronized boolean tryUse(UUID id, Duration duration) {
        if (!isReady(id)) return false;
        set(id, duration);
        return true;
    }

    @Override
    public boolean isReady(UUID id) { return remaining(id).isZero(); }

    @Override
    public synchronized Duration remaining(UUID id) {
        long left = until.get(id.toString()).orElse(0L) - SnowTime.now();
        if (left > 0) return Duration.ofMillis(left);
        if (until.contains(id.toString())) until.remove(id.toString());
        return Duration.ZERO;
    }

    @Override
    public void reset(UUID id) { until.remove(id.toString()); }

    @Override
    public synchronized void set(UUID id, Duration duration) {
        if (duration.isZero() || duration.isNegative()) until.remove(id.toString());
        else until.put(id.toString(), SnowTime.now() + duration.toMillis());
    }

    @Override
    public synchronized void resetAll() { for (String key : List.copyOf(until.all().keySet())) until.remove(key); }
}
