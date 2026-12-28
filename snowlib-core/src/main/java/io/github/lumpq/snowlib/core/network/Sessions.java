package io.github.lumpq.snowlib.core.network;

import io.github.lumpq.snowlib.network.NetworkHandoffEvent;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * 플레이어의 저장된 값을 한 서버만 고치게 함. 프록시로 서버를 옮기면 새 서버의 로그인이 이전 서버의 퇴장보다 먼저 일어나므로,
 * 새 서버가 넘겨 달라고 하면 이전 서버가 저장을 마치고 플레이어를 멈춘 뒤 넘김.
 */
public final class Sessions implements Listener {
    private static final int LIFE = 20_000; // 서버가 갑자기 꺼졌을 때 풀리는 시간(밀리초)
    private static final long LOGIN_WAIT = TimeUnit.SECONDS.toNanos(10);
    private static final long IDLE = TimeUnit.SECONDS.toNanos(60); // 로그인만 하고 접속하지 않은 세션을 버리는 시간
    private static final String RENEW = "local lost={} for i,k in ipairs(KEYS) do local v=redis.call('GET',k) if (not v) or v==ARGV[1] then redis.call('SET',k,ARGV[1],'PX',ARGV[2]) else lost[#lost+1]=i end end return lost";
    private static final String TAKE = "local v=redis.call('GET',KEYS[1]) if (not v) or v==ARGV[1] or v==ARGV[2] then redis.call('SET',KEYS[1],ARGV[1],'PX',ARGV[3]) return ARGV[1] end return v";

    /** 이 서버가 가진 세션 */
    private static final class Session {
        volatile long entered = System.nanoTime(); // 로그인할 때마다 바뀜
    }

    private final NetworkImpl network;
    private final Map<UUID, Session> held = new ConcurrentHashMap<>();
    private final Map<UUID, CompletableFuture<?>> handing = new ConcurrentHashMap<>(); // 넘겼거나 넘기는 중인 접속자
    private final List<Function<UUID, CompletableFuture<?>>> savers = new CopyOnWriteArrayList<>();
    private final List<Consumer<Player>> beforeSave = new CopyOnWriteArrayList<>();
    private final List<Consumer<Player>> stayed = new CopyOnWriteArrayList<>();

    Sessions(NetworkImpl network) {
        this.network = network;
    }

    void start() {
        for (Player player : Bukkit.getOnlinePlayers()) held.put(player.getUniqueId(), new Session());
        network.topic("#release", packet -> give(UUID.fromString(packet.data())));
        // 다른 서버가 저장소에서 읽기 전에 지금 값을 저장해 달라고 함
        network.topic("#flush", packet -> flush(UUID.fromString(packet.data())).whenComplete((ignored, error) -> network.reply(packet, "", error)));
    }

    /** @param saver 메모리에 있는 값을 저장함. 값이 없으면 바로 끝나는 작업을 돌려줌 */
    public void saver(Function<UUID, CompletableFuture<?>> saver) { savers.add(saver); }

    public void removeSaver(Function<UUID, CompletableFuture<?>> saver) { savers.remove(saver); }

    /** @param action 다른 서버로 넘기기 전 마지막 저장 때 플레이어를 소유한 스레드에서 실행함 */
    public void beforeSave(Consumer<Player> action) { beforeSave.add(action); }

    /** @param action 넘기려 했지만 이 서버에 남았을 때 플레이어를 소유한 스레드에서 실행함 */
    public void stayed(Consumer<Player> action) { stayed.add(action); }

    private String key(UUID player) { return network.key("session:" + player); }

    /** 이 서버가 값을 저장해도 되는지 */
    public boolean writable(UUID player) { return !network.enabled() || held.containsKey(player); }

    /** 로그인할 때 세션을 얻어야 하는지 */
    public boolean guarded() { return network.enabled(); }

    /** 다른 서버로 넘겨서 더 바꿀 수 없는 접속자인지 */
    public boolean frozen(UUID player) { return handing.containsKey(player); }

    private CompletableFuture<?> flush(UUID player) { return CompletableFuture.allOf(savers.stream().map(saver -> saver.apply(player)).toArray(CompletableFuture[]::new)); }

    // ---- 얻기 ----
    /** 로그인하는 비동기 스레드에서 부름. 이전 서버가 저장을 마칠 때까지 기다림 */
    public void enter(UUID player) throws InterruptedException, ExecutionException, TimeoutException {
        if (!network.enabled()) return;
        long until = System.nanoTime() + LOGIN_WAIT;
        long asked = 0;
        while (true) {
            Session mine = held.computeIfPresent(player, (id, session) -> {
                session.entered = System.nanoTime(); // 이전 접속이 끊기며 놓지 않게 함
                return session;
            });
            if (mine != null) return;
            String owner;
            try {
                owner = take(player, "").get(5, TimeUnit.SECONDS);
            } catch (ExecutionException | TimeoutException e) {
                if (network.settings().strict()) throw e;
                network.plugin.getLogger().warning("Redis에 연결할 수 없어 다른 서버가 저장을 마쳤는지 확인하지 못했습니다: " + player);
                held.put(player, new Session());
                return;
            }
            if (owner.equals(network.instance)) {
                held.put(player, new Session());
                return;
            }
            String id = owner.startsWith("edit ") ? null : owner;
            if (id != null && !network.alive(id)) { // 갑자기 꺼진 서버
                if (take(player, owner).get(5, TimeUnit.SECONDS).equals(network.instance)) {
                    held.put(player, new Session());
                    return;
                }
            } else if (id != null && System.nanoTime() - asked > TimeUnit.SECONDS.toNanos(1)) {
                asked = System.nanoTime();
                String server = network.serverOf(id);
                network.say(server, "#release", player.toString()); // 아직 이름을 모르면 모두에게
            }
            if (System.nanoTime() > until) throw new TimeoutException("이전 서버가 저장을 마치지 못했습니다.");
            Thread.sleep(50);
        }
    }

    /** @param dead 이 값이 적혀 있으면 빼앗음 */
    private CompletableFuture<String> take(UUID player, String dead) {
        return network.redis().script(TAKE, List.of(key(player)), network.instance, dead, String.valueOf(LIFE)).thenApply(String::valueOf);
    }

    /** 접속하지 않은 플레이어의 값을 고치는 동안 어느 서버로도 접속하지 못하게 함 */
    public <T> CompletableFuture<T> borrow(UUID player, java.util.function.Supplier<CompletableFuture<T>> work) {
        if (!network.enabled() || held.containsKey(player)) return work.get();
        String token = "edit " + UUID.randomUUID();
        return network.redis().call("SET", key(player), token, "NX", "PX", String.valueOf(LIFE)).thenCompose(answer -> {
            if (answer == null) return CompletableFuture.failedFuture(new IllegalStateException("다른 서버에 접속해 있어 값을 바꿀 수 없습니다: " + player));
            return work.get().whenComplete((value, error) -> network.redis().script(NetworkImpl.RELEASE, List.of(key(player)), token));
        });
    }

    /** 다른 서버에 접속해 있으면 그 서버가 먼저 저장하게 함. 답이 없으면 저장된 값을 그대로 씀 */
    public CompletableFuture<?> fresh(UUID player) {
        String server = network.elsewhere(player);
        return server == null ? CompletableFuture.completedFuture(null) : network.ask(server, "#flush", player.toString(), Duration.ofSeconds(3)).handle((value, error) -> null);
    }

    // ---- 놓기 ----
    private void release(UUID player) {
        held.remove(player);
        network.redis().script(NetworkImpl.RELEASE, List.of(key(player)), network.instance);
    }

    /** 다른 서버가 넘겨 달라고 함 */
    private void give(UUID id) {
        if (!held.containsKey(id)) { // 이미 넘겼거나 다른 서버의 세션. 이 서버의 이름만 남아 있으면 지움
            network.redis().script(NetworkImpl.RELEASE, List.of(key(id)), network.instance);
            return;
        }
        Player player = Bukkit.getPlayer(id);
        if (player == null) { // 나가면서 저장하는 중이거나 로그인만 한 상태
            flush(id).whenComplete((ignored, error) -> release(id));
            return;
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        if (handing.putIfAbsent(id, done) != null) return;
        SnowScheduler.of(network.plugin).entity(player).run(() -> {
            try {
                player.closeInventory(); // 거래 창처럼 닫을 때 아이템을 돌려주는 창
                Bukkit.getPluginManager().callEvent(new NetworkHandoffEvent(player));
                beforeSave.forEach(action -> action.accept(player));
            } catch (RuntimeException e) {
                network.plugin.getLogger().log(Level.SEVERE, player.getName() + "을(를) 넘기기 전에 오류가 났습니다.", e);
            }
            flush(id).whenComplete((ignored, error) -> {
                if (error != null) { // 저장하지 못한 값을 새 서버가 덮지 않게 넘기지 않음
                    network.plugin.getLogger().log(Level.SEVERE, player.getName() + "의 데이터를 저장하지 못해 다른 서버로 넘기지 않습니다.", error);
                    handing.remove(id, done);
                    return;
                }
                release(id);
                done.complete(null);
                network.worker().schedule(() -> back(id, done, 20), 5, TimeUnit.SECONDS);
            });
        });
    }

    /** 넘겼지만 옮겨 가지 못하고 이 서버에 남은 플레이어를 되찾음 */
    private void back(UUID id, CompletableFuture<?> done, int tries) {
        if (handing.get(id) != done || Bukkit.getPlayer(id) == null) return;
        take(id, "").whenComplete((owner, error) -> {
            if (network.instance.equals(owner)) {
                held.put(id, new Session());
                handing.remove(id, done);
                Player player = Bukkit.getPlayer(id);
                if (player != null) SnowScheduler.of(network.plugin).entity(player).run(() -> stayed.forEach(action -> action.accept(player)));
            } else if (tries > 0) {
                network.worker().schedule(() -> back(id, done, tries - 1), 2, TimeUnit.SECONDS);
            } else {
                kick(id);
            }
        });
    }

    private void kick(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player != null) SnowScheduler.of(network.plugin).entity(player).run(() -> player.kickPlayer("다른 서버에서 접속했습니다. 다시 접속해 주세요."));
    }

    /** 다른 구성 요소가 값을 정리한 뒤 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        handing.remove(id);
        Session session = held.get(id);
        if (session == null) return;
        long entered = session.entered;
        flush(id).whenComplete((ignored, error) -> {
            // 저장하지 못했어도 놓지 않으면 다시 접속할 수 없음. 오류는 저장하는 쪽이 알림
            boolean[] left = {false};
            held.computeIfPresent(id, (key, now) -> {
                if (now.entered != entered) return now; // 그 사이 이 서버로 다시 접속함
                left[0] = true;
                return null;
            });
            if (left[0]) release(id);
        });
    }

    /** 접속자의 세션이 풀리지 않게 함 */
    void renew() {
        long now = System.nanoTime();
        held.forEach((id, session) -> {
            if (now - session.entered > IDLE && Bukkit.getPlayer(id) == null) release(id);
        });
        List<UUID> all = new ArrayList<>(held.keySet());
        for (int from = 0; from < all.size(); from += 200) {
            List<UUID> part = all.subList(from, Math.min(all.size(), from + 200));
            network.redis().script(RENEW, part.stream().map(this::key).toList(), network.instance, String.valueOf(LIFE)).thenAccept(answer -> {
                for (Object index : (List<?>) answer) {
                    UUID lost = part.get((int) (long) (Long) index - 1);
                    if (held.remove(lost) == null || Bukkit.getPlayer(lost) == null) continue;
                    network.plugin.getLogger().warning("다른 서버가 " + lost + "의 데이터를 쓰고 있어 이 서버에서 내보냅니다. 이 서버의 네트워크가 오래 끊겼을 수 있습니다.");
                    handing.put(lost, new CompletableFuture<>());
                    kick(lost);
                }
            });
        }
    }

    /** 모든 플러그인이 저장을 마친 뒤 */
    void stop() {
        for (UUID id : Set.copyOf(held.keySet())) release(id);
        savers.clear();
    }

    // ---- 넘긴 뒤에는 아무것도 바꾸지 못하게 함 ----
    private void freeze(Player player, Cancellable event) {
        if (!handing.isEmpty() && handing.containsKey(player.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) { freeze(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) { freeze(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) { freeze(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwap(PlayerSwapHandItemsEvent event) { freeze(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onConsume(PlayerItemConsumeEvent event) { freeze(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) { freeze(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) { freeze(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent event) { freeze(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onOpen(InventoryOpenEvent event) { if (event.getPlayer() instanceof Player player) freeze(player, event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) { if (event.getWhoClicked() instanceof Player player) freeze(player, event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) { if (event.getWhoClicked() instanceof Player player) freeze(player, event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPickup(EntityPickupItemEvent event) { if (event.getEntity() instanceof Player player) freeze(player, event); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) freeze(player, event);
        if (event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Player player) freeze(player, event);
    }
}
