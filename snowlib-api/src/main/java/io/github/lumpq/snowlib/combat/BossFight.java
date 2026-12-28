package io.github.lumpq.snowlib.combat;

import io.github.lumpq.snowlib.event.EventSubscription;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.math.Weighted;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 체력에 따라 단계가 바뀌고, 패턴을 골라 쓰는 보스전입니다.
 *
 * <pre>{@code
 * BossFight.of(plugin, boss)
 *         .bar("<red>화염 군주", BarColor.RED)
 *         .rest(Duration.ofSeconds(2))                               // 패턴 사이의 쉬는 시간
 *         .pattern("베기", 5, Duration.ofSeconds(3), fight -> swing(fight))
 *         .phase(50, phase -> phase                                    // 체력 50% 이하
 *                 .enter(fight -> fight.say("<red>이제 진심이다!"))
 *                 .pattern("운석", 3, Duration.ofSeconds(8), fight -> meteor(fight)))
 *         .enrage(Duration.ofMinutes(5), fight -> Combat.modify(fight.boss(), Modifier.DEALT, 100, Duration.ofHours(1)))
 *         .onDefeat((fight, damage) -> reward(damage))              // 많이 때린 순서의 피해량
 *         .start();
 * }</pre>
 *
 * <p>단계에 들어가면 그 단계의 패턴이 이전 패턴에 더해집니다. 모두 사라지면 {@link #onReset}이 실행됩니다.
 */
public final class BossFight {
    private record Pattern(String name, double weight, long cooldown, Predicate<BossFight> when, Consumer<BossFight> action) {}

    private final Plugin plugin;
    private final LivingEntity boss;
    private final List<Phase> phases = new ArrayList<>();
    private final Phase base = new Phase(101);
    private final Map<String, Long> ready = new HashMap<>();
    private BossBar bar;
    private double arena = 40;
    private long rest = 40;
    private long enrage = Long.MAX_VALUE;
    private Consumer<BossFight> enraged = fight -> {};
    private BiConsumer<BossFight, Map<UUID, Double>> defeat = (fight, damage) -> {};
    private Consumer<BossFight> reset = fight -> {};
    private int current;
    private long ticks;
    private long next;
    private long empty;
    private boolean angry;
    private String last;
    private SnowTask task;
    private EventSubscription death;

    private BossFight(Plugin plugin, LivingEntity boss) {
        this.plugin = plugin;
        this.boss = boss;
    }

    /**
     * 보스전을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param boss 이미 소환한 보스
     * @return 시작 전의 보스전
     */
    public static BossFight of(Plugin plugin, LivingEntity boss) { return new BossFight(plugin, boss); }

    // ---- 설정 ----
    /**
     * 주변 플레이어에게 체력을 보스바로 보여 줍니다.
     *
     * @param mini MiniMessage 이름
     * @param color 색
     * @return 이 보스전
     */
    public BossFight bar(String mini, BarColor color) {
        if (bar != null) bar.removeAll();
        bar = Bukkit.createBossBar(SnowText.of(mini).legacy(), color, BarStyle.SEGMENTED_10);
        return this;
    }

    /**
     * 참여한 것으로 볼 거리를 정합니다. 기본값은 40입니다.
     *
     * @param radius 보스에서의 거리
     * @return 이 보스전
     */
    public BossFight arena(double radius) {
        arena = radius;
        return this;
    }

    /**
     * 패턴을 쓴 뒤 다음 패턴까지의 시간을 정합니다. 기본값은 2초입니다.
     *
     * @param time 쉬는 시간
     * @return 이 보스전
     */
    public BossFight rest(Duration time) {
        rest = Math.max(1, time.toMillis() / 50);
        return this;
    }

    /**
     * 모든 단계에서 쓰는 패턴을 추가합니다.
     *
     * @param name 이름. 같은 이름은 바로 이어서 쓰지 않음
     * @param weight 자주 쓰는 정도
     * @param cooldown 다시 쓸 때까지의 시간
     * @param action 할 일
     * @return 이 보스전
     */
    public BossFight pattern(String name, double weight, Duration cooldown, Consumer<BossFight> action) { return pattern(name, weight, cooldown, fight -> true, action); }

    /**
     * 조건이 맞을 때만 쓰는 패턴을 추가합니다.
     *
     * @param name 이름
     * @param weight 자주 쓰는 정도
     * @param cooldown 다시 쓸 때까지의 시간
     * @param when 쓸 수 있는 조건
     * @param action 할 일
     * @return 이 보스전
     */
    public BossFight pattern(String name, double weight, Duration cooldown, Predicate<BossFight> when, Consumer<BossFight> action) {
        base.patterns.add(new Pattern(name, weight, cooldown.toMillis() / 50, when, action));
        return this;
    }

    /**
     * 체력이 줄면 시작하는 단계를 추가합니다.
     *
     * @param percent 시작할 체력(퍼센트)
     * @param setup 단계를 채울 함수
     * @return 이 보스전
     */
    public BossFight phase(double percent, Consumer<Phase> setup) {
        Phase phase = new Phase(percent);
        setup.accept(phase);
        phases.add(phase);
        phases.sort(Comparator.comparingDouble((Phase each) -> each.percent).reversed());
        return this;
    }

    /**
     * 시간을 넘기면 한 번 실행합니다.
     *
     * @param time 제한 시간
     * @param action 할 일
     * @return 이 보스전
     */
    public BossFight enrage(Duration time, Consumer<BossFight> action) {
        enrage = time.toMillis() / 50;
        enraged = action;
        return this;
    }

    /**
     * 보스를 잡으면 실행합니다.
     *
     * @param action 보스전과 공격자마다의 피해량(많은 순서)을 받을 작업
     * @return 이 보스전
     */
    public BossFight onDefeat(BiConsumer<BossFight, Map<UUID, Double>> action) {
        defeat = action;
        return this;
    }

    /**
     * 참여한 플레이어가 10초 동안 아무도 없거나 보스가 사라지면 실행합니다. 보통 보스를 없애거나 체력을 되돌립니다.
     *
     * @param action 할 일
     * @return 이 보스전
     */
    public BossFight onReset(Consumer<BossFight> action) {
        reset = action;
        return this;
    }

    // ---- 진행 ----
    /**
     * 시작합니다.
     *
     * @return 이 보스전
     */
    public BossFight start() {
        next = rest;
        death = SnowEvents.on(plugin, EntityDeathEvent.class).filter(event -> event.getEntity().equals(boss)).handle(event -> {
            Map<UUID, Double> damage = Combat.contributions(boss);
            stop();
            defeat.accept(this, damage);
        });
        task = SnowScheduler.of(plugin).entity(boss).runTimer(1, 2, timer -> tick());
        return this;
    }

    private void tick() {
        ticks += 2;
        if (boss.isDead()) return; // 죽음 이벤트에서 처리함
        List<Player> players = players();
        empty = players.isEmpty() ? empty + 2 : 0;
        if (!boss.isValid() || empty >= 200) {
            stop();
            reset.accept(this);
            return;
        }
        double health = Combat.healthRatio(boss);
        if (bar != null) {
            bar.setProgress(health);
            for (Player player : List.copyOf(bar.getPlayers())) if (!players.contains(player)) bar.removePlayer(player);
            players.forEach(bar::addPlayer);
        }
        while (current < phases.size() && health * 100 <= phases.get(current).percent) {
            Phase phase = phases.get(current++);
            next = Math.max(next, ticks + rest);
            phase.enter.accept(this);
        }
        if (!angry && ticks >= enrage) {
            angry = true;
            enraged.accept(this);
        }
        if (ticks < next || players.isEmpty() || Combat.controlled(boss, Control.STUN)) return;
        Weighted<Pattern> choices = Weighted.of();
        List<Pattern> all = new ArrayList<>(base.patterns);
        for (int i = 0; i < current; i++) all.addAll(phases.get(i).patterns);
        for (Pattern pattern : all) if (ready.getOrDefault(pattern.name(), 0L) <= ticks && pattern.when().test(this)) choices.add(pattern, pattern.weight());
        Pattern chosen = choices.pick(pattern -> !pattern.name().equals(last));
        if (chosen == null) chosen = choices.pick();
        if (chosen == null) return;
        last = chosen.name();
        next = ticks + rest;
        ready.put(chosen.name(), ticks + chosen.cooldown());
        chosen.action().accept(this);
    }

    /** 보상이나 초기화 없이 끝냅니다. 보스는 그대로 남습니다. */
    public void stop() {
        if (task != null) task.cancel();
        if (death != null) death.unsubscribe();
        if (bar != null) bar.removeAll();
    }

    /**
     * 다음 패턴을 늦춥니다. 오래 걸리는 패턴 안에서 부르세요.
     *
     * @param time 지금부터 쉴 시간
     */
    public void pause(Duration time) { next = Math.max(next, ticks + time.toMillis() / 50); }

    // ---- 정보 ----
    /** {@return 보스} */
    public LivingEntity boss() { return boss; }

    /** {@return 소유 플러그인} */
    public Plugin plugin() { return plugin; }

    /** {@return 보스의 위치} */
    public Location at() { return boss.getLocation(); }

    /** {@return 들어간 단계의 수. 처음에는 0} */
    public int phase() { return current; }

    /** {@return 시작한 뒤 지난 시간} */
    public Duration elapsed() { return Duration.ofMillis(ticks * 50); }

    /** {@return 진행 중인지} */
    public boolean running() { return task != null && !task.isCancelled(); }

    /**
     * 참여한 플레이어를 찾습니다.
     *
     * @return 보스전 거리 안에 살아 있는 서바이벌과 모험 모드의 플레이어
     */
    public List<Player> players() {
        List<Player> result = new ArrayList<>();
        for (Player player : boss.getWorld().getPlayers()) {
            if (!player.isDead() && (player.getGameMode() == org.bukkit.GameMode.SURVIVAL || player.getGameMode() == org.bukkit.GameMode.ADVENTURE)
                    && player.getLocation().distanceSquared(boss.getLocation()) <= arena * arena) result.add(player);
        }
        return result;
    }

    /**
     * 참여한 플레이어 중 한 명을 무작위로 고릅니다.
     *
     * @return 고른 플레이어; 없으면 {@code null}
     */
    public Player randomPlayer() {
        List<Player> players = players();
        return players.isEmpty() ? null : io.github.lumpq.snowlib.math.Chance.pick(players);
    }

    /**
     * 참여한 플레이어 모두에게 글을 보냅니다.
     *
     * @param mini MiniMessage 글
     */
    public void say(String mini) {
        SnowText text = SnowText.of(mini);
        players().forEach(text::send);
    }

    /** 체력으로 시작하는 단계 하나입니다. */
    public static final class Phase {
        private final double percent;
        private final List<Pattern> patterns = new ArrayList<>();
        private Consumer<BossFight> enter = fight -> {};

        private Phase(double percent) {
            this.percent = percent;
        }

        /**
         * 단계가 시작될 때 실행합니다.
         *
         * @param action 할 일
         * @return 이 단계
         */
        public Phase enter(Consumer<BossFight> action) {
            enter = action;
            return this;
        }

        /**
         * 이 단계부터 쓰는 패턴을 추가합니다.
         *
         * @param name 이름
         * @param weight 자주 쓰는 정도
         * @param cooldown 다시 쓸 때까지의 시간
         * @param action 할 일
         * @return 이 단계
         */
        public Phase pattern(String name, double weight, Duration cooldown, Consumer<BossFight> action) {
            patterns.add(new Pattern(name, weight, cooldown.toMillis() / 50, fight -> true, action));
            return this;
        }
    }
}
