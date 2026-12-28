package io.github.lumpq.snowlib.core.network;

import io.github.lumpq.snowlib.network.SharedMap;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

/**
 * Redis의 해시 하나를 메모리에 그대로 비춤. 적는 것과 알리는 것을 한 스크립트로 해, 모든 서버가 같은 순서로 바뀜.
 * 내가 보낸 것이 아직 돌아오지 않은 동안 온 다른 서버의 값은 곧 내 값으로 덮이므로 무시함.
 */
final class SharedMapImpl<T> implements SharedMap<T> {
    private static final String WRITE = "if ARGV[2]=='' then redis.call('HDEL',KEYS[1],ARGV[1]) else redis.call('HSET',KEYS[1],ARGV[1],ARGV[2]) end redis.call('PUBLISH',ARGV[3],ARGV[4]) return 1";
    private static final String SWAP = "local v=redis.call('HGET',KEYS[1],ARGV[1]) if (v or '')~=ARGV[5] then return 0 end " + WRITE;

    /**
     * @param raw 저장된 글 그대로; 지웠으면 null
     * @param swap update로 바꾼 것이면 돌아오기를 기다리는 이름, put이면 null
     */
    record Change(String map, String key, String raw, String swap) {}

    /** 저장하는 형식. until은 사라지는 때(밀리초), 0이면 계속 */
    private record Stored(String value, long until) {}

    private record Held<T>(T value, String raw, long until) {
        boolean expired() { return until > 0 && until <= System.currentTimeMillis(); }
    }

    final Plugin owner;
    final Class<T> type;
    private final NetworkImpl network;
    private final String name;
    private final Map<String, Held<T>> values = new HashMap<>(); // this로 잠금
    private final Map<String, Integer> pending = new HashMap<>(); // 보내고 아직 돌아오지 않은 수
    private final Map<String, CompletableFuture<Void>> swaps = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<Optional<T>>> turns = new HashMap<>(); // update를 기다리는 순서
    private Set<String> touched; // 전체를 읽는 동안 알림으로 바뀐 이름. 읽은 것보다 새 값이므로 덮지 않음
    private final List<BiConsumer<String, T>> listeners = new CopyOnWriteArrayList<>();
    private final CompletableFuture<Void> ready = new CompletableFuture<>();

    SharedMapImpl(NetworkImpl network, Plugin owner, String name, Class<T> type) {
        this.network = network;
        this.owner = owner;
        this.name = name;
        this.type = type;
        if (!network.enabled()) ready.complete(null);
    }

    private String key() { return network.key("map:" + name); }

    private Held<T> read(String raw) {
        Stored stored = NetworkImpl.GSON.fromJson(raw, Stored.class);
        return new Held<>(NetworkImpl.GSON.fromJson(stored.value(), type), raw, stored.until());
    }

    private String write(T value, long until) { return NetworkImpl.GSON.toJson(new Stored(NetworkImpl.GSON.toJson(Objects.requireNonNull(value), type), until)); }

    /** 처음 열었을 때와 다시 연결했을 때 전체를 읽음 */
    void load() {
        if (!network.enabled() || network.redis() == null || !network.connected()) return;
        synchronized (this) {
            if (touched != null) return; // 이미 읽는 중
            touched = new HashSet<>();
        }
        network.redis().call("HGETALL", key()).whenComplete((answer, error) -> {
            if (error != null) {
                synchronized (this) {
                    touched = null;
                }
                owner.getLogger().log(Level.WARNING, "함께 쓰는 맵을 읽지 못했습니다: " + name, error);
                return;
            }
            List<?> list = (List<?>) answer;
            Map<String, String> now = new HashMap<>();
            for (int i = 0; i + 1 < list.size(); i += 2) now.put((String) list.get(i), (String) list.get(i + 1));
            synchronized (this) {
                Set<String> keep = touched;
                touched = null;
                for (String gone : List.copyOf(values.keySet())) if (!now.containsKey(gone) && !pending.containsKey(gone) && !keep.contains(gone)) apply(gone, null);
                now.forEach((key, raw) -> {
                    if (!pending.containsKey(key) && !keep.contains(key)) apply(key, raw);
                });
            }
            ready.complete(null);
        });
    }

    /** 잠근 채로 부름 */
    private void apply(String key, String raw) {
        Held<T> old = values.get(key);
        if (raw == null) {
            if (values.remove(key) != null) fire(key, null);
            return;
        }
        if (old != null && old.raw().equals(raw)) return;
        try {
            Held<T> next = read(raw);
            if (next.expired()) return;
            values.put(key, next);
            fire(key, next.value());
        } catch (RuntimeException e) { // 다른 서버의 플러그인 버전이 달라 형식이 다른 경우
            owner.getLogger().log(Level.WARNING, "함께 쓰는 맵 '" + name + "'의 값을 읽을 수 없습니다: " + key, e);
        }
    }

    private void fire(String key, T value) {
        if (listeners.isEmpty() || !owner.isEnabled()) return;
        SnowScheduler.of(owner).global().run(() -> listeners.forEach(listener -> {
            try {
                listener.accept(key, value);
            } catch (RuntimeException e) {
                owner.getLogger().log(Level.SEVERE, "함께 쓰는 맵 '" + name + "'의 바뀐 값을 처리하지 못했습니다.", e);
            }
        }));
    }

    void receive(Change change, boolean mine) {
        order(change, mine && change.swap() == null);
        CompletableFuture<Void> swap = mine && change.swap() != null ? swaps.remove(change.swap()) : null;
        if (swap != null) swap.completeAsync(() -> null);
    }

    private synchronized void order(Change change, boolean mine) {
        if (touched != null) touched.add(change.key());
        if (mine) {
            int left = pending.merge(change.key(), -1, Integer::sum);
            if (left > 0) return;
            pending.remove(change.key());
        } else if (pending.containsKey(change.key())) {
            return;
        }
        apply(change.key(), change.raw());
    }

    /** 시간이 지난 값을 지움. 모든 서버가 하지만 같은 값일 때만 지우므로 새로 넣은 값은 남음 */
    void expire() {
        Map<String, String> gone = new HashMap<>();
        synchronized (this) {
            values.forEach((key, held) -> {
                if (held.expired()) gone.put(key, held.raw());
            });
            gone.keySet().forEach(key -> apply(key, null));
        }
        if (network.enabled() && network.connected()) gone.forEach((key, raw) -> swap(key, raw, null));
    }

    private String[] words(String key, String raw, String swap) {
        String packet = NetworkImpl.GSON.toJson(new NetworkImpl.Packet(network.instance, network.settings().server(), "#map", "say", null, NetworkImpl.GSON.toJson(new Change(name, key, raw, swap))));
        return new String[] {key, raw == null ? "" : raw, network.channel(null), packet};
    }

    /** 저장된 값이 old일 때만 바꿈. 메모리는 알림이 돌아올 때 바뀌므로 그때까지 기다림 */
    private CompletableFuture<Boolean> swap(String key, String old, String raw) {
        String id = UUID.randomUUID().toString();
        CompletableFuture<Void> back = new CompletableFuture<Void>().completeOnTimeout(null, 2, TimeUnit.SECONDS);
        swaps.put(id, back);
        back.whenComplete((ignored, error) -> swaps.remove(id));
        String[] words = java.util.Arrays.copyOf(words(key, raw, id), 5);
        words[4] = old == null ? "" : old;
        return network.redis().script(SWAP, List.of(key()), words).thenCompose(answer -> {
            if ((Long) answer == 1) return back.thenApply(ignored -> true);
            back.complete(null);
            return CompletableFuture.completedFuture(false);
        });
    }

    private synchronized void forget(String key) { pending.computeIfPresent(key, (ignored, count) -> count > 1 ? count - 1 : null); }

    // ---- API ----
    @Override
    public CompletableFuture<Void> ready() { return ready; }

    @Override
    public synchronized Optional<T> get(String key) {
        Held<T> held = values.get(key);
        return held == null || held.expired() ? Optional.empty() : Optional.of(held.value());
    }

    @Override
    public synchronized Map<String, T> all() {
        Map<String, T> result = new HashMap<>();
        values.forEach((key, held) -> {
            if (!held.expired()) result.put(key, held.value());
        });
        return Map.copyOf(result);
    }

    @Override
    public CompletableFuture<Void> put(String key, T value, Duration life) { return set(key, write(value, life == null ? 0 : System.currentTimeMillis() + life.toMillis())); }

    @Override
    public CompletableFuture<Void> remove(String key) { return set(key, null); }

    private CompletableFuture<Void> set(String key, String raw) {
        if (network.enabled() && !network.connected()) return CompletableFuture.failedFuture(new IllegalStateException("네트워크에 연결되어 있지 않습니다."));
        synchronized (this) {
            apply(key, raw);
            if (!network.enabled()) return CompletableFuture.completedFuture(null);
            pending.merge(key, 1, Integer::sum);
            // 잠근 채로 보내 메모리에 적은 순서와 보낸 순서를 같게 함
            return network.redis().script(WRITE, List.of(key()), words(key, raw, null)).handle((answer, error) -> {
                if (error == null) return null;
                forget(key);
                load(); // 적지 못한 값을 되돌림
                throw new java.util.concurrent.CompletionException(error);
            });
        }
    }

    @Override
    public CompletableFuture<Optional<T>> update(String key, UnaryOperator<T> change) {
        if (!network.enabled()) {
            synchronized (this) {
                T next = change.apply(get(key).orElse(null));
                Held<T> old = values.get(key);
                apply(key, next == null ? null : write(next, old == null || old.expired() ? 0 : old.until()));
                return CompletableFuture.completedFuture(Optional.ofNullable(next));
            }
        }
        CompletableFuture<Optional<T>> result = new CompletableFuture<>();
        synchronized (this) { // 이 서버 안에서는 차례로 하고, 다른 서버와 겹칠 때만 다시 시도함
            CompletableFuture<?> before = turns.getOrDefault(key, CompletableFuture.completedFuture(null));
            turns.put(key, result);
            before.whenComplete((ignored, failed) -> update(key, change, 50).whenComplete((value, error) -> {
                synchronized (this) {
                    turns.remove(key, result);
                }
                if (error == null) result.complete(value);
                else result.completeExceptionally(error instanceof java.util.concurrent.CompletionException && error.getCause() != null ? error.getCause() : error);
            }));
        }
        return result;
    }

    private CompletableFuture<Optional<T>> update(String key, UnaryOperator<T> change, int tries) {
        if (tries == 0) return CompletableFuture.failedFuture(new IllegalStateException("다른 서버가 계속 바꾸고 있어 값을 바꾸지 못했습니다: " + key));
        return network.redis().call("HGET", key(), key).thenCompose(answer -> {
            String raw = (String) answer;
            Held<T> old = raw == null ? null : read(raw);
            boolean dead = old == null || old.expired();
            // 값을 직접 고치는 함수가 메모리에 있는 값을 바꾸지 않도록 새로 읽은 값을 넘김
            T next = change.apply(dead ? null : old.value());
            if (next == null && raw == null) return CompletableFuture.completedFuture(Optional.empty());
            return swap(key, raw, next == null ? null : write(next, dead ? 0 : old.until())).thenCompose(done -> done ? CompletableFuture.completedFuture(Optional.ofNullable(next)) : update(key, change, tries - 1));
        });
    }

    @Override
    public SharedMap<T> onChange(BiConsumer<String, T> listener) {
        listeners.add(listener);
        return this;
    }
}
