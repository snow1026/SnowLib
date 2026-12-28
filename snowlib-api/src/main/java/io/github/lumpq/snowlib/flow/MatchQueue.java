package io.github.lumpq.snowlib.flow;

import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;

/**
 * 함께 할 사람을 모으는 대기열입니다. 파티를 나누지 않고, 실력이 비슷한 사람끼리 묶을 수 있습니다.
 *
 * <pre>{@code
 * MatchQueue duel = MatchQueue.of(plugin, 2, 1)                  // 두 팀, 한 팀에 한 명
 *         .rating(player -> ratings.get(player), 100, 20)         // 100점 차이까지, 1초마다 20점씩 넓힘
 *         .onMatch(teams -> startDuel(teams.get(0), teams.get(1)));
 * duel.join(List.of(player));
 * }</pre>
 */
public final class MatchQueue {
    private record Party(List<Player> players, double rating, long joined) {}

    private final Plugin plugin;
    private final int teams;
    private final int size;
    private final List<Party> waiting = new ArrayList<>();
    private ToDoubleFunction<Player> rating;
    private double gap;
    private double widen;
    private Consumer<List<List<Player>>> match = found -> {};
    private final SnowTask task;

    private MatchQueue(Plugin plugin, int teams, int size) {
        if (teams < 1 || size < 1) throw new IllegalArgumentException("팀과 인원은 1 이상이어야 합니다.");
        this.plugin = plugin;
        this.teams = teams;
        this.size = size;
        SnowEvents.on(plugin, PlayerQuitEvent.class).handle(event -> leave(event.getPlayer()));
        task = SnowScheduler.of(plugin).global().runTimer(20, 20, timer -> tick());
    }

    /**
     * 대기열을 만듭니다. 플러그인이 꺼지면 함께 사라집니다.
     *
     * @param plugin 소유 플러그인
     * @param teams 팀의 수
     * @param size 한 팀의 인원
     * @return 새 대기열
     */
    public static MatchQueue of(Plugin plugin, int teams, int size) { return new MatchQueue(plugin, teams, size); }

    /**
     * 실력이 비슷한 사람끼리 묶습니다. 파티는 평균 점수를 씁니다.
     *
     * @param score 점수를 읽을 함수. 대기열에 들어올 때 한 번 부름
     * @param allowed 처음에 허용할 점수 차이
     * @param perSecond 가장 오래 기다린 사람의 1초마다 넓힐 차이
     * @return 이 대기열
     */
    public MatchQueue rating(ToDoubleFunction<Player> score, double allowed, double perSecond) {
        rating = score;
        gap = allowed;
        widen = perSecond;
        return this;
    }

    /**
     * 사람이 모이면 실행합니다. 모인 사람은 대기열에서 빠진 상태입니다.
     *
     * @param action 팀마다의 플레이어를 받을 작업. 전역 스레드에서 실행
     * @return 이 대기열
     */
    public MatchQueue onMatch(Consumer<List<List<Player>>> action) {
        match = action;
        return this;
    }

    /**
     * 함께 들어갑니다. 항상 같은 팀이 됩니다.
     *
     * @param players 한 팀의 인원보다 많지 않은 플레이어
     * @return 들어갔으면 {@code true}; 너무 많거나 이미 기다리는 사람이 있으면 {@code false}
     */
    public synchronized boolean join(Collection<Player> players) {
        if (players.isEmpty() || players.size() > size || players.stream().anyMatch(this::waiting)) return false;
        waiting.add(new Party(List.copyOf(players), rating == null ? 0 : players.stream().mapToDouble(rating).average().orElse(0), SnowTime.now()));
        return true;
    }

    /**
     * 나갑니다. 함께 들어온 사람도 모두 나갑니다.
     *
     * @param player 플레이어
     * @return 기다리고 있었으면 {@code true}
     */
    public synchronized boolean leave(Player player) { return waiting.removeIf(party -> party.players().contains(player)); }

    /**
     * 기다리는 중인지 확인합니다.
     *
     * @param player 플레이어
     * @return 기다리면 {@code true}
     */
    public synchronized boolean waiting(Player player) { return waiting.stream().anyMatch(party -> party.players().contains(player)); }

    /** {@return 기다리는 사람 수} */
    public synchronized int count() { return waiting.stream().mapToInt(party -> party.players().size()).sum(); }

    /**
     * 기다린 시간을 구합니다.
     *
     * @param player 플레이어
     * @return 기다린 시간; 기다리지 않으면 0
     */
    public synchronized Duration elapsed(Player player) {
        return waiting.stream().filter(party -> party.players().contains(player)).findFirst().map(party -> Duration.ofMillis(SnowTime.now() - party.joined())).orElse(Duration.ZERO);
    }

    private void tick() {
        while (true) {
            List<List<Player>> found = search();
            if (found == null) return;
            match.accept(found);
        }
    }

    /** 오래 기다린 파티부터 기준으로 삼아 팀을 채워 봄 */
    private synchronized List<List<Player>> search() {
        for (Party anchor : List.copyOf(waiting)) {
            double allowed = rating == null ? Double.MAX_VALUE : gap + widen * (SnowTime.now() - anchor.joined()) / 1000.0;
            List<Party> candidates = new ArrayList<>(waiting.stream().filter(party -> party != anchor && Math.abs(party.rating() - anchor.rating()) <= allowed)
                    .sorted(Comparator.comparingInt((Party party) -> -party.players().size()).thenComparingLong(Party::joined)).toList());
            candidates.addFirst(anchor);
            List<List<Player>> result = new ArrayList<>();
            for (int i = 0; i < teams; i++) result.add(new ArrayList<>());
            List<Party> used = new ArrayList<>();
            for (Party party : candidates) { // 큰 파티부터 빈자리가 가장 많은 팀에
                List<Player> team = result.stream().min(Comparator.comparingInt(List::size)).orElseThrow();
                if (team.size() + party.players().size() > size) continue;
                team.addAll(party.players());
                used.add(party);
            }
            if (result.stream().allMatch(team -> team.size() == size)) {
                waiting.removeAll(used);
                return result;
            }
        }
        return null;
    }

    /** 모두 내보내고 멈춥니다. */
    public synchronized void close() {
        task.cancel();
        waiting.clear();
    }
}
