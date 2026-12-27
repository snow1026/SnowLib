package io.github.lumpq.snowlib.core.action;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

/**
 * 액션 목록을 위에서부터 실행함. if·else·end로 나누고, require로 멈추고, delay로 미룸.
 *
 * <p>실행 위치 말고는 상태가 없어서, 미룬 뒤에도 같은 자리에서 그대로 이어갈 수 있음.
 */
public final class ActionScript {
    private ActionScript() {}

    /** @param action 제어문이 아닌 줄을 실행함 */
    public static void run(List<String> lines, ActionContext context, BiConsumer<String, ActionContext> action) { run(lines, 0, context, action); }

    private static void run(List<String> lines, int start, ActionContext context, BiConsumer<String, ActionContext> action) {
        for (int i = start; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            String word = word(line);
            String rest = line.substring(word.length()).trim();
            switch (word.toLowerCase(Locale.ROOT)) {
                case "if" -> {
                    if (!Conditions.test(rest, context)) i = skip(lines, i, true);
                }
                case "else" -> i = skip(lines, i, false); // 앞의 if가 참이어서 여기까지 옴
                case "end" -> {}
                case "stop" -> { return; }
                case "require" -> {
                    if (!Conditions.test(rest, context)) return;
                }
                case "delay" -> {
                    later(lines, i + 1, ticks(rest, context), context, action);
                    return;
                }
                default -> action.accept(line, context);
            }
        }
    }

    private static void later(List<String> lines, int next, long ticks, ActionContext context, BiConsumer<String, ActionContext> action) {
        Player player = context.player();
        Entity entity = player != null ? player : context.self();
        if (entity == null || next >= lines.size()) return;
        SnowScheduler.of(SnowImpl.get().library()).entity(entity).runLater(Math.max(1, ticks), () -> {
            if (player == null || player.isOnline()) run(lines, next, context, action);
        });
    }

    /** 짝이 되는 else(stopAtElse일 때)나 end의 줄 번호. 없으면 끝까지 건너뜀 */
    private static int skip(List<String> lines, int from, boolean stopAtElse) {
        int depth = 0;
        for (int i = from + 1; i < lines.size(); i++) {
            switch (word(lines.get(i).trim()).toLowerCase(Locale.ROOT)) {
                case "if" -> depth++;
                case "else" -> {
                    if (depth == 0 && stopAtElse) return i;
                }
                case "end" -> {
                    if (depth-- == 0) return i;
                }
                default -> {}
            }
        }
        return lines.size();
    }

    private static String word(String line) {
        int space = line.indexOf(' ');
        return space < 0 ? line : line.substring(0, space);
    }

    static long ticks(String text, ActionContext context) {
        try {
            return duration(text).toMillis() / 50;
        } catch (IllegalArgumentException e) {
            context.owner().getLogger().warning(e.getMessage());
            return 0;
        }
    }

    /** 2, 0.5, 0.5s, 1m30s */
    public static Duration duration(String text) {
        String value = text.trim();
        if (value.matches("\\d+(\\.\\d+)?s?")) return Duration.ofMillis(Math.round(Double.parseDouble(value.replace("s", "")) * 1000));
        try {
            return Arguments.duration("value").parser().apply(null, value);
        } catch (CommandException e) {
            throw new IllegalArgumentException("시간은 초 단위 숫자나 1m30s 형식이어야 합니다: " + text);
        }
    }
}
