package io.github.lumpq.snowlib.core.command;

import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.CommandContext;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Suggestions;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;

import java.util.*;

final class CommandCompleter {
    private CommandCompleter() {}

    static List<String> complete(CommandEngine engine, CommandsImpl root, CommandSender sender, String label, String[] input, Location target) {
        if (input.length == 0 || engine.check(root, sender) != null) return List.of();
        CommandsImpl node = root;
        int index = 0;
        while (index < input.length - 1 && node.findSub(input[index]) != null) {
            node = node.findSub(input[index++]);
            if (engine.check(node, sender) != null) return List.of();
        }
        String typed = input[input.length - 1];
        Set<String> flags = new HashSet<>();
        List<String> previous = new ArrayList<>();
        for (int i = index; i < input.length - 1; i++) {
            if (input[i].startsWith("-") && node.flags().contains(input[i].substring(1))) {
                flags.add(input[i].substring(1));
            } else {
                previous.add(input[i]);
            }
        }
        Map<String, Object> values = new HashMap<>();
        CommandContext context = new CommandContext(sender, label,
                previous.toArray(String[]::new), values, flags, target);

        List<String> result = new ArrayList<>(node.suggester().apply(context));
        if (previous.isEmpty()) {
            for (CommandsImpl sub : node.subs()) {
                if (engine.check(sub, sender) == null) result.add(sub.name());
            }
        }
        int position = 0;
        for (Argument<?> argument : node.arguments()) {
            if (argument.width() == 0 || previous.size() < position + argument.width()) {
                result.addAll(argument.suggester().apply(context));
                break;
            }
            try {
                String raw = String.join(" ", previous.subList(position, position + argument.width()));
                values.put(argument.name(), argument.parser().apply(sender, raw));
            } catch (CommandException ignored) {
                return List.of(); // 앞 인자가 잘못되면 후보 없음
            }
            position += argument.width();
        }
        if (typed.startsWith("-")) {
            node.flags().forEach(f -> result.add("-" + f));
        }
        return Suggestions.filter(result, typed);
    }
}
