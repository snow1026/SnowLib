package io.github.lumpq.snowlib.core.input;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.hook.BedrockForms;
import io.github.lumpq.snowlib.core.platform.FormBridge;
import io.github.lumpq.snowlib.input.FormResult;
import io.github.lumpq.snowlib.input.SnowForm;
import io.github.lumpq.snowlib.input.SnowInput;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Level;

/** 채팅, 모루, 표지판, Dialog로 받은 글을 하나의 방식으로 처리함. 플레이어마다 입력은 하나뿐임 */
@SuppressWarnings({"deprecation", "UnstableApiUsage"})
public final class Inputs implements Listener {
    /** 기다리는 입력 하나 */
    private abstract static class Session {
        final Plugin plugin;
        final Player player;
        volatile String cancelWord; // 채팅으로 답을 받을 때만 있음
        Inventory anvil;
        Block sign;
        boolean closing; // 우리가 창을 닫거나 바꾸는 중이라 닫힘 이벤트를 취소로 보지 않음

        Session(Plugin plugin, Player player) {
            this.plugin = plugin;
            this.player = player;
        }

        /** 플레이어를 소유한 스레드에서 호출됨 */
        abstract void answer(String text);

        abstract void cancelled();
    }

    private final Plugin library;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final Set<Location> signs = ConcurrentHashMap.newKeySet();

    public Inputs(Plugin library) {
        this.library = library;
    }

    private SnowScheduler scheduler() { return SnowScheduler.of(library); }

    // ---- 시작과 끝 ----
    private void start(Session session, Duration timeout) {
        Session old = sessions.put(session.player.getUniqueId(), session);
        if (old != null) finish(old, null);
        scheduler().entity(session.player).runLater(Math.max(1, timeout.toMillis() / 50), () -> {
            if (sessions.remove(session.player.getUniqueId(), session)) finish(session, null);
        });
    }

    /** 이미 sessions에서 뺀 입력을 정리하고 결과를 넘김. text가 null이면 취소 */
    private void finish(Session session, String text) {
        scheduler().runOwned(session.player, () -> {
            closeScreen(session);
            try {
                if (text == null) session.cancelled();
                else session.answer(text);
            } catch (RuntimeException e) {
                session.plugin.getLogger().log(Level.SEVERE, "입력 결과 처리 오류", e);
            }
        });
    }

    private void closeScreen(Session session) {
        session.closing = true;
        if (session.anvil != null) {
            session.anvil.clear(); // 남겨 두면 안내용 종이가 인벤토리로 들어감
            if (session.player.getOpenInventory().getTopInventory().equals(session.anvil)) session.player.closeInventory();
            session.anvil = null;
        }
        if (session.sign != null) {
            Block block = session.sign;
            session.sign = null;
            scheduler().runOwned(block.getLocation(), () -> removeSign(block));
        }
    }

    private void removeSign(Block block) {
        if (signs.remove(block.getLocation()) && block.getState() instanceof Sign) block.setType(Material.AIR, false);
    }


    // ---- 글 하나 ----
    public CompletableFuture<Optional<String>> ask(SnowInput input, Player player) {
        CompletableFuture<Optional<String>> result = new CompletableFuture<>();
        scheduler().runOwned(player, () -> ask(input, player, input.initial(), null, result));
        return result;
    }

    private void ask(SnowInput input, Player player, String initial, String problem, CompletableFuture<Optional<String>> result) {
        SnowInput.Type type = input.type();
        FormBridge forms = SnowImpl.get().hooks().forms(player);
        if (type == SnowInput.Type.AUTO) type = forms != null ? SnowInput.Type.DIALOG : SnowInput.Type.ANVIL;
        if (type == SnowInput.Type.DIALOG && forms == null) type = SnowInput.Type.ANVIL;
        // Bedrock의 모루와 표지판은 글을 돌려주지 않는 경우가 있어 화면으로 바꿈
        if (forms instanceof BedrockForms && type != SnowInput.Type.CHAT) type = SnowInput.Type.DIALOG;
        Session session = new Session(input.plugin(), player) {
            @Override
            void answer(String text) {
                String value = text.strip();
                String wrong = value.length() > input.maxLength() ? "<red>" + input.maxLength() + "자까지 입력할 수 있습니다" : input.validator().apply(value);
                if (wrong == null) result.complete(Optional.of(value));
                else ask(input, player, value, wrong, result);
            }

            @Override
            void cancelled() { result.complete(Optional.empty()); }
        };
        start(session, input.timeout());
        String title = problem == null ? input.prompt() : problem;
        switch (type) {
            case ANVIL -> openAnvil(session, title, initial);
            case SIGN -> openSign(session, title, initial);
            case DIALOG -> openDialog(forms, session, new FormBridge.Screen(mini(input.prompt(), player), problem == null ? List.of() : List.of(mini(problem, player)),
                    List.of(new SnowForm.Text("value", "", initial, input.maxLength())), Map.of("value", ""), Map.of(), Map.of("value", cut(initial, input.maxLength())),
                    "확인", "취소", values -> submit(session, values.getOrDefault("value", "")), () -> submit(session, null)));
            default -> {
                SnowText.of(title).send(player);
                if (!input.cancelWord().isEmpty()) SnowText.of("<gray>그만두려면 <word>을(를) 입력하세요.").with("word", input.cancelWord()).send(player);
                session.cancelWord = input.cancelWord();
            }
        }
    }

    /** 화면에서 답을 보냈을 때. 이미 끝난 입력이면 무시함 */
    private void submit(Session session, String text) {
        if (sessions.remove(session.player.getUniqueId(), session)) finish(session, text);
    }

    private static String mini(String text, Player player) { return SnowText.of(text).build(player); }

    private static String cut(String text, int length) { return text.length() > length ? text.substring(0, length) : text; }

    // ---- 채팅 ----
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session == null || session.cancelWord == null) return; // 화면을 쓰는 입력 중의 채팅은 그대로 둠
        event.setCancelled(true);
        String text = event.getMessage();
        submit(session, text.strip().equalsIgnoreCase(session.cancelWord) ? null : text);
    }

    // ---- 모루 ----
    private void openAnvil(Session session, String title, String initial) {
        InventoryView view = SnowImpl.get().textAdapter().anvil(session.player, mini(title, session.player));
        session.anvil = view.getTopInventory();
        // 이름이 빈 종이는 재료 이름이 입력 칸에 보이므로 공백을 넣음
        session.anvil.setItem(0, SnowItem.of(Material.PAPER).name(SnowText.of("<value>").with("value", initial.isEmpty() ? " " : initial)).build());
        session.player.openInventory(view);
    }

    private Session anvil(Inventory inventory, UUID player) {
        Session session = sessions.get(player);
        return session != null && inventory.equals(session.anvil) ? session : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepare(PrepareAnvilEvent event) {
        if (anvil(event.getInventory(), event.getView().getPlayer().getUniqueId()) == null) return;
        String text = event.getView() instanceof AnvilView view ? view.getRenameText() : null;
        event.setResult(SnowItem.of(Material.LIME_DYE).name(SnowText.of("<green><value>").with("value", text == null || text.isBlank() ? "확인" : text))
                .lore("<gray>눌러서 확인").build());
        if (event.getView() instanceof AnvilView view) view.setRepairCost(0);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        Session session = anvil(event.getView().getTopInventory(), event.getWhoClicked().getUniqueId());
        if (session == null) return;
        event.setCancelled(true);
        if (event.getRawSlot() != 2 || !(event.getView() instanceof AnvilView view)) return;
        String text = view.getRenameText();
        // 클릭 이벤트 안에서는 창을 닫을 수 없음
        scheduler().entity(session.player).run(() -> submit(session, text == null ? "" : text));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (anvil(event.getView().getTopInventory(), event.getWhoClicked().getUniqueId()) != null) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        Session session = anvil(event.getInventory(), event.getPlayer().getUniqueId());
        if (session == null || session.closing) return;
        session.anvil.clear();
        session.anvil = null;
        submit(session, null);
    }

    // ---- 표지판 ----
    /** 편집 화면은 실제 표지판이 있어야 열리므로 근처 빈칸에 잠깐 놓음 */
    private void openSign(Session session, String title, String initial) {
        Player player = session.player;
        Block block = signPlace(player);
        if (block == null) {
            openAnvil(session, title, initial);
            return;
        }
        block.setType(Material.OAK_SIGN, false);
        signs.add(block.getLocation());
        session.sign = block;
        Sign sign = (Sign) block.getState();
        String plain = SnowText.of(title).plain(player);
        sign.getSide(Side.FRONT).setLine(0, initial);
        sign.getSide(Side.FRONT).setLine(1, "^^^^^^^^");
        sign.getSide(Side.FRONT).setLine(2, cut(plain, 15));
        sign.getSide(Side.FRONT).setLine(3, plain.length() > 15 ? cut(plain.substring(15), 15) : "");
        sign.update(true, false);
        // 표지판이 클라이언트에 전달된 뒤에 열어야 함
        scheduler().entity(player).runLater(2, () -> {
            if (sessions.get(player.getUniqueId()) == session && block.getState() instanceof Sign placed) player.openSign(placed, Side.FRONT);
        });
    }

    private Block signPlace(Player player) {
        Block eye = player.getEyeLocation().getBlock();
        for (int up : new int[] {4, 5, 3, 2, -4, -5}) {
            Block block = eye.getRelative(0, up, 0);
            if (block.getY() >= block.getWorld().getMinHeight() && block.getY() < block.getWorld().getMaxHeight() && block.getType().isAir()
                    && !signs.contains(block.getLocation())) return block;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSign(SignChangeEvent event) {
        if (!signs.contains(event.getBlock().getLocation())) return;
        event.setCancelled(true);
        Session session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null && event.getBlock().equals(session.sign)) {
            String text = event.getLine(0);
            submit(session, text == null || text.isBlank() ? null : text);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (signs.contains(event.getBlock().getLocation())) event.setCancelled(true);
    }

    // ---- 폼 ----
    public CompletableFuture<Optional<FormResult>> open(SnowForm form, Player player) {
        CompletableFuture<Optional<FormResult>> result = new CompletableFuture<>();
        Map<String, String> values = new HashMap<>();
        for (SnowForm.Field field : form.fields()) values.put(field.key(), initial(field));
        scheduler().runOwned(player, () -> open(form, player, values, null, result));
        return result;
    }

    private static String initial(SnowForm.Field field) {
        return switch (field) {
            case SnowForm.Text text -> cut(text.initial(), text.maxLength());
            case SnowForm.Number number -> number(number.initial());
            case SnowForm.Toggle toggle -> String.valueOf(toggle.initial());
            case SnowForm.Choice choice -> choice.options().keySet().iterator().next();
        };
    }

    /** 20.0 대신 20 */
    private static String number(double value) { return value == Math.rint(value) && Math.abs(value) < 1e15 ? String.valueOf((long) value) : String.valueOf(value); }

    private void open(SnowForm form, Player player, Map<String, String> values, String problem, CompletableFuture<Optional<FormResult>> result) {
        FormBridge forms = SnowImpl.get().hooks().forms(player);
        if (forms == null) {
            SnowText.of(form.title()).send(player);
            form.body().forEach(line -> SnowText.of(line).send(player));
            if (problem != null) SnowText.of(problem).send(player);
            askNext(form, player, new ArrayDeque<>(form.fields()), new HashMap<>(), result);
            return;
        }
        Session session = new Session(form.plugin(), player) {
            @Override
            void answer(String text) {}

            @Override
            void cancelled() { result.complete(Optional.empty()); }
        };
        start(session, form.timeout());
        Map<String, String> labels = new HashMap<>();
        Map<String, Map<String, String>> options = new HashMap<>();
        for (SnowForm.Field field : form.fields()) {
            labels.put(field.key(), mini(field.label(), player));
            if (!(field instanceof SnowForm.Choice choice)) continue;
            Map<String, String> texts = new HashMap<>();
            choice.options().forEach((id, text) -> texts.put(id, mini(text, player)));
            options.put(field.key(), texts);
        }
        List<String> body = new ArrayList<>();
        if (problem != null) body.add(mini(problem, player));
        form.body().forEach(line -> body.add(mini(line, player)));
        openDialog(forms, session, new FormBridge.Screen(mini(form.title(), player), body, form.fields(), labels, options, values,
                mini(form.submitLabel(), player), mini(form.cancelLabel(), player), answers -> {
            if (!sessions.remove(player.getUniqueId(), session)) return;
            Map<String, String> merged = new HashMap<>(values);
            answers.forEach((key, value) -> merged.put(key, normal(form, key, value)));
            scheduler().runOwned(player, () -> complete(form, player, merged, result));
        }, () -> submit(session, null)));
    }

    /** 클라이언트가 보낸 값은 믿지 않고 범위를 다시 맞춤 */
    private static String normal(SnowForm form, String key, String value) {
        SnowForm.Field field = form.fields().stream().filter(each -> each.key().equals(key)).findFirst().orElseThrow();
        return switch (field) {
            case SnowForm.Text text -> cut(value, text.maxLength());
            case SnowForm.Number number -> number(Math.clamp(Math.round(Double.parseDouble(value) * 1e4) / 1e4, number.min(), number.max()));
            case SnowForm.Toggle ignored -> String.valueOf(Boolean.parseBoolean(value));
            case SnowForm.Choice choice -> choice.options().containsKey(value) ? value : initial(choice);
        };
    }

    private void complete(SnowForm form, Player player, Map<String, String> values, CompletableFuture<Optional<FormResult>> result) {
        FormResult answers = new FormResult(values);
        String wrong;
        try {
            wrong = form.validator().apply(answers);
        } catch (RuntimeException e) {
            form.plugin().getLogger().log(Level.SEVERE, "폼 검사 오류", e);
            result.completeExceptionally(e);
            return;
        }
        if (wrong == null) result.complete(Optional.of(answers));
        else open(form, player, values, wrong, result);
    }

    private void openDialog(FormBridge forms, Session session, FormBridge.Screen screen) {
        try {
            forms.open(session.player, screen);
        } catch (RuntimeException | LinkageError e) {
            session.plugin.getLogger().log(Level.SEVERE, "Dialog를 열 수 없습니다.", e);
            submit(session, null);
        }
    }

    /** Dialog가 없는 서버에서는 항목을 채팅으로 하나씩 물어봄 */
    private void askNext(SnowForm form, Player player, Deque<SnowForm.Field> left, Map<String, String> values, CompletableFuture<Optional<FormResult>> result) {
        SnowForm.Field field = left.poll();
        if (field == null) {
            complete(form, player, values, result);
            return;
        }
        Function<String, String> read = text -> parse(field, text);
        String hint = switch (field) {
            case SnowForm.Text ignored -> "";
            case SnowForm.Number number -> " <gray>(" + number(number.min()) + "~" + number(number.max()) + ")";
            case SnowForm.Toggle ignored -> " <gray>(예/아니오)";
            case SnowForm.Choice choice -> {
                StringBuilder lines = new StringBuilder(" <gray>(번호 입력)");
                int index = 1;
                for (String label : choice.options().values()) lines.append("\n<gray>").append(index++).append(". <white>").append(label);
                yield lines.toString();
            }
        };
        SnowInput.of(form.plugin(), field.label() + hint).type(SnowInput.Type.CHAT).timeout(form.timeout()).maxLength(256)
                .validate(text -> read.apply(text) != null ? null : "<red>올바른 값을 입력하세요." + hint)
                .ask(player).thenAccept(answer -> answer.ifPresentOrElse(text -> {
                    values.put(field.key(), read.apply(text));
                    askNext(form, player, left, values, result);
                }, () -> result.complete(Optional.empty())));
    }

    /** 채팅으로 적은 값을 폼의 값으로 바꿈. 잘못되었으면 null */
    static String parse(SnowForm.Field field, String text) {
        return switch (field) {
            case SnowForm.Text value -> text.length() > value.maxLength() ? null : text;
            case SnowForm.Number number -> {
                try {
                    double value = Double.parseDouble(text);
                    yield value >= number.min() && value <= number.max() ? number(value) : null;
                } catch (NumberFormatException e) {
                    yield null;
                }
            }
            case SnowForm.Toggle ignored -> switch (text.toLowerCase(Locale.ROOT)) {
                case "예", "네", "y", "yes", "true" -> "true";
                case "아니오", "아니요", "n", "no", "false" -> "false";
                default -> null;
            };
            case SnowForm.Choice choice -> {
                List<String> ids = List.copyOf(choice.options().keySet());
                try {
                    int index = Integer.parseInt(text);
                    yield index >= 1 && index <= ids.size() ? ids.get(index - 1) : null;
                } catch (NumberFormatException e) {
                    yield choice.options().containsKey(text) ? text : null;
                }
            }
        };
    }

    // ---- 정리 ----
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Session session = sessions.remove(event.getPlayer().getUniqueId());
        if (session == null) return;
        closeScreen(session);
        session.cancelled();
    }

    /** 플러그인이 꺼지면 결과를 받을 코드가 없으므로 화면만 닫음 */
    public void release(Plugin owner) {
        sessions.values().removeIf(session -> {
            if (session.plugin != owner) return false;
            try {
                FormBridge forms = SnowImpl.get().hooks().forms(session.player);
                if (session.cancelWord == null && session.anvil == null && session.sign == null && forms != null) forms.close(session.player);
                scheduler().runOwned(session.player, () -> closeScreen(session));
            } catch (RuntimeException ignored) {
                // 종료 중에는 예약이 거부될 수 있음
            }
            return true;
        });
    }
}
