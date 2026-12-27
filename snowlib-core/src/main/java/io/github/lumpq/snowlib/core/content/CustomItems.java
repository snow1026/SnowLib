package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.content.CustomItem;
import io.github.lumpq.snowlib.content.CustomItemUseEvent;
import io.github.lumpq.snowlib.content.ItemTrigger;
import io.github.lumpq.snowlib.core.util.CooldownsImpl;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** 커스텀 아이템을 들고 한 행동을 정의된 동작으로 바꿈 */
final class CustomItems implements Listener {
    private final ContentImpl content;
    private final Map<String, CooldownsImpl> cooldowns = new ConcurrentHashMap<>();
    private final ThreadLocal<Set<ItemTrigger>> running = ThreadLocal.withInitial(() -> EnumSet.noneOf(ItemTrigger.class));

    CustomItems(ContentImpl content) {
        this.content = content;
    }

    /** 동작이 다시 피해를 주거나 블록을 부숴도 같은 동작이 끝없이 반복되지 않게 함 */
    private boolean use(Player player, ItemStack stack, EquipmentSlot hand, ItemTrigger wanted, Block block, Entity target) {
        if (!running.get().add(wanted)) return false;
        try {
            return trigger(player, stack, hand, wanted, block, target);
        } finally {
            running.get().remove(wanted);
        }
    }

    /** @return 바닐라의 오른쪽 클릭 동작을 막아야 하는지 */
    private boolean trigger(Player player, ItemStack stack, EquipmentSlot hand, ItemTrigger wanted, Block block, Entity target) {
        CustomItem item = content.customItem(stack);
        ContentImpl.Owned<CustomItem.Definition> found = item == null ? null : content.itemDefinition(item.id());
        if (found == null) return false;
        CustomItem.Definition definition = found.value();
        ItemTrigger trigger = definition.uses().containsKey(wanted) ? wanted : switch (wanted) {
            case SHIFT_RIGHT_CLICK -> ItemTrigger.RIGHT_CLICK;
            case SHIFT_LEFT_CLICK -> ItemTrigger.LEFT_CLICK;
            default -> wanted;
        };
        CustomItem.Use use = definition.uses().get(trigger);
        if (use != null) {
            if (definition.permission() != null && !player.hasPermission(definition.permission())) {
                notify(player, "content.no-permission-message", Duration.ZERO);
                return use.cancel();
            }
            Duration left = cooldown(item, trigger).remaining(player.getUniqueId());
            if (!left.isZero()) {
                notify(player, "content.cooldown-message", left);
                return use.cancel();
            }
        }
        CustomItemUseEvent event = new CustomItemUseEvent(player, item, stack, use == null ? wanted : trigger, block, target);
        Bukkit.getPluginManager().callEvent(event);
        if (use == null) return false;
        if (event.isCancelled()) return use.cancel();
        if (!use.cooldown().isZero()) cooldown(item, trigger).tryUse(player.getUniqueId(), use.cooldown());
        if (use.handler() != null) {
            try {
                use.handler().accept(event);
            } catch (RuntimeException e) {
                found.owner().getLogger().log(Level.SEVERE, "아이템 '" + item.id() + "'의 " + trigger.key() + " 처리 오류", e);
            }
        }
        run(player, found.owner(), use.actions());
        if (use.consume() && player.getGameMode() != GameMode.CREATIVE) {
            ItemStack held = player.getInventory().getItem(hand);
            if (item.matches(held)) { // 동작이 손에 든 아이템을 바꿨을 수 있음
                held.setAmount(held.getAmount() - 1);
                player.getInventory().setItem(hand, held.getAmount() > 0 ? held : null);
            }
        }
        return use.cancel();
    }

    static void run(Player player, Plugin owner, Iterable<String> actions) {
        for (String line : actions) SnowRegistry.actions().run(line, new ActionContext(player, owner, null));
    }

    private CooldownsImpl cooldown(CustomItem item, ItemTrigger trigger) {
        return cooldowns.computeIfAbsent(item.id() + " " + trigger, key -> new CooldownsImpl());
    }

    private void notify(Player player, String path, Duration left) {
        String message = content.setting(path, "");
        if (!message.isEmpty()) SnowText.of(message).with("seconds", (left.toMillis() + 999) / 1000).actionBar(player);
    }

    /** 빈 곳을 클릭한 이벤트는 처음부터 취소된 상태로 오므로 isCancelled로 거르지 않음 */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        EquipmentSlot hand = event.getHand();
        if (item == null || hand == null || event.getAction() == Action.PHYSICAL || event.useItemInHand() == Event.Result.DENY) return;
        Player player = event.getPlayer();
        boolean right = event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK;
        if (!right && hand != EquipmentSlot.HAND) return;
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && !player.isSneaking() && event.useInteractedBlock() != Event.Result.DENY
                && opens(event.getClickedBlock())) return; // 상자를 열거나 문을 여는 클릭
        ItemTrigger trigger = right ? player.isSneaking() ? ItemTrigger.SHIFT_RIGHT_CLICK : ItemTrigger.RIGHT_CLICK
                : player.isSneaking() ? ItemTrigger.SHIFT_LEFT_CLICK : ItemTrigger.LEFT_CLICK;
        if (use(player, item, hand, trigger, event.getClickedBlock(), null) && right) event.setUseItemInHand(Event.Result.DENY);
    }

    /** 계단과 울타리는 특정 아이템을 들었을 때만 반응하지만 Bukkit은 항상 상호작용하는 블록으로 봄 */
    static boolean opens(Block block) {
        if (block == null) return false;
        Material type = block.getType();
        return type.isInteractable() && !Tag.STAIRS.isTagged(type) && !Tag.FENCES.isTagged(type);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player player)) return;
        use(player, player.getInventory().getItemInMainHand(), EquipmentSlot.HAND, ItemTrigger.HIT, null, event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        Player player = event.getEntity().getKiller();
        if (player == null || !SnowScheduler.of(content.plugin()).isOwned(player)) return;
        use(player, player.getInventory().getItemInMainHand(), EquipmentSlot.HAND, ItemTrigger.KILL, null, event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (Probe.active()) return;
        Player player = event.getPlayer();
        use(player, player.getInventory().getItemInMainHand(), EquipmentSlot.HAND, ItemTrigger.BREAK, event.getBlock(), null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        use(event.getPlayer(), event.getItem(), event.getHand(), ItemTrigger.CONSUME, null, null);
    }

    /** 블록으로 설치하면 평범한 블록이 되어 정체를 잃음 */
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (content.customItem(event.getItemInHand()) != null) event.setCancelled(true);
    }
}
