package io.github.lumpq.snowlib.core.util;

import io.github.lumpq.snowlib.util.Cooldowns;

import io.github.lumpq.snowlib.util.SnowTime;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CooldownsImpl implements Cooldowns {
    private final Map<UUID, Long> until = new HashMap<>();

    @Override
    public synchronized boolean tryUse(UUID id, Duration duration) {
        long now = SnowTime.now();
        Long end = until.get(id);
        if (end != null && end > now) return false;
        if (until.size() > 1000) until.values().removeIf(time -> time <= now); // 나간 플레이어의 지난 항목이 쌓이지 않게 함
        until.put(id, now + duration.toMillis());
        return true;
    }

    @Override
    public synchronized boolean isReady(UUID id) {
        return remaining(id).isZero();
    }

    @Override
    public synchronized Duration remaining(UUID id) {
        Long end = until.get(id);
        if (end == null) return Duration.ZERO;
        long left = end - SnowTime.now();
        if (left <= 0) {
            until.remove(id); // 지난 항목은 여기서 정리
            return Duration.ZERO;
        }
        return Duration.ofMillis(left);
    }

    @Override
    public synchronized void reset(UUID id) {
        until.remove(id);
    }

    @Override
    public synchronized void set(UUID id, Duration duration) {
        if (duration.isZero() || duration.isNegative()) until.remove(id);
        else until.put(id, SnowTime.now() + duration.toMillis());
    }

    @Override
    public synchronized void resetAll() {
        until.clear();
    }
}
