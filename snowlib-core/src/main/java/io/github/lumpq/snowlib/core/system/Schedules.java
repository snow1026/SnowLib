package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.core.action.Conditions;
import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.core.content.Yaml;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 정해진 시각이나 간격마다 액션을 실행함 */
final class Schedules {
    /** @param run 서버에서 한 번, each는 접속한 플레이어마다 */
    record Definition(int every, List<LocalTime> at, Set<DayOfWeek> days, String condition, int minPlayers, List<String> run, List<String> each) {}

    private final Systems systems;
    private final Map<String, Long> next = new ConcurrentHashMap<>(); // every: 다음에 실행할 때(밀리초)
    final Store<Definition> store = new Store<>((name, section) -> parse(section), (id, schedule) -> next.remove(id), next::remove);
    private LocalDateTime last = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);

    Schedules(Systems systems) {
        this.systems = systems;
    }

    private static Definition parse(ConfigurationSection s) {
        List<LocalTime> at = new ArrayList<>();
        for (String time : Yaml.lines(s, "at")) {
            if (!time.matches("\\d{1,2}:\\d{2}")) throw new IllegalArgumentException("at은 \"18:30\" 형식이고 따옴표로 감싸야 합니다: " + time);
            at.add(LocalTime.parse(time.length() == 4 ? "0" + time : time));
        }
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String day : Yaml.lines(s, "days")) {
            days.add(Arrays.stream(DayOfWeek.values()).filter(value -> value.name().toLowerCase(Locale.ROOT).startsWith(day.toLowerCase(Locale.ROOT)) && day.length() >= 3).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("days는 mon, tue, wed, thu, fri, sat, sun입니다: " + day)));
        }
        int every = Yaml.ticks(s, "every", 0);
        if (every < 20 && at.isEmpty()) throw new IllegalArgumentException("every(1초 이상)나 at을 적으세요.");
        return new Definition(every, at, days, s.getString("if"), s.getInt("min-players"), Yaml.lines(s, "run"), Yaml.lines(s, "each"));
    }

    void start() { SnowScheduler.of(systems.plugin()).global().runTimer(20, 20, task -> tick()); }

    private void tick() {
        LocalDateTime minute = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        boolean turned = minute.isAfter(last);
        last = minute;
        long now = SnowTime.now();
        store.forEach((id, schedule) -> {
            if (!schedule.days().isEmpty() && !schedule.days().contains(minute.getDayOfWeek())) return;
            boolean due = turned && schedule.at().contains(minute.toLocalTime());
            if (schedule.every() > 0) {
                long period = schedule.every() * 50L;
                Long when = next.putIfAbsent(id, now + period);
                if (when != null && when <= now + 500) { // 틱의 오차로 1초씩 밀리지 않게 가까운 쪽에 맞춤
                    next.put(id, Math.max(when + period, now + 500)); // 서버가 멈췄다면 밀린 만큼 한꺼번에 하지 않음
                    due = true;
                }
            }
            if (due && Bukkit.getOnlinePlayers().size() >= schedule.minPlayers()) run(schedule, store.owner(id));
        });
    }

    private void run(Definition schedule, Plugin owner) {
        if (schedule.condition() == null || Conditions.test(schedule.condition(), new ActionContext(null, owner, null))) SnowRegistry.actions().run(schedule.run(), new ActionContext(null, owner, null));
        if (schedule.each().isEmpty()) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            SnowScheduler.of(systems.plugin()).runOwned(player, () -> {
                ActionContext context = new ActionContext(player, owner, null);
                if (schedule.condition() == null || Conditions.test(schedule.condition(), context)) SnowRegistry.actions().run(schedule.each(), context);
            });
        }
    }
}
