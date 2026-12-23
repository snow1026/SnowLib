package io.github.lumpq.snowlib.core.item;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.banner.PatternType;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.*;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionType;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.net.MalformedURLException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SuppressWarnings({"unused"})
public final class SnowItemImpl implements SnowItem {
    private static final Pattern TEXTURE_URL = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");

    private interface Step {
        void apply(ItemMeta meta, Ctx ctx);
    }

    private record Ctx(CommandSender sender, Function<SnowText, SnowText> texts) {
        String mini(SnowText text) {
            return texts.apply(text).mini(sender);
        }
    }

    private final ItemStack base;
    private final List<UnaryOperator<SnowText>> transforms = new ArrayList<>();
    private final List<Step> steps = new ArrayList<>();
    private final List<SnowText> lore = new ArrayList<>();
    private SnowText name;
    private SnowText itemName;
    private boolean loreSet;
    private int modifiers;

    public SnowItemImpl(ItemStack base) {
        this.base = base;
    }

    public SnowItemImpl configure(Consumer<SnowItem> block) {
        block.accept(this);
        return this;
    }

    public SnowItemImpl copy() {
        SnowItemImpl copy = new SnowItemImpl(base.clone());
        copy.transforms.addAll(transforms);
        copy.steps.addAll(steps);
        copy.lore.addAll(lore);
        copy.name = name;
        copy.itemName = itemName;
        copy.loreSet = loreSet;
        copy.modifiers = modifiers;
        return copy;
    }

    // ---- 기본 ----
    public SnowItemImpl type(Material material) {
        base.setType(material);
        return this;
    }

    public SnowItemImpl amount(int amount) {
        base.setAmount(amount);
        return this;
    }

    // ---- 텍스트 (MiniMessage, <키> 치환 지원) ----
    public SnowItemImpl name(String mini) { return name(SnowText.of(mini)); }

    public SnowItemImpl name(SnowText text) {
        name = text;
        return this;
    }

    /** 모루로 바꿔도 유지되는 기본 이름 (item_name) */
    public SnowItemImpl itemName(String mini) { return itemName(SnowText.of(mini)); }

    public SnowItemImpl itemName(SnowText text) {
        itemName = text;
        return this;
    }

    /** lore 전체를 교체. "\n"으로 줄 나누기 가능 */
    public SnowItemImpl lore(String... lines) {
        lore.clear();
        loreSet = true;
        return addLore(lines);
    }

    public SnowItemImpl lore(List<SnowText> lines) {
        lore.clear();
        lore.addAll(lines);
        loreSet = true;
        return this;
    }

    public SnowItemImpl addLore(String... lines) {
        loreSet = true;
        for (String line : lines) {
            for (String part : line.split("\n", -1)) lore.add(SnowText.of(part));
        }
        return this;
    }

    public SnowItemImpl clearLore() {
        lore.clear();
        loreSet = true;
        return this;
    }

    /** 이름과 lore의 <key>를 값으로 바꿈 */
    public SnowItemImpl with(String key, Object value) {
        transforms.add(text -> text.with(key, value));
        return this;
    }

    public SnowItemImpl raw(String key, String mini) {
        transforms.add(text -> text.raw(key, mini));
        return this;
    }

    @Override
    public ItemStack build() {
        return SnowItem.super.build();
    }

    // ---- 인챈트 ----
    public SnowItemImpl enchant(Enchantment enchantment, int level) {
        return step((m, c) -> m.addEnchant(enchantment, level, true));
    }

    public SnowItemImpl removeEnchant(Enchantment enchantment) {
        return step((m, c) -> m.removeEnchant(enchantment));
    }

    public SnowItemImpl clearEnchants() {
        return step((m, c) -> m.removeEnchantments());
    }

    public SnowItemImpl storedEnchant(Enchantment enchantment, int level) {
        return meta(EnchantmentStorageMeta.class, m -> m.addStoredEnchant(enchantment, level, true));
    }

    public SnowItemImpl glow() { return glint(true); }

    /** true 강제 반짝임, false 강제 끔, null 기본값 */
    public SnowItemImpl glint(Boolean glint) {
        return step((m, c) -> m.setEnchantmentGlintOverride(glint));
    }

    // ---- 플래그와 표시 ----
    public SnowItemImpl flags(ItemFlag... flags) {
        return step((m, c) -> m.addItemFlags(flags));
    }

    public SnowItemImpl hideAll() {
        return flags(ItemFlag.values());
    }

    public SnowItemImpl hideTooltip() {
        return step((m, c) -> m.setHideTooltip(true));
    }

    public SnowItemImpl tooltipStyle(String key) {
        return step((m, c) -> m.setTooltipStyle(NamespacedKey.fromString(key)));
    }

    // ---- 내구도 ----
    public SnowItemImpl unbreakable() { return unbreakable(true); }

    public SnowItemImpl unbreakable(boolean value) {
        return step((m, c) -> m.setUnbreakable(value));
    }

    public SnowItemImpl damage(int damage) {
        return meta(Damageable.class, m -> m.setDamage(damage));
    }

    public SnowItemImpl maxDamage(int maxDamage) {
        return meta(Damageable.class, m -> m.setMaxDamage(maxDamage));
    }

    public SnowItemImpl repairCost(int cost) {
        return meta(Repairable.class, m -> m.setRepairCost(cost));
    }

    // ---- 데이터 컴포넌트 ----
    @SuppressWarnings("deprecation")
    public SnowItemImpl customModelData(int value) {
        return step((m, c) -> m.setCustomModelData(value));
    }

    public SnowItemImpl itemModel(String key) {
        return step((m, c) -> m.setItemModel(NamespacedKey.fromString(key)));
    }

    public SnowItemImpl maxStackSize(int size) {
        return step((m, c) -> m.setMaxStackSize(size));
    }

    public SnowItemImpl rarity(ItemRarity rarity) {
        return step((m, c) -> m.setRarity(rarity));
    }

    public SnowItemImpl enchantable(int value) {
        return step((m, c) -> m.setEnchantable(value));
    }

    public SnowItemImpl glider(boolean value) {
        return step((m, c) -> m.setGlider(value));
    }

    // ---- 속성 ----
    public SnowItemImpl attribute(Attribute attribute, double amount) {
        return attribute(attribute, amount, AttributeModifier.Operation.ADD_NUMBER, null);
    }

    @SuppressWarnings({"removal"})
    public SnowItemImpl attribute(Attribute attribute, double amount, AttributeModifier.Operation operation, EquipmentSlot slot) {
        // 같은 입력이면 같은 아이템이 되도록 키는 순번으로 고정
        String key = "snowlib:modifier_" + modifiers++;
        UUID id = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
        return attribute(attribute, new AttributeModifier(id, key, amount, operation, slot));
    }

    public SnowItemImpl attribute(Attribute attribute, AttributeModifier modifier) {
        return step((m, c) -> m.addAttributeModifier(attribute, modifier));
    }

    public SnowItemImpl clearAttributes() {
        return step((m, c) -> m.setAttributeModifiers(null));
    }

    // ---- PDC ----
    public <P, C> SnowItemImpl data(NamespacedKey key, PersistentDataType<P, C> type, C value) {
        return step((m, c) -> m.getPersistentDataContainer().set(key, type, value));
    }

    public <P, C> SnowItemImpl data(Plugin plugin, String key, PersistentDataType<P, C> type, C value) {
        return data(new NamespacedKey(plugin, key), type, value);
    }

    public SnowItemImpl tag(Plugin plugin, String key, String value) {
        return data(plugin, key, PersistentDataType.STRING, value);
    }

    public SnowItemImpl tag(Plugin plugin, String key, int value) {
        return data(plugin, key, PersistentDataType.INTEGER, value);
    }

    public SnowItemImpl tag(Plugin plugin, String key, double value) {
        return data(plugin, key, PersistentDataType.DOUBLE, value);
    }

    public SnowItemImpl tag(Plugin plugin, String key, boolean value) {
        return data(plugin, key, PersistentDataType.BOOLEAN, value);
    }

    /** 커스텀 아이템 식별자. hasId로 확인 */
    public SnowItemImpl id(Plugin plugin, String id) {
        return data(SnowItem.ID_KEY, PersistentDataType.STRING, plugin.getName().toLowerCase(Locale.ROOT) + ":" + id.toLowerCase(Locale.ROOT));
    }

    // ---- 머리 ----
    public SnowItemImpl skullOwner(OfflinePlayer player) {
        return meta(SkullMeta.class, m -> m.setOwningPlayer(player));
    }

    /** base64 값, 텍스처 URL, 64자리 해시 모두 가능 */
    public SnowItemImpl skullTexture(String texture) {
        PlayerProfile profile = profile(texture);
        return meta(SkullMeta.class, m -> m.setOwnerProfile(profile));
    }

    // ---- 색, 포션, 책, 배너, 기타 ----
    /** 가죽 방어구와 포션에 적용 */
    public SnowItemImpl color(Color color) {
        return step((m, c) -> {
            if (m instanceof LeatherArmorMeta leather) leather.setColor(color);
            else if (m instanceof PotionMeta potion) potion.setColor(color);
        });
    }

    public SnowItemImpl color(int rgb) { return color(Color.fromRGB(rgb)); }

    public SnowItemImpl color(String hex) { return color(parseColor(hex)); }

    public SnowItemImpl potion(PotionType type) {
        return meta(PotionMeta.class, m -> m.setBasePotionType(type));
    }

    public SnowItemImpl effect(PotionEffect effect) {
        return meta(PotionMeta.class, m -> m.addCustomEffect(effect, true));
    }

    public SnowItemImpl book(String author, String title, String... pages) {
        return step((m, c) -> {
            if (!(m instanceof BookMeta book)) return;
            var text = SnowImpl.get().textAdapter();
            book.setAuthor(text.legacy(author));
            book.setTitle(text.legacy(title));
            for (String page : pages) {
                book.addPage(text.legacy(c.mini(SnowText.of(page))));
            }
        });
    }

    public SnowItemImpl banner(DyeColor color, PatternType type) {
        return meta(BannerMeta.class, m -> m.addPattern(new org.bukkit.block.banner.Pattern(color, type)));
    }

    public SnowItemImpl trim(TrimMaterial material, TrimPattern pattern) {
        return meta(ArmorMeta.class, m -> m.setTrim(new ArmorTrim(material, pattern)));
    }

    /** 폭죽은 power와 효과들, 폭죽 별은 첫 효과 */
    public SnowItemImpl firework(int power, FireworkEffect... effects) {
        return step((m, c) -> {
            if (m instanceof FireworkMeta firework) {
                firework.setPower(power);
                firework.addEffects(effects);
            } else if (m instanceof FireworkEffectMeta star && effects.length > 0) {
                star.setEffect(effects[0]);
            }
        });
    }

    // ---- 그 밖의 모든 ItemMeta는 여기서 직접 ----
    public SnowItemImpl meta(Consumer<ItemMeta> action) {
        return step((m, c) -> action.accept(m));
    }

    /** 해당 타입의 메타일 때만 실행 (예: CompassMeta, CrossbowMeta, BundleMeta) */
    public <M extends ItemMeta> SnowItemImpl meta(Class<M> type, Consumer<M> action) {
        return step((m, c) -> {
            if (type.isInstance(m)) action.accept(type.cast(m));
        });
    }

    /** context는 치환자와 PlaceholderAPI에 전달됨 (보통 받을 플레이어) */
    @Override
    public ItemStack build(CommandSender context) {
        ItemStack stack = base.clone();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack; // AIR
        Ctx ctx = new Ctx(context, text -> {
            SnowText result = text;
            for (UnaryOperator<SnowText> transform : transforms) result = transform.apply(result);
            return result;
        });
        var adapter = SnowImpl.get().textAdapter();
        if (name != null) adapter.displayName(meta, ctx.mini(name));
        if (itemName != null) adapter.itemName(meta, ctx.mini(itemName));
        if (loreSet) adapter.lore(meta, lore.stream().map(ctx::mini).toList());
        for (Step step : steps) step.apply(meta, ctx);
        stack.setItemMeta(meta);
        return stack;
    }

    /** 인벤토리에 넣고 남는 건 반환 */
    public Map<Integer, ItemStack> give(Player player) {
        return player.getInventory().addItem(build(player));
    }

    public void giveOrDrop(Player player) {
        give(player).values().forEach(left ->
                player.getWorld().dropItemNaturally(player.getLocation(), left));
    }

    // ---- 설정 파일에서 읽기 ----
    /**
     * 키: material, amount, name, item-name, lore, enchantments(이름: 레벨), flags, hide-all,
     * unbreakable, glow, custom-model-data, item-model, max-stack-size, rarity, damage,
     * repair-cost, color, skull-texture, potion, attributes(목록)
     */
    public static SnowItemImpl fromConfig(ConfigurationSection s) {
        String materialName = s.getString("material", "STONE");
        Material material = Material.matchMaterial(materialName);
        if (material == null) throw new IllegalArgumentException("알 수 없는 아이템: " + materialName);
        SnowItemImpl item = new SnowItemImpl(new ItemStack(material)).amount(s.getInt("amount", 1));
        if (s.contains("name")) item.name(s.getString("name", ""));
        if (s.contains("item-name")) item.itemName(s.getString("item-name", ""));
        if (s.contains("lore")) item.lore(s.getStringList("lore").toArray(String[]::new));

        ConfigurationSection enchants = s.getConfigurationSection("enchantments");
        if (enchants != null) {
            for (String key : enchants.getKeys(false)) {
                NamespacedKey id = NamespacedKey.fromString(key.toLowerCase(Locale.ROOT));
                Enchantment enchantment = id == null ? null : Registry.ENCHANTMENT.get(id);
                if (enchantment != null) item.enchant(enchantment, enchants.getInt(key, 1));
            }
        }
        for (String flag : s.getStringList("flags")) {
            try {
                item.flags(ItemFlag.valueOf(flag.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (s.getBoolean("hide-all")) item.hideAll();
        if (s.getBoolean("unbreakable")) item.unbreakable();
        if (s.getBoolean("glow")) item.glow();
        if (s.contains("custom-model-data")) item.customModelData(s.getInt("custom-model-data"));
        if (s.contains("item-model")) item.itemModel(s.getString("item-model", ""));
        if (s.contains("max-stack-size")) item.maxStackSize(s.getInt("max-stack-size"));
        if (s.contains("rarity")) {
            try {
                item.rarity(ItemRarity.valueOf(s.getString("rarity", "").toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (s.contains("damage")) item.damage(s.getInt("damage"));
        if (s.contains("repair-cost")) item.repairCost(s.getInt("repair-cost"));
        if (s.contains("color")) item.color(s.getString("color", "#ffffff"));
        if (s.contains("skull-texture")) item.skullTexture(s.getString("skull-texture", ""));
        if (s.contains("potion")) {
            NamespacedKey id = NamespacedKey.fromString(s.getString("potion", "").toLowerCase(Locale.ROOT));
            PotionType type = id == null ? null : Registry.POTION.get(id);
            if (type != null) item.potion(type);
        }
        for (Map<?, ?> map : s.getMapList("attributes")) {
            item.attributeFrom(map);
        }
        return item;
    }

    private void attributeFrom(Map<?, ?> map) {
        NamespacedKey id = NamespacedKey.fromString(String.valueOf(map.get("attribute")).toLowerCase(Locale.ROOT));
        Attribute attribute = id == null ? null : Registry.ATTRIBUTE.get(id);
        if (attribute == null || !(map.get("amount") instanceof Number amount)) return;
        AttributeModifier.Operation operation = AttributeModifier.Operation.ADD_NUMBER;
        if (map.get("operation") != null) {
            try {
                operation = AttributeModifier.Operation.valueOf(String.valueOf(map.get("operation")).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
            }
        }
        String slot = map.get("slot") == null ? "any"
                : String.valueOf(map.get("slot")).toLowerCase(Locale.ROOT);
        switch (slot) {
            case "hand" -> {
                attribute(attribute, amount.doubleValue(), operation, EquipmentSlot.HAND);
                attribute(attribute, amount.doubleValue(), operation, EquipmentSlot.OFF_HAND);
            }
            case "armor" -> {
                attribute(attribute, amount.doubleValue(), operation, EquipmentSlot.FEET);
                attribute(attribute, amount.doubleValue(), operation, EquipmentSlot.LEGS);
                attribute(attribute, amount.doubleValue(), operation, EquipmentSlot.CHEST);
                attribute(attribute, amount.doubleValue(), operation, EquipmentSlot.HEAD);
            }
            case "mainhand" -> attribute(attribute, amount.doubleValue(), operation, EquipmentSlot.HAND);
            case "offhand" -> attribute(attribute, amount.doubleValue(), operation, EquipmentSlot.OFF_HAND);
            case "any" -> attribute(attribute, amount.doubleValue(), operation, null);
            default -> {
                try {
                    attribute(attribute, amount.doubleValue(), operation,
                            EquipmentSlot.valueOf(slot.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {
                    attribute(attribute, amount.doubleValue(), operation, null);
                }
            }
        }
    }

    // ---- 내부 ----
    private SnowItemImpl step(Step step) {
        steps.add(step);
        return this;
    }

    private static Color parseColor(String hex) {
        String value = hex.startsWith("#") ? hex.substring(1) : hex;
        try {
            return Color.fromRGB(Integer.parseInt(value, 16));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("잘못된 색상: " + hex);
        }
    }

    private static PlayerProfile profile(String texture) {
        String url = texture.startsWith("http") ? texture
                : texture.matches("[0-9a-fA-F]{64}") ? "https://textures.minecraft.net/texture/" + texture
                : decodeUrl(texture);
        // 같은 텍스처는 같은 UUID여야 아이템이 합쳐짐
        PlayerProfile profile = Bukkit.createPlayerProfile(
                UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8)), "snowlib");
        PlayerTextures textures = profile.getTextures();
        try {
            textures.setSkin(URI.create(url).toURL());
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("잘못된 텍스처: " + texture, e);
        }
        profile.setTextures(textures);
        return profile;
    }

    private static String decodeUrl(String base64) {
        String json = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
        Matcher matcher = TEXTURE_URL.matcher(json);
        if (!matcher.find()) throw new IllegalArgumentException("텍스처 URL을 찾을 수 없습니다.");
        return matcher.group(1);
    }
}