package io.github.lumpq.snowlib.core.event;

import io.github.lumpq.snowlib.event.EventBuilder;
import io.github.lumpq.snowlib.event.EventSubscription;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

import java.util.function.Consumer;
import java.util.function.Predicate;

@SuppressWarnings("unused")
public final class EventBuilderImpl<E extends Event> implements EventBuilder<E> {
    private final Plugin plugin;
    private final Class<E> type;
    private EventPriority priority = EventPriority.NORMAL;
    private boolean ignoreCancelled;
    private boolean once;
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
        once = true;
        return this;
    }

    @Override
    public EventSubscription handle(Consumer<E> handler) {
        Listener listener = new Listener() {};
        boolean[] active = {true};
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
            if (filter != null && !filter.test(typed)) return;
            if (once) subscription.unsubscribe();
            handler.accept(typed);
        }, plugin, ignoreCancelled);
        return subscription;
    }
}
