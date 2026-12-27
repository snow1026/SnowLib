package io.github.lumpq.snowlib.core.content;

import io.github.lumpq.snowlib.content.CustomRecipe;
import io.github.lumpq.snowlib.content.CustomRecipe.Type;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Crafter;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 제작법을 서버에 등록하고, 커스텀 아이템이 들어간 제작은 ID로 다시 확인함.
 *
 * <p>서버는 재료를 내용 전체로 비교하므로, 정의를 고치기 전에 지급한 아이템은 ID로 비교해야 계속 쓸 수 있음.
 * 반대로 커스텀 아이템이 같은 재료의 바닐라 아이템 대신 쓰이는 것도 여기서 막음.
 */
final class Recipes implements Listener {
    private final ContentImpl content;
    private final Set<NamespacedKey> added = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean scheduled = new AtomicBoolean();
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private volatile boolean ready;

    Recipes(ContentImpl content) {
        this.content = content;
    }

    /** 새 블록은 첫 리소스팩 빌드가 끝나야 알 수 있으므로 그 전에는 등록하지 않음 */
    void ready() {
        ready = true;
        refresh();
    }

    void forgetWarnings() { warned.clear(); }

    /** 여러 번 호출해도 다음 틱에 한 번만 다시 등록함 */
    void refresh() {
        if (ready && scheduled.compareAndSet(false, true)) {
            SnowScheduler.of(content.plugin()).global().run(() -> {
                scheduled.set(false);
                if (!content.packBuilding()) apply(); // 빌드가 끝나면 다시 호출됨
            });
        }
    }

    private void apply() {
        clear();
        for (CustomRecipe recipe : content.recipes()) {
            NamespacedKey key = key(recipe);
            try {
                if (Bukkit.addRecipe(build(recipe, key))) added.add(key);
                else warn(recipe, "같은 이름의 제작법이 이미 있습니다.");
            } catch (RuntimeException e) {
                warn(recipe, e.getMessage());
            }
        }
        for (Player player : Bukkit.getOnlinePlayers()) SnowScheduler.of(content.plugin()).entity(player).run(() -> discover(player));
    }

    void clear() {
        added.forEach(Bukkit::removeRecipe);
        added.clear();
    }

    private void warn(CustomRecipe recipe, String message) {
        if (warned.add(recipe.id() + message)) content.plugin().getLogger().warning("제작법 '" + recipe.id() + "'을(를) 등록하지 못했습니다: " + message);
    }

    private static NamespacedKey key(CustomRecipe recipe) { return Objects.requireNonNull(NamespacedKey.fromString(recipe.id()), recipe.id()); }

    // ---- 서버 제작법으로 바꾸기 ----
    Recipe build(CustomRecipe recipe, NamespacedKey key) {
        ItemStack result = result(recipe, null);
        List<String> items = recipe.ingredients();
        return switch (recipe.type()) {
            case SHAPED -> {
                ShapedRecipe shaped = new ShapedRecipe(key, result).shape(recipe.shape().toArray(String[]::new));
                recipe.keys().forEach((letter, item) -> {
                    if (recipe.shape().stream().anyMatch(row -> row.indexOf(letter) >= 0)) shaped.setIngredient(letter, choice(item));
                });
                yield shaped;
            }
            case SHAPELESS -> {
                ShapelessRecipe shapeless = new ShapelessRecipe(key, result);
                items.forEach(item -> shapeless.addIngredient(choice(item)));
                yield shapeless;
            }
            case FURNACE -> new FurnaceRecipe(key, result, choice(items.getFirst()), recipe.experience(), recipe.ticks());
            case BLASTING -> new BlastingRecipe(key, result, choice(items.getFirst()), recipe.experience(), recipe.ticks());
            case SMOKING -> new SmokingRecipe(key, result, choice(items.getFirst()), recipe.experience(), recipe.ticks());
            case CAMPFIRE -> new CampfireRecipe(key, result, choice(items.getFirst()), recipe.experience(), recipe.ticks());
            case STONECUTTING -> new StonecuttingRecipe(key, result, choice(items.getFirst()));
            // 형판과 바탕은 내구도나 인챈트가 달라도 받도록 재료만 보고, 실제 확인은 onSmith에서 함
            case SMITHING -> new SmithingTransformRecipe(key, result, materials(items.get(0)), materials(items.get(1)), choice(items.get(2)));
        };
    }

    private RecipeChoice choice(String item) {
        if (item.startsWith("#") || material(item) != null) return materials(item);
        return new RecipeChoice.ExactChoice(content.item(item, 1, null).orElseThrow(() -> unknown(item)));
    }

    private RecipeChoice materials(String item) {
        if (item.startsWith("#")) return new RecipeChoice.MaterialChoice(tag(item));
        Material material = material(item);
        return new RecipeChoice.MaterialChoice(material != null ? material
                : content.item(item, 1, null).orElseThrow(() -> unknown(item)).getType());
    }

    private static IllegalArgumentException unknown(String item) { return new IllegalArgumentException("알 수 없는 아이템: " + item); }

    private static Material material(String item) {
        Material found = ContentImpl.vanilla(item) ? Material.matchMaterial(item) : null;
        return found == null || !found.isItem() || found.isAir() ? null : found;
    }

    private static Tag<Material> tag(String item) {
        NamespacedKey key = NamespacedKey.fromString(item.substring(1).toLowerCase(Locale.ROOT));
        Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
        if (tag == null || tag.getValues().isEmpty()) throw new IllegalArgumentException("알 수 없는 아이템 태그: " + item);
        return tag;
    }

    private ItemStack result(CustomRecipe recipe, CommandSender viewer) {
        return content.item(recipe.result(), recipe.amount(), viewer).orElseThrow(() -> unknown(recipe.result()));
    }

    // ---- ID로 비교하기 ----
    private boolean matches(String wanted, ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        String id = content.idOf(item);
        if (!ContentImpl.vanilla(wanted)) return wanted.equals(id);
        if (id != null && !content.usableInVanilla(id)) return false;
        return wanted.startsWith("#") ? tag(wanted).isTagged(item.getType()) : item.getType() == material(wanted);
    }

    /** 조합창에 놓인 아이템에 맞는 제작법. 없으면 null */
    CustomRecipe crafting(ItemStack[] matrix) {
        for (CustomRecipe recipe : content.recipes()) {
            if (!added.contains(key(recipe))) continue;
            if (recipe.type() == Type.SHAPED && shaped(recipe, matrix) || recipe.type() == Type.SHAPELESS && shapeless(recipe, matrix)) return recipe;
        }
        return null;
    }

    private boolean shaped(CustomRecipe recipe, ItemStack[] matrix) {
        int size = matrix.length == 4 ? 2 : 3;
        int height = recipe.shape().size();
        int width = recipe.shape().getFirst().length();
        for (int top = 0; top + height <= size; top++) {
            for (int left = 0; left + width <= size; left++) {
                if (fits(recipe, matrix, size, top, left, false) || fits(recipe, matrix, size, top, left, true)) return true; // 바닐라도 좌우를 뒤집어 받음
            }
        }
        return false;
    }

    private boolean fits(CustomRecipe recipe, ItemStack[] matrix, int size, int top, int left, boolean mirrored) {
        List<String> shape = recipe.shape();
        int width = shape.getFirst().length();
        for (int slot = 0; slot < size * size; slot++) {
            int row = slot / size - top;
            int column = slot % size - left;
            char letter = row < 0 || row >= shape.size() || column < 0 || column >= width ? ' '
                    : shape.get(row).charAt(mirrored ? width - 1 - column : column);
            ItemStack item = matrix[slot];
            boolean empty = item == null || item.getType().isAir();
            if (letter == ' ' ? !empty : !matches(recipe.keys().get(letter), item)) return false;
        }
        return true;
    }

    private boolean shapeless(CustomRecipe recipe, ItemStack[] matrix) {
        List<ItemStack> items = Arrays.stream(matrix).filter(item -> item != null && !item.getType().isAir()).toList();
        return items.size() == recipe.ingredients().size() && assign(recipe.ingredients(), items, 0, new boolean[items.size()]);
    }

    /** 태그처럼 여러 아이템을 받는 재료가 있어 가능한 짝을 모두 찾아봄 */
    private boolean assign(List<String> wanted, List<ItemStack> items, int index, boolean[] used) {
        if (index == wanted.size()) return true;
        for (int i = 0; i < used.length; i++) {
            if (used[i] || !matches(wanted.get(index), items.get(i))) continue;
            used[i] = true;
            if (assign(wanted, items, index + 1, used)) return true;
            used[i] = false;
        }
        return false;
    }

    /** 커스텀 아이템이 있어 바닐라 제작법에 쓰면 안 되는지 */
    private boolean blocked(ItemStack... items) {
        for (ItemStack item : items) {
            String id = content.idOf(item);
            if (id != null && !content.usableInVanilla(id)) return true;
        }
        return false;
    }

    private boolean custom(ItemStack... items) { return Arrays.stream(items).anyMatch(item -> content.idOf(item) != null); }

    // ---- 제작 ----
    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        ItemStack[] matrix = event.getInventory().getMatrix();
        if (!custom(matrix)) return;
        CustomRecipe recipe = crafting(matrix);
        Player viewer = event.getView().getPlayer() instanceof Player player ? player : null;
        if (recipe != null) event.getInventory().setResult(result(recipe, viewer));
        else if (blocked(matrix)) event.getInventory().setResult(null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CrafterCraftEvent event) {
        if (!(event.getBlock().getState() instanceof Crafter crafter)) return;
        ItemStack[] matrix = crafter.getInventory().getContents();
        if (!custom(matrix)) return;
        CustomRecipe recipe = crafting(matrix);
        if (recipe != null) event.setResult(result(recipe, null));
        else if (blocked(matrix)) event.setCancelled(true);
    }

    @EventHandler
    public void onSmith(PrepareSmithingEvent event) {
        SmithingInventory inventory = event.getInventory();
        ItemStack[] items = {inventory.getItem(0), inventory.getItem(1), inventory.getItem(2)};
        boolean ours = inventory.getRecipe() instanceof SmithingRecipe selected && added.contains(selected.getKey());
        if (!ours && !custom(items)) return;
        for (CustomRecipe recipe : content.recipes()) {
            if (recipe.type() != Type.SMITHING || !added.contains(key(recipe))) continue;
            if (!matches(recipe.ingredients().get(0), items[0]) || !matches(recipe.ingredients().get(1), items[1])
                    || !matches(recipe.ingredients().get(2), items[2])) continue;
            event.setResult(upgrade(items[1], result(recipe, event.getView().getPlayer())));
            return;
        }
        // 재료만 같아서 우리 제작법이 골라졌으면 원래 나와야 할 바닐라 결과를 찾음
        event.setResult(ours && !blocked(items) ? vanillaSmithing(items) : blocked(items) ? null : event.getResult());
    }

    /** 바닐라처럼 바탕의 인챈트와 닳은 정도를 이어받음 */
    private static ItemStack upgrade(ItemStack base, ItemStack result) {
        result.addUnsafeEnchantments(base.getEnchantments());
        ItemMeta meta = result.getItemMeta();
        if (base.getItemMeta() instanceof Damageable old && meta instanceof Damageable next && old.hasDamage() && result.getType().getMaxDurability() > 0) {
            next.setDamage(Math.min(old.getDamage(), result.getType().getMaxDurability() - 1));
            result.setItemMeta(meta);
        }
        return result;
    }

    private ItemStack vanillaSmithing(ItemStack[] items) {
        for (Iterator<Recipe> recipes = Bukkit.recipeIterator(); recipes.hasNext(); ) {
            if (!(recipes.next() instanceof SmithingTransformRecipe recipe) || added.contains(recipe.getKey())) continue;
            if (Arrays.stream(items).anyMatch(Objects::isNull) || !recipe.getTemplate().test(items[0]) || !recipe.getBase().test(items[1])
                    || !recipe.getAddition().test(items[2])) continue;
            ItemStack result = items[1].clone();
            result.setType(recipe.getResult().getType());
            result.setAmount(recipe.getResult().getAmount());
            return result;
        }
        return null;
    }

    // ---- 제련 ----
    @EventHandler(ignoreCancelled = true)
    public void onCook(BlockCookEvent event) {
        String id = content.idOf(event.getSource());
        if (id == null) return;
        Type type = switch (event.getBlock().getType()) {
            case BLAST_FURNACE -> Type.BLASTING;
            case SMOKER -> Type.SMOKING;
            case CAMPFIRE, SOUL_CAMPFIRE -> Type.CAMPFIRE;
            default -> Type.FURNACE;
        };
        for (CustomRecipe recipe : content.recipes()) {
            if (recipe.type() != type || !added.contains(key(recipe)) || !matches(recipe.ingredients().getFirst(), event.getSource())) continue;
            event.setResult(result(recipe, null));
            return;
        }
        if (!content.usableInVanilla(id)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(FurnaceBurnEvent event) {
        if (blocked(event.getFuel())) event.setCancelled(true);
    }

    // ---- 제작법 책 ----
    @EventHandler
    public void onJoin(PlayerJoinEvent event) { discover(event.getPlayer()); }

    private void discover(Player player) {
        if (content.setting("content.discover-recipes", true)) player.discoverRecipes(added);
    }
}
