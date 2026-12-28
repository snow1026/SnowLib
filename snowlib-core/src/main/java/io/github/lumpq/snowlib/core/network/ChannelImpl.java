package io.github.lumpq.snowlib.core.network;

import io.github.lumpq.snowlib.network.NetChannel;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.logging.Level;

/** 플러그인이 연 통로 */
final class ChannelImpl<T> implements NetChannel<T>, NetworkImpl.Direct {
    final Plugin owner;
    final String topic;
    final Class<T> type;
    private final NetworkImpl network;
    private final List<BiConsumer<T, String>> listeners = new CopyOnWriteArrayList<>();
    private volatile Function<T, CompletableFuture<String>> answer;

    ChannelImpl(NetworkImpl network, Plugin owner, String topic, Class<T> type) {
        this.network = network;
        this.owner = owner;
        this.topic = topic;
        this.type = type;
    }

    @Override
    public NetChannel<T> listen(BiConsumer<T, String> handler) {
        listeners.add(handler);
        return this;
    }

    @Override
    public <R> NetChannel<T> answer(Class<R> reply, Function<T, CompletableFuture<R>> handler) {
        answer = value -> handler.apply(value).thenApply(result -> NetworkImpl.GSON.toJson(result, reply));
        return this;
    }

    private String write(T value) { return NetworkImpl.GSON.toJson(value, type); }

    // ---- 보내기 ----
    @Override
    public CompletableFuture<Void> send(T value) {
        return network.enabled() ? network.say(null, topic, write(value)).thenApply(count -> null) : CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletableFuture<Void> sendAll(T value) {
        deliver(write(value), network.self().name());
        return send(value);
    }

    @Override
    public CompletableFuture<Boolean> sendTo(String server, T value) {
        if (network.enabled()) return network.say(server, topic, write(value)).thenApply(count -> count > 0);
        if (!server.equalsIgnoreCase(network.self().name())) return CompletableFuture.completedFuture(false);
        deliver(write(value), server);
        return CompletableFuture.completedFuture(true);
    }

    @Override
    public <R> CompletableFuture<R> ask(String server, T value, Class<R> reply, Duration timeout) {
        CompletableFuture<String> text;
        if (network.enabled()) text = network.ask(server, topic, write(value), timeout);
        else if (server.equalsIgnoreCase(network.self().name())) text = solve(write(value)).orTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS);
        else text = CompletableFuture.failedFuture(new IllegalStateException("연결되지 않은 서버입니다: " + server));
        return text.thenApply(found -> NetworkImpl.GSON.fromJson(found, reply));
    }

    // ---- 받기 ----
    @Override
    public void receive(NetworkImpl.Packet packet) {
        if (packet.kind().equals("ask")) solve(packet.data()).whenComplete((value, error) -> network.reply(packet, value, error instanceof java.util.concurrent.CompletionException && error.getCause() != null ? error.getCause() : error));
        else deliver(packet.data(), packet.server());
    }

    /** 보낸 쪽과 객체를 함께 쓰지 않도록 이 서버 안에서도 글로 바꿔서 넘김 */
    private void deliver(String data, String server) {
        if (listeners.isEmpty() || !owner.isEnabled()) return;
        SnowScheduler.of(owner).global().run(() -> {
            for (BiConsumer<T, String> listener : listeners) {
                try {
                    listener.accept(NetworkImpl.GSON.fromJson(data, type), server);
                } catch (RuntimeException e) {
                    owner.getLogger().log(Level.SEVERE, "통로 '" + topic + "'의 알림을 처리하지 못했습니다.", e);
                }
            }
        });
    }

    private CompletableFuture<String> solve(String data) {
        Function<T, CompletableFuture<String>> now = answer;
        if (now == null || !owner.isEnabled()) return CompletableFuture.failedFuture(new IllegalStateException("이 통로에는 답할 코드가 없습니다: " + topic));
        CompletableFuture<String> result = new CompletableFuture<>();
        SnowScheduler.of(owner).global().run(() -> {
            try {
                now.apply(NetworkImpl.GSON.fromJson(data, type)).whenComplete((value, error) -> {
                    if (error == null) result.complete(value);
                    else result.completeExceptionally(error);
                });
            } catch (RuntimeException e) {
                owner.getLogger().log(Level.SEVERE, "통로 '" + topic + "'의 질문에 답하지 못했습니다.", e);
                result.completeExceptionally(e);
            }
        });
        return result;
    }
}
