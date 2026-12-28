package io.github.lumpq.snowlib.combat;

import io.github.lumpq.snowlib.event.EventSubscription;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 클릭을 순서대로 눌러 기술을 쓰게 합니다. 격투 게임의 커맨드 입력과 같습니다.
 *
 * <pre>{@code
 * KeyCombo.of(plugin)
 *         .when(item -> item != null && item.getType() == Material.BLAZE_ROD)
 *         .add("RLR", player -> Ability.fromId("fireball").cast(player))   // 우클릭, 좌클릭, 우클릭
 *         .add("RRL", player -> heal(player))
 *         .add("SR", player -> dash(player))                                 // 웅크리고 우클릭
 *         .show(true)
 *         .enable();
 * }</pre>
 *
 * <p>글자는 {@code L}(좌클릭), {@code R}(우클릭), {@code S}(웅크리기), {@code F}(손 바꾸기)입니다. 첫 글자로 시작하는 조합이 없으면 평소처럼 동작합니다.
 */
public final class KeyCombo {
    private record Typed(String keys, long at) {}

    private final Plugin plugin;
    private final Map<String, Consumer<Player>> combos = new LinkedHashMap<>();
    private final Map<UUID, Typed> typing = new ConcurrentHashMap<>();
    private final Map<UUID, Long> clicked = new ConcurrentHashMap<>();
    private final List<EventSubscription> subscriptions = new ArrayList<>();
    private Predicate<ItemStack> item = held -> held != null;
    private Predicate<Player> user = player -> true;
    private Duration window = Duration.ofMillis(1200);
    private boolean show;

    private KeyCombo(Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * 빈 조합 묶음을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @return 새 묶음
     */
    public static KeyCombo of(Plugin plugin) { return new KeyCombo(plugin); }

    /**
     * 손에 든 아이템의 조건을 정합니다. 정하지 않으면 빈손이 아닐 때입니다.
     *
     * @param condition 손에 든 아이템을 받을 조건. 빈손이면 {@code null}
     * @return 이 묶음
     */
    public KeyCombo when(Predicate<ItemStack> condition) {
        item = condition;
        return this;
    }

    /**
     * 쓸 수 있는 플레이어의 조건을 정합니다.
     *
     * @param condition 플레이어의 조건
     * @return 이 묶음
     */
    public KeyCombo user(Predicate<Player> condition) {
        user = condition;
        return this;
    }

    /**
     * 조합을 추가합니다. 다른 조합의 앞부분과 같으면 짧은 쪽이 먼저 나가므로 등록할 수 없습니다.
     *
     * @param keys {@code L}, {@code R}, {@code S}, {@code F}로 이루어진 글
     * @param action 다 눌렀을 때 할 일
     * @return 이 묶음
     */
    public KeyCombo add(String keys, Consumer<Player> action) {
        String wanted = keys.toUpperCase(Locale.ROOT);
        if (!wanted.matches("[LRSF]+")) throw new IllegalArgumentException("조합은 L, R, S, F로 적으세요: " + keys);
        for (String old : combos.keySet()) if (old.startsWith(wanted) || wanted.startsWith(old)) throw new IllegalArgumentException("'" + wanted + "'은(는) '" + old + "'과(와) 앞부분이 겹칩니다.");
        combos.put(wanted, action);
        return this;
    }

    /**
     * 다음 입력까지 기다릴 시간을 정합니다. 기본값은 1.2초입니다.
     *
     * @param time 기다릴 시간
     * @return 이 묶음
     */
    public KeyCombo window(Duration time) {
        window = time;
        return this;
    }

    /**
     * 누른 순서를 액션바에 보여 줍니다.
     *
     * @param value 보여 줄지 여부
     * @return 이 묶음
     */
    public KeyCombo show(boolean value) {
        show = value;
        return this;
    }

    /**
     * 입력을 받기 시작합니다. 플러그인이 꺼지면 함께 멈춥니다.
     *
     * @return 이 묶음
     */
    public KeyCombo enable() {
        disable();
        subscriptions.add(SnowEvents.on(plugin, PlayerInteractEvent.class).priority(EventPriority.HIGH).filter(event -> event.getHand() == EquipmentSlot.HAND && event.getAction() != Action.PHYSICAL).handle(event -> {
            boolean left = event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK;
            if (!press(event.getPlayer(), left ? 'L' : 'R')) return;
            event.setUseItemInHand(Event.Result.DENY);
            event.setUseInteractedBlock(Event.Result.DENY);
        }));
        subscriptions.add(SnowEvents.on(plugin, PlayerToggleSneakEvent.class).ignoreCancelled().filter(PlayerToggleSneakEvent::isSneaking).handle(event -> press(event.getPlayer(), 'S')));
        subscriptions.add(SnowEvents.on(plugin, PlayerSwapHandItemsEvent.class).ignoreCancelled().handle(event -> {
            if (press(event.getPlayer(), 'F')) event.setCancelled(true);
        }));
        subscriptions.add(SnowEvents.on(plugin, PlayerQuitEvent.class).handle(event -> {
            typing.remove(event.getPlayer().getUniqueId());
            clicked.remove(event.getPlayer().getUniqueId());
        }));
        return this;
    }

    /** 입력을 그만 받습니다. */
    public void disable() {
        subscriptions.forEach(EventSubscription::unsubscribe);
        subscriptions.clear();
        typing.clear();
    }

    /**
     * 한 글자를 누른 것으로 처리합니다. 직접 만든 입력을 이어 붙일 때도 씁니다.
     *
     * @param player 플레이어
     * @param key {@code L}, {@code R}, {@code S}, {@code F}
     * @return 조합의 일부로 썼으면 {@code true}
     */
    public boolean press(Player player, char key) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!item.test(held.getType().isAir() ? null : held) || !user.test(player)) return false;
        long now = SnowTime.now();
        UUID id = player.getUniqueId();
        // 한 번의 클릭이 같은 틱에 두 번 들어오는 경우가 있음
        if (key == 'L' || key == 'R') {
            Long last = clicked.put(id, now);
            if (last != null && now - last < 40) return typing.containsKey(id);
        }
        Typed before = typing.get(id);
        String keys = (before == null || now - before.at() > window.toMillis() ? "" : before.keys()) + key;
        if (!starts(keys)) keys = String.valueOf(key); // 틀리면 이번 글자부터 다시
        if (!starts(keys)) {
            typing.remove(id);
            return false;
        }
        if (show) SnowText.of("<yellow>" + String.join(" <dark_gray>-</dark_gray> ", keys.split(""))).actionBar(player);
        Consumer<Player> action = combos.get(keys);
        if (action == null) {
            typing.put(id, new Typed(keys, now));
        } else {
            typing.remove(id);
            action.accept(player);
        }
        return true;
    }

    private boolean starts(String keys) { return combos.keySet().stream().anyMatch(combo -> combo.startsWith(keys)); }
}
