package io.github.lumpq.snowlib.core.command;

import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.CommandContext;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

@SuppressWarnings("unused")
public final class CommandEngine {
    private record Key(CommandsImpl node, String sender) {}
    private record Pending(String input, long until) {}

    private final Plugin owner;
    private final SnowScheduler scheduler;
    private final CommandsImpl root;
    private final Map<Key, Long> cooldowns = new ConcurrentHashMap<>();
    private final Map<Key, Pending> pending = new ConcurrentHashMap<>();

    CommandEngine(Plugin owner, SnowScheduler scheduler, CommandsImpl root) {
        this.owner = owner;
        this.scheduler = scheduler;
        this.root = root;
    }

    void execute(CommandSender sender, String label, String[] input) {
        CommandsImpl node = root;
        StringBuilder path = new StringBuilder(label);
        int index = 0;
        String denied = check(node, sender);
        while (denied == null && index < input.length && node.findSub(input[index]) != null) {
            node = node.findSub(input[index++]);
            path.append(" ").append(node.name());
            denied = check(node, sender);
        }
        String[] rest = Arrays.copyOfRange(input, index, input.length);
        Set<String> flags = new HashSet<>();
        List<String> tokens = new ArrayList<>();
        for (String token : rest) {
            if (token.startsWith("-") && node.flags().contains(token.substring(1))) {
                flags.add(token.substring(1));
            } else {
                tokens.add(token);
            }
        }
        Map<String, Object> values = new HashMap<>();
        CommandContext context = new CommandContext(sender, label,
                tokens.toArray(String[]::new), values, flags, null);
        if (denied != null) {
            context.reply(denied);
            return;
        }
        boolean wantsHelp = node.hasHelp() && !tokens.isEmpty() && tokens.getFirst().equalsIgnoreCase("help");
        if (wantsHelp || node.executor() == null) {
            sendHelp(context, node, path.toString());
            return;
        }
        try {
            if (!parse(node, sender, tokens, values)) {
                context.reply("&c사용법: " + usage(node, path.toString()));
                return;
            }
            Key key = new Key(node, sender.getName());
            if (!ready(node, key, context) || !confirmed(node, key, context, String.join(" ", input))) {
                return;
            }
            if (!node.cooldown().isZero()) {
                cooldowns.put(key, SnowTime.now() + node.cooldown().toMillis());
            }
            if (node.isBroadcast()) {
                Command.broadcastCommandMessage(sender, "/" + label + " " + String.join(" ", input), false);
            }
            CommandsImpl target = node;
            if (node.isAsync()) {
                scheduler.async().run(() -> run(target, context));
            } else {
                run(target, context);
            }
        } catch (CommandException e) {
            context.reply("&c" + e.getMessage());
        }
    }

    List<String> complete(CommandSender sender, String label, String[] input, Location target) {
        if (input.length == 0 || check(root, sender) != null) return List.of();
        CommandsImpl node = root;
        int index = 0;
        while (index < input.length - 1 && node.findSub(input[index]) != null) {
            node = node.findSub(input[index++]);
            if (check(node, sender) != null) return List.of();
        }
        String typed = input[input.length - 1].toLowerCase(Locale.ROOT);
        Set<String> flags = new HashSet<>();
        List<String> previous = new ArrayList<>();
        for (int i = index; i < input.length - 1; i++) {
            if (input[i].startsWith("-") && node.flags().contains(input[i].substring(1))) {
                flags.add(input[i].substring(1));
            } else {
                previous.add(input[i]);
            }
        }
        CommandContext context = new CommandContext(sender, label,
                previous.toArray(String[]::new), Map.of(), flags, target);
        List<String> result = new ArrayList<>(node.suggester().apply(context));
        if (previous.isEmpty()) {
            node.subs().stream().filter(s -> check(s, sender) == null).forEach(s -> result.add(s.name()));
        }
        int position = 0;
        for (Argument<?> argument : node.arguments()) {
            if (argument.width() == 0 || previous.size() < position + argument.width()) {
                result.addAll(argument.suggester().apply(context));
                break;
            }
            position += argument.width();
        }
        if (typed.startsWith("-")) {
            node.flags().forEach(f -> result.add("-" + f));
        }
        return result.stream()
                .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(typed))
                .distinct()
                .toList();
    }

    String check(CommandsImpl node, CommandSender sender) {
        if (node.permission() != null && !sender.hasPermission(node.permission())) {
            return node.permissionMessage();
        }
        if (!node.senderTypes().isEmpty()
                && node.senderTypes().stream().noneMatch(t -> t.matches(sender))) {
            return "&c이 실행 환경에서는 사용할 수 없습니다.";
        }
        return node.requirement().test(sender) ? null : node.requirementMessage();
    }

    private boolean parse(CommandsImpl node, CommandSender sender, List<String> tokens, Map<String, Object> values) {
        int position = 0;
        for (Argument<?> argument : node.arguments()) {
            int width = argument.width() == 0 ? Math.max(1, tokens.size() - position) : argument.width();
            if (position + width > tokens.size()) {
                if (!argument.isOptional() || position < tokens.size()) return false;
                if (argument.fallback() != null) {
                    values.put(argument.name(), argument.fallback().apply(sender));
                }
                continue;
            }
            String raw = String.join(" ", tokens.subList(position, position + width));
            values.put(argument.name(), argument.parser().apply(sender, raw));
            position += width;
        }
        // 인자를 선언하지 않은 커맨드는 자유 입력 허용
        return node.arguments().isEmpty() || position == tokens.size();
    }

    private boolean ready(CommandsImpl node, Key key, CommandContext context) {
        if (node.cooldownBypass() != null && context.sender().hasPermission(node.cooldownBypass())) {
            return true;
        }
        long left = cooldowns.getOrDefault(key, 0L) - SnowTime.now();
        if (left <= 0) return true;
        context.reply("&c" + (left + 999) / 1000 + "초 후에 다시 사용할 수 있습니다.");
        return false;
    }

    private boolean confirmed(CommandsImpl node, Key key, CommandContext context, String input) {
        if (node.confirm().isZero()) return true;
        long now = SnowTime.now();
        Pending last = pending.remove(key);
        if (last != null && last.input().equals(input) && last.until() > now) return true;
        pending.put(key, new Pending(input, now + node.confirm().toMillis()));
        context.reply("&e확인하려면 " + node.confirm().toSeconds() + "초 안에 같은 명령어를 다시 입력하세요.");
        return false;
    }

    private void run(CommandsImpl node, CommandContext context) {
        try (Perf.Span ignored = PerfImpl.span("command", "/" + context.label())) {
            node.executor().accept(context);
        } catch (CommandException e) {
            context.reply("&c" + e.getMessage());
        } catch (Exception e) {
            if (node.errorHandler() != null) {
                node.errorHandler().accept(context, e);
            } else {
                owner.getLogger().log(Level.SEVERE, "커맨드 오류: /" + context.label(), e);
                context.reply("&c명령어 실행 중 오류가 발생했습니다.");
            }
        }
    }

    private void sendHelp(CommandContext context, CommandsImpl node, String path) {
        context.reply("&b/" + path + " &7" + node.description());
        if (node.executor() != null) {
            context.reply("&f" + usage(node, path));
        }
        for (CommandsImpl sub : node.subs()) {
            if (check(sub, context.sender()) == null) {
                context.reply("&f" + usage(sub, path + " " + sub.name()) + " &7" + sub.description());
            }
        }
    }

    private String usage(CommandsImpl node, String path) {
        if (node.usage() != null) return node.usage();
        StringBuilder text = new StringBuilder("/" + path);
        for (Argument<?> a : node.arguments()) {
            text.append(a.isOptional() ? " [" + a.name() + "]" : " <" + a.name() + ">");
        }
        node.flags().forEach(f -> text.append(" [-").append(f).append(']'));
        return text.toString();
    }
}
