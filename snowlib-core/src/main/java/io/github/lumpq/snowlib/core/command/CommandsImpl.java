package io.github.lumpq.snowlib.core.command;

import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.CommandContext;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.command.SenderType;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.PermissionDefault;

import java.time.Duration;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

@SuppressWarnings("unused")
public final class CommandsImpl implements Commands {
    private final String name;
    private final Map<String, CommandsImpl> subs = new LinkedHashMap<>();
    private final List<Argument<?>> arguments = new ArrayList<>();
    private final Set<String> flags = new LinkedHashSet<>();
    private final Set<SenderType> senders = EnumSet.noneOf(SenderType.class);
    private List<String> aliases = List.of();
    private String description = "";
    private String usage;
    private String permission;
    private PermissionDefault permissionDefault;
    private String permissionMessage = "&c권한이 없습니다.";
    private Predicate<CommandSender> requirement = s -> true;
    private String requirementMessage = "&c지금은 사용할 수 없습니다.";
    private Duration cooldown = Duration.ZERO;
    private String cooldownBypass;
    private Duration confirm = Duration.ZERO;
    private boolean async;
    private boolean broadcast;
    private boolean help = true;
    private Consumer<CommandContext> executor;
    private Function<CommandContext, List<String>> suggester = ctx -> List.of();
    private BiConsumer<CommandContext, Throwable> errorHandler;

    public CommandsImpl(String name) {
        this.name = name.toLowerCase(Locale.ROOT);
    }

    @Override public Commands description(String v) { description = v; return this; }
    @Override public Commands usage(String v) { usage = v; return this; }
    @Override public Commands aliases(String... v) {
        aliases = Arrays.stream(v).map(a -> a.toLowerCase(Locale.ROOT)).toList();
        return this;
    }
    @Override public Commands permission(String node) { permission = node; return this; }
    @Override public Commands permission(String node, PermissionDefault def) {
        permission = node;
        permissionDefault = def;
        return this;
    }
    @Override public Commands permissionMessage(String v) { permissionMessage = v; return this; }
    @Override public Commands requires(Predicate<CommandSender> test, String message) {
        requirement = test;
        requirementMessage = message;
        return this;
    }
    @Override public Commands senders(SenderType... v) { senders.addAll(List.of(v)); return this; }
    @Override public Commands playerOnly() { return senders(SenderType.PLAYER); }
    @Override public Commands consoleOnly() { return senders(SenderType.CONSOLE); }
    @Override public Commands flag(String v) { flags.add(v); return this; }
    @Override public Commands cooldown(Duration v) { cooldown = v; return this; }
    @Override public Commands cooldown(Duration v, String bypass) { cooldownBypass = bypass; return cooldown(v); }
    @Override public Commands confirm(Duration v) { confirm = v; return this; }
    @Override public Commands async() { async = true; return this; }
    @Override public Commands broadcastToOps() { broadcast = true; return this; }
    @Override public Commands noHelp() { help = false; return this; }
    @Override public Commands executes(Consumer<CommandContext> v) { executor = v; return this; }
    @Override public Commands suggests(Function<CommandContext, List<String>> v) { suggester = v; return this; }
    @Override public Commands onError(BiConsumer<CommandContext, Throwable> v) { errorHandler = v; return this; }

    @Override
    public Commands argument(Argument<?> argument) {
        if (!arguments.isEmpty()) {
            Argument<?> last = arguments.getLast();
            if (last.width() == 0 || (last.isOptional() && !argument.isOptional())) {
                throw new IllegalStateException("인자 순서가 잘못됨: " + argument.name());
            }
        }
        arguments.add(argument);
        return this;
    }

    @Override
    public Commands sub(String name, Consumer<Commands> setup) {
        CommandsImpl sub = new CommandsImpl(name);
        setup.accept(sub);
        subs.put(sub.name, sub);
        return this;
    }

    public CommandsImpl findSub(String input) {
        String key = input.toLowerCase(Locale.ROOT);
        CommandsImpl direct = subs.get(key);
        if (direct != null) return direct;
        return subs.values().stream().filter(s -> s.aliases.contains(key)).findFirst().orElse(null);
    }

    @Override public String name() { return name; }
    public String description() { return description; }
    public String usage() { return usage; }
    public List<String> aliases() { return aliases; }
    public Collection<CommandsImpl> subs() { return subs.values(); }
    public List<Argument<?>> arguments() { return arguments; }
    public Set<String> flags() { return flags; }
    public Set<SenderType> senderTypes() { return senders; }
    public String permission() { return permission; }
    public PermissionDefault permissionDefault() { return permissionDefault; }
    public String permissionMessage() { return permissionMessage; }
    public Predicate<CommandSender> requirement() { return requirement; }
    public String requirementMessage() { return requirementMessage; }
    public Duration cooldown() { return cooldown; }
    public String cooldownBypass() { return cooldownBypass; }
    public Duration confirm() { return confirm; }
    public boolean isAsync() { return async; }
    public boolean isBroadcast() { return broadcast; }
    public boolean hasHelp() { return help; }
    public Consumer<CommandContext> executor() { return executor; }
    public Function<CommandContext, List<String>> suggester() { return suggester; }
    public BiConsumer<CommandContext, Throwable> errorHandler() { return errorHandler; }
}
