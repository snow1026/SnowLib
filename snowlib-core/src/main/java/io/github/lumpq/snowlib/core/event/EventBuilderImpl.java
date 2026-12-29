package io.github.lumpq.snowlib.core.event;

import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.event.EventBuilder;
import io.github.lumpq.snowlib.event.EventSubscription;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;

@SuppressWarnings("unused")
public final class EventBuilderImpl<E extends Event> implements EventBuilder<E> {
    private final Plugin plugin;
    private final Class<E> type;
    private EventPriority priority = EventPriority.NORMAL;
    private boolean ignoreCancelled;
    private int times = Integer.MAX_VALUE;
    private Duration life;
    private Predicate<E> filter;

    public EventBuilderImpl(Plugin plugin, Class<E> type) {
        this.plugin = plugin;
        this.type = type;
    }

    @Override
    public EventBuilder<E> priority(EventPriority value) {
        priority = value;
        return this;
    }

    @Override
    public EventBuilder<E> ignoreCancelled() {
        ignoreCancelled = true;
        return this;
    }

    @Override
    public EventBuilder<E> filter(Predicate<E> value) {
        filter = filter == null ? value : filter.and(value);
        return this;
    }

    @Override
    public EventBuilder<E> once() {
        return limit(1);
    }

    @Override
    public EventBuilder<E> limit(int value) {
        if (value < 1) throw new IllegalArgumentException("횟수는 1 이상이어야 합니다: " + value);
        times = value;
        return this;
    }

    @Override
    public EventBuilder<E> expire(Duration time) {
        life = time;
        return this;
    }

    @Override
    public EventSubscription handle(Consumer<E> handler) {
        Listener listener = new Listener() {};
        boolean[] active = {true};
        AtomicInteger left = new AtomicInteger(times);
        EventSubscription subscription = new EventSubscription() {
            @Override
            public void unsubscribe() {
                active[0] = false;
                HandlerList.unregisterAll(listener);
            }

            @Override
            public boolean isActive() {
                return active[0];
            }
        };
        Bukkit.getPluginManager().registerEvent(type, listener, priority, (l, event) -> {
            if (!active[0] || !type.isInstance(event)) return;
            E typed = type.cast(event);
            try (Perf.Span ignored = PerfImpl.on() ? PerfImpl.span("event", plugin.getName() + " " + type.getSimpleName()) : null) {
                if (filter != null && !filter.test(typed)) return;
                int rest = left.decrementAndGet(); // 여러 스레드에서 동시에 들어와도 정한 횟수만 받음
                if (rest <= 0) subscription.unsubscribe();
                if (rest >= 0) handler.accept(typed);
            }
        }, plugin, ignoreCancelled);
        if (life != null) SnowScheduler.of(plugin).global().after(life, subscription::unsubscribe);
        return subscription;
    }
}
