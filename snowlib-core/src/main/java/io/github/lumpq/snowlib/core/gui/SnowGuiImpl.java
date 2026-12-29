package io.github.lumpq.snowlib.core.gui;

import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.hook.Bedrock;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.GuiSession;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.GuiTexture;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;
import java.util.logging.Level;

@SuppressWarnings({"unused"})
public final class SnowGuiImpl implements SnowGui {
    record Cell(Function<Player, ItemStack> render, Consumer<GuiClick> click) {}

    record Layout(int size, Map<Integer, Cell> cells) {}

    private interface Op {
        void apply(Layout layout, GuiSessionImpl session);
    }

    private record PageArea<T>(Supplier<List<T>> items, int size) {
        int pages() {
            return Math.max(1, (items.get().size() + size - 1) / size);
        }
    }

    private final Plugin plugin;
    private String id;
    private SnowText title;
    private GuiTexture texture;
    private int rows = 3;
    private InventoryType type;
    private final List<Op> ops = new ArrayList<>();
    private final List<PageArea<?>> areas = new ArrayList<>();
    private final Map<Character, Cell> ingredients = new HashMap<>();
    private final Map<String, Object> vars = new LinkedHashMap<>();
    private final Map<String, String> raws = new LinkedHashMap<>();
    private final Set<Integer> editable = new HashSet<>();
    private final List<Consumer<GuiClick>> clickHandlers = new ArrayList<>();
    private final List<Consumer<GuiSession>> openHandlers = new ArrayList<>();
    private final List<Consumer<GuiSession>> closeHandlers = new ArrayList<>();
    final Set<GuiSessionImpl> sessions = ConcurrentHashMap.newKeySet();
    private SnowGui parent;
    private String parentId;
    private boolean lockPlayerInventory;
    private int cooldownTicks;
    private int refreshTicks;
    private Sound sound;
    private float soundVolume = 1f;
    private float soundPitch = 1f;

    public SnowGuiImpl(Plugin plugin, SnowText title) {
        this.plugin = plugin;
        this.title = title;
    }

    @Override public Plugin plugin() { return plugin; }

    @Override public String id() { return id; }

    @Override
    public SnowGui id(String value) {
        id = value;
        return this;
    }

    @Override
    public SnowGui parent(String guiId) {
        parentId = guiId;
        return this;
    }

    // ---- 기본 ----
    @Override public SnowGui title(String mini) { return title(SnowText.of(mini)); }

    @Override
    public SnowGui title(SnowText value) {
        title = value;
        return this;
    }

    @Override
    public SnowGui texture(GuiTexture value) {
        texture = value;
        return this;
    }

    @Override
    public SnowGui rows(int value) {
        rows = Math.clamp(value, 1, 6);
        type = null;
        return this;
    }

    @Override
    public SnowGui type(InventoryType value) {
        type = value;
        return this;
    }

    @Override
    public SnowGui with(String key, Object value) {
        vars.put(key, value);
        return this;
    }

    @Override
    public SnowGui raw(String key, String mini) {
        raws.put(key, mini);
        return this;
    }

    // ---- 배치 ----
    @Override public SnowGui set(int slot, SnowItem item) { return set(slot, item, null); }

    @Override
    public SnowGui set(int slot, SnowItem item, Consumer<GuiClick> onClick) {
        Cell cell = cell(item, onClick);
        ops.add((layout, session) -> layout.cells().put(slot, cell));
        return this;
    }

    @Override
    public SnowGui set(int slot, ItemStack item, Consumer<GuiClick> onClick) {
        Cell cell = new Cell(player -> item.clone(), onClick);
        ops.add((layout, session) -> layout.cells().put(slot, cell));
        return this;
    }

    @Override
    public SnowGui set(Collection<Integer> slots, SnowItem item, Consumer<GuiClick> onClick) {
        Cell cell = cell(item, onClick);
        List<Integer> copy = List.copyOf(slots);
        ops.add((layout, session) -> copy.forEach(slot -> layout.cells().put(slot, cell)));
        return this;
    }

    @Override
    public SnowGui dynamic(int slot, Function<Player, SnowItem> supplier, Consumer<GuiClick> onClick) {
        Cell cell = new Cell(player -> itemOf(supplier.apply(player), player), onClick);
        ops.add((layout, session) -> layout.cells().put(slot, cell));
        return this;
    }

    @Override
    public SnowGui fill(SnowItem item) {
        Cell cell = cell(item, null);
        ops.add((layout, session) -> {
            for (int i = 0; i < layout.size(); i++) layout.cells().put(i, cell);
        });
        return this;
    }

    @Override
    public SnowGui fillEmpty(SnowItem item) {
        Cell cell = cell(item, null);
        ops.add((layout, session) -> {
            for (int i = 0; i < layout.size(); i++) layout.cells().putIfAbsent(i, cell);
        });
        return this;
    }

    @Override
    public SnowGui border(SnowItem item) {
        Cell cell = cell(item, null);
        ops.add((layout, session) -> {
            int lastRow = layout.size() / 9 - 1;
            for (int i = 0; i < layout.size(); i++) {
                int row = i / 9;
                int column = i % 9;
                if (row == 0 || row == lastRow || column == 0 || column == 8) layout.cells().put(i, cell);
            }
        });
        return this;
    }

    @Override
    public SnowGui fillRow(int row, SnowItem item) {
        Cell cell = cell(item, null);
        ops.add((layout, session) -> {
            for (int column = 0; column < 9; column++) layout.cells().put((row - 1) * 9 + column, cell);
        });
        return this;
    }

    @Override
    public SnowGui fillColumn(int column, SnowItem item) {
        Cell cell = cell(item, null);
        ops.add((layout, session) -> {
            for (int row = 0; row < layout.size() / 9; row++) layout.cells().put(row * 9 + column - 1, cell);
        });
        return this;
    }

    @Override
    public SnowGui pattern(String... lines) {
        String[] copy = lines.clone();
        ops.add((layout, session) -> {
            for (int row = 0; row < copy.length; row++) {
                for (int column = 0; column < Math.min(9, copy[row].length()); column++) {
                    Cell cell = ingredients.get(copy[row].charAt(column));
                    if (cell != null) layout.cells().put(row * 9 + column, cell);
                }
            }
        });
        return this;
    }

    @Override public SnowGui ingredient(char symbol, SnowItem item) { return ingredient(symbol, item, null); }

    @Override
    public SnowGui ingredient(char symbol, SnowItem item, Consumer<GuiClick> onClick) {
        ingredients.put(symbol, cell(item, onClick));
        return this;
    }

    // ---- 페이지 ----
    @Override
    public <T> SnowGui paginate(Supplier<List<T>> items, int[] slots,
                                BiFunction<Player, T, SnowItem> mapper, BiConsumer<GuiClick, T> onClick) {
        if (slots.length == 0) throw new IllegalArgumentException("paginate에는 슬롯이 하나 이상 필요합니다.");
        int[] area = slots.clone();
        areas.add(new PageArea<>(items, area.length));
        ops.add((layout, session) -> {
            List<T> list = items.get();
            int start = session.page * area.length;
            for (int i = 0; i < area.length && start + i < list.size(); i++) {
                T value = list.get(start + i);
                layout.cells().put(area[i], new Cell(
                        player -> itemOf(mapper.apply(player, value), player),
                        onClick == null ? null : click -> onClick.accept(click, value)));
            }
        });
        return this;
    }

    @Override
    public SnowGui prevPage(int slot, SnowItem item) {
        ops.add((layout, session) -> {
            if (session.page > 0) layout.cells().put(slot, pageCell(item, session, GuiClick::prevPage));
        });
        return this;
    }

    @Override
    public SnowGui nextPage(int slot, SnowItem item) {
        ops.add((layout, session) -> {
            if (session.page < pageCount() - 1) layout.cells().put(slot, pageCell(item, session, GuiClick::nextPage));
        });
        return this;
    }

    // ---- 이동 ----
    @Override
    public SnowGui parent(SnowGui value) {
        parent = value;
        parentId = null;
        return this;
    }

    @Override
    public SnowGui parent() {
        if (parent != null) return parent;
        if (parentId == null) return null;
        return SnowImpl.get().guis().get(plugin, parentId).orElse(null);
    }

    @Override
    public SnowGui backButton(int slot, SnowItem item) {
        Cell cell = cell(item, GuiClick::back);
        ops.add((layout, session) -> {
            if (parent() != null) layout.cells().put(slot, cell);
        });
        return this;
    }

    @Override
    public SnowGui closeButton(int slot, SnowItem item) {
        return set(slot, item, GuiClick::close);
    }

    // ---- 동작 ----
    @Override
    public SnowGui onClick(Consumer<GuiClick> handler) {
        clickHandlers.add(handler);
        return this;
    }

    @Override
    public SnowGui onOpen(Consumer<GuiSession> handler) {
        openHandlers.add(handler);
        return this;
    }

    @Override
    public SnowGui onClose(Consumer<GuiSession> handler) {
        closeHandlers.add(handler);
        return this;
    }

    @Override
    public SnowGui editable(int... slots) {
        for (int slot : slots) editable.add(slot);
        return this;
    }

    @Override
    public SnowGui lockPlayerInventory() {
        lockPlayerInventory = true;
        return this;
    }

    @Override
    public SnowGui clickCooldown(int ticks) {
        cooldownTicks = ticks;
        return this;
    }

    @Override
    public SnowGui clickSound(Sound value, float volume, float pitch) {
        sound = value;
        soundVolume = volume;
        soundPitch = pitch;
        return this;
    }

    @Override
    public SnowGui refreshEvery(int ticks) {
        refreshTicks = ticks;
        return this;
    }

    // ---- 열기와 관리 ----
    @Override
    public void open(Player player) {
        SnowScheduler.of(plugin).runOwned(player, () -> player.openInventory(build(player)));
    }

    @Override
    public Inventory build(CommandSender context) {
        Player viewer = context instanceof Player player ? player : null;
        GuiSessionImpl session = new GuiSessionImpl(this, viewer);
        String mini = titleMini(session);
        session.shownPages = pageCount();
        var adapter = SnowImpl.get().textAdapter();
        session.inventory = type != null ? adapter.inventory(session, type, mini) : adapter.inventory(session, size(), mini);
        render(session);
        return session.inventory;
    }

    @Override
    public void close(Player player) {
        sessions.stream().filter(s -> s.viewer() == player).toList().forEach(GuiSessionImpl::close);
    }

    @Override
    public void closeAll() {
        List.copyOf(sessions).forEach(GuiSessionImpl::close);
    }

    @Override
    public void refresh(Player player) {
        sessions.stream().filter(s -> s.viewer() == player).forEach(GuiSessionImpl::refresh);
    }

    @Override
    public void refreshAll() {
        sessions.forEach(GuiSessionImpl::refresh);
    }

    @Override
    public Collection<Player> viewers() {
        return sessions.stream().map(GuiSessionImpl::viewer).filter(Objects::nonNull).toList();
    }

    @Override
    public SnowGui copy() {
        SnowGuiImpl copy = new SnowGuiImpl(plugin, title);
        copy.id = id;
        copy.texture = texture;
        copy.rows = rows;
        copy.type = type;
        copy.ops.addAll(ops);
        copy.areas.addAll(areas);
        copy.ingredients.putAll(ingredients);
        copy.vars.putAll(vars);
        copy.raws.putAll(raws);
        copy.editable.addAll(editable);
        copy.clickHandlers.addAll(clickHandlers);
        copy.openHandlers.addAll(openHandlers);
        copy.closeHandlers.addAll(closeHandlers);
        copy.parent = parent;
        copy.parentId = parentId;
        copy.lockPlayerInventory = lockPlayerInventory;
        copy.cooldownTicks = cooldownTicks;
        copy.refreshTicks = refreshTicks;
        copy.sound = sound;
        copy.soundVolume = soundVolume;
        copy.soundPitch = soundPitch;
        return copy;
    }

    // ---- 내부 (GuiManager, GuiSessionImpl이 사용) ----
    int size() {
        return type != null ? type.getDefaultSize() : rows * 9;
    }

    int pageCount() {
        return areas.stream().mapToInt(PageArea::pages).max().orElse(1);
    }

    int refreshTicks() { return refreshTicks; }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    boolean isEditable(int slot) { return editable.contains(slot); }

    boolean locksPlayerInventory() { return lockPlayerInventory; }

    boolean passesCooldown(GuiSessionImpl session) {
        if (cooldownTicks <= 0) return true;
        long now = SnowTime.now();
        if (now - session.lastClick < cooldownTicks * 50L) return false;
        session.lastClick = now;
        return true;
    }

    void render(GuiSessionImpl session) {
        session.page = Math.clamp(session.page, 0, pageCount() - 1); // 목록이 줄었으면 마지막 페이지로
        Layout layout = new Layout(size(), new HashMap<>());
        for (Op op : ops) op.apply(layout, session);
        session.cells = layout.cells();
        for (int i = 0; i < layout.size(); i++) {
            if (editable.contains(i)) continue; // 넣고 빼는 칸은 건드리지 않음
            Cell cell = layout.cells().get(i);
            session.inventory.setItem(i, cell == null ? null : cell.render().apply(session.viewer()));
        }
    }

    void handleClick(Cell cell, GuiClick click) {
        if (cell != null && cell.click() != null) {
            if (sound != null) {
                click.player().playSound(click.player().getLocation(), sound, soundVolume, soundPitch);
            }
            safely(() -> cell.click().accept(click));
        }
        clickHandlers.forEach(handler -> safely(() -> handler.accept(click)));
    }

    void fireOpen(GuiSession session) {
        openHandlers.forEach(handler -> safely(() -> handler.accept(session)));
    }

    void fireClose(GuiSession session) {
        closeHandlers.forEach(handler -> safely(() -> handler.accept(session)));
    }

    private Cell cell(SnowItem item, Consumer<GuiClick> click) {
        return new Cell(player -> itemOf(item, player), click);
    }

    private Cell pageCell(SnowItem item, GuiSessionImpl session, Consumer<GuiClick> click) {
        return new Cell(player -> itemOf(
                item.copy().with("page", session.page + 1).with("pages", pageCount()), player), click);
    }

    private ItemStack itemOf(SnowItem item, Player viewer) {
        if (item == null) return null; // dynamic이 빈 칸을 원함
        SnowItem copy = item.copy();
        vars.forEach(copy::with);
        raws.forEach(copy::raw);
        return copy.build(viewer);
    }

    private void safely(Runnable action) {
        try (Perf.Span ignored = PerfImpl.span("gui", plugin.getName())) {
            action.run();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "GUI 처리 중 오류", e);
        }
    }

    String titleMini(GuiSessionImpl session) {
        SnowText text = titleOf(session).with("page", session.page + 1).with("pages", pageCount());
        for (Map.Entry<String, Object> entry : vars.entrySet()) text = text.with(entry.getKey(), entry.getValue());
        for (Map.Entry<String, String> entry : raws.entrySet()) text = text.raw(entry.getKey(), entry.getValue());
        String built = text.build(session.viewer());
        return texture == null || session.viewer() != null && Bedrock.is(session.viewer()) ? built : SnowImpl.get().pack().titlePrefix(texture) + built;
    }

    /** 제목에 페이지 번호가 있고 표시된 값과 달라졌을 때만 다시 보냄 */
    void refreshTitle(GuiSessionImpl session) {
        if (session.viewer() == null || !titleOf(session).template().contains("<page")) return;
        if (session.shownPage == session.page && session.shownPages == pageCount()) return;
        session.sendTitle();
    }

    private SnowText titleOf(GuiSessionImpl session) {
        return session.title != null ? session.title : title;
    }
}
