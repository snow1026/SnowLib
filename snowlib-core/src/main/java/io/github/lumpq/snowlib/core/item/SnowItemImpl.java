package io.github.lumpq.snowlib.core.item;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.util.Suggest;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ArmorTexture;
import io.github.lumpq.snowlib.pack.ItemTexture;
import io.github.lumpq.snowlib.system.CustomEnchant;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.banner.PatternType;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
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

@SuppressWarnings({"unused", "UnstableApiUsage"})
public final class SnowItemImpl implements SnowItem {
    private static final Pattern TEXTURE_URL = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");

    private static final Pattern LEADING_TAGS = Pattern.compile("^(?:<[a-z#][^<>]*>)*");

    private interface Step {
        void apply(ItemMeta meta, Ctx ctx);
    }

    private record Ctx(CommandSender sender, Function<SnowText, SnowText> texts, String identity, Material type) {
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
    private final Map<String, Integer> customEnchants = new LinkedHashMap<>();
    private boolean loreSet; // 아이템에 원래 있던 lore를 지움. addLore만 쓰면 false이고 원래 lore 끝에 더함
    private int modifiers;

    public SnowItemImpl(ItemStack base) {
        this.base = base;
    }

    @Override
    public SnowItemImpl configure(Consumer<SnowItem> block) {
        block.accept(this);
        return this;
    }

    @Override
    public SnowItemImpl copy() {
        SnowItemImpl copy = new SnowItemImpl(base.clone());
        copy.transforms.addAll(transforms);
        copy.steps.addAll(steps);
        copy.lore.addAll(lore);
        copy.customEnchants.putAll(customEnchants);
        copy.name = name;
        copy.itemName = itemName;
        copy.loreSet = loreSet;
        copy.modifiers = modifiers;
        return copy;
    }

    // ---- 기본 ----
    @Override
    public SnowItemImpl type(Material material) {
        base.setType(material);
        return this;
    }

    @Override
    public SnowItemImpl amount(int amount) {
        base.setAmount(amount);
        return this;
    }

    // ---- 텍스트 (MiniMessage, <키> 치환 지원) ----
    @Override
    public SnowItemImpl name(String mini) { return name(SnowText.of(mini)); }

    @Override
    public SnowItemImpl name(SnowText text) {
        name = text;
        return this;
    }

    /** 모루로 바꿔도 유지되는 기본 이름 (item_name) */
    @Override
    public SnowItemImpl itemName(String mini) { return itemName(SnowText.of(mini)); }

    @Override
    public SnowItemImpl itemName(SnowText text) {
        itemName = text;
        return this;
    }

    /** lore 전체를 교체. "\n"으로 줄 나누기 가능 */
    @Override
    public SnowItemImpl lore(String... lines) {
        lore.clear();
        loreSet = true;
        return addLore(lines);
    }

    @Override
    public SnowItemImpl lore(List<SnowText> lines) {
        lore.clear();
        lore.addAll(lines);
        loreSet = true;
        return this;
    }

    @Override
    public SnowItemImpl addLore(String... lines) {
        for (String line : lines) {
            for (String part : line.split("\n", -1)) lore.add(SnowText.of(part));
        }
        return this;
    }

    @Override
    public SnowItemImpl clearLore() {
        lore.clear();
        loreSet = true;
        return this;
    }

    /** 이름과 lore의 <key>를 값으로 바꿈 */
    @Override
    public SnowItemImpl with(String key, Object value) {
        transforms.add(text -> text.with(key, value));
        return this;
    }

    @Override
    public SnowItemImpl raw(String key, String mini) {
        transforms.add(text -> text.raw(key, mini));
        return this;
    }

    // ---- 인챈트 ----
    @Override
    public SnowItemImpl enchant(Enchantment enchantment, int level) {
        return step((m, c) -> m.addEnchant(enchantment, level, true));
    }

    @Override
    public SnowItemImpl removeEnchant(Enchantment enchantment) {
        return step((m, c) -> m.removeEnchant(enchantment));
    }

    @Override
    public SnowItemImpl clearEnchants() {
        return step((m, c) -> m.removeEnchantments());
    }

    @Override
    public SnowItemImpl storedEnchant(Enchantment enchantment, int level) {
        return meta(EnchantmentStorageMeta.class, m -> m.addStoredEnchant(enchantment, level, true));
    }

    @Override
    public SnowItemImpl glow() { return glint(true); }

    /** true 강제 반짝임, false 강제 끔, null 기본값 */
    @Override
    public SnowItemImpl glint(Boolean glint) {
        return step((m, c) -> m.setEnchantmentGlintOverride(glint));
    }

    // ---- 플래그와 표시 ----
    @Override
    public SnowItemImpl flags(ItemFlag... flags) {
        return step((m, c) -> m.addItemFlags(flags));
    }

    @Override
    public SnowItemImpl hideAll() {
        return flags(ItemFlag.values());
    }

    @Override
    public SnowItemImpl hideTooltip() {
        return step((m, c) -> m.setHideTooltip(true));
    }

    @Override
    public SnowItemImpl tooltipStyle(String key) {
        return step((m, c) -> SnowImpl.get().bridge().items().tooltipStyle(m, NamespacedKey.fromString(key)));
    }

    // ---- 내구도 ----
    @Override
    public SnowItemImpl unbreakable() { return unbreakable(true); }

    @Override
    public SnowItemImpl unbreakable(boolean value) {
        return step((m, c) -> m.setUnbreakable(value));
    }

    @Override
    public SnowItemImpl damage(int damage) {
        return meta(Damageable.class, m -> m.setDamage(damage));
    }

    @Override
    public SnowItemImpl maxDamage(int maxDamage) {
        return meta(Damageable.class, m -> m.setMaxDamage(maxDamage));
    }

    @Override
    public SnowItemImpl repairCost(int cost) {
        return meta(Repairable.class, m -> m.setRepairCost(cost));
    }

    // ---- 데이터 컴포넌트 (버전별 차이는 VersionBridge가 처리) ----
    @Override
    public SnowItemImpl customModelData(float... values) {
        return step((m, c) -> SnowImpl.get().bridge().items().customModelData(m, values));
    }

    @Override
    public SnowItemImpl customModelDataStrings(String... values) {
        return step((m, c) -> SnowImpl.get().bridge().items().customModelDataStrings(m, values));
    }

    @Override
    public SnowItemImpl itemModel(String key) {
        return step((m, c) -> SnowImpl.get().bridge().items().itemModel(m, NamespacedKey.fromString(key)));
    }

    @Override
    public SnowItemImpl texture(ItemTexture texture) {
        return step((m, c) -> SnowImpl.get().pack().apply(m, texture));
    }

    @Override
    public SnowItemImpl armor(ArmorTexture texture) {
        return step((m, c) -> {
            EquipmentSlot slot = wearSlot(c.type());
            if (slot != null) SnowImpl.get().pack().apply(m, texture, slot, c.type());
            else Bukkit.getLogger().warning("[SnowLibrary] " + c.type() + "의 장착 부위를 알 수 없습니다. armor(texture, slot)을 사용하세요.");
        });
    }

    @Override
    public SnowItemImpl armor(ArmorTexture texture, EquipmentSlot slot) {
        return step((m, c) -> SnowImpl.get().pack().apply(m, texture, slot, c.type()));
    }

    @Override
    public SnowItemImpl maxStackSize(int size) {
        return step((m, c) -> m.setMaxStackSize(size));
    }

    @Override
    public SnowItemImpl rarity(ItemRarity rarity) {
        return step((m, c) -> m.setRarity(rarity));
    }

    @Override
    public SnowItemImpl enchantable(int value) {
        return step((m, c) -> SnowImpl.get().bridge().items().enchantable(m, value));
    }

    @Override
    public SnowItemImpl glider(boolean value) {
        return step((m, c) -> SnowImpl.get().bridge().items().glider(m, value));
    }

    // ---- 속성 ----
    @Override
    public SnowItemImpl attribute(Attribute attribute, double amount) {
        return attribute(attribute, amount, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY);
    }

    @Override
    public SnowItemImpl attribute(Attribute attribute, double amount, AttributeModifier.Operation operation, EquipmentSlot slot) {
        return attribute(attribute, amount, operation, group(slot));
    }

    @Override
    public SnowItemImpl attribute(Attribute attribute, double amount, AttributeModifier.Operation operation, EquipmentSlotGroup slot) {
        int index = modifiers++;
        return step((m, c) -> m.addAttributeModifier(attribute, new AttributeModifier(
                modifierKey(c.identity(), index, amount, operation, slot), amount, operation, slot)));
    }

    @Override
    public SnowItemImpl attribute(Attribute attribute, AttributeModifier modifier) {
        return step((m, c) -> m.addAttributeModifier(attribute, modifier));
    }

    @Override
    public SnowItemImpl clearAttributes() {
        return step((m, c) -> m.setAttributeModifiers(null));
    }

    // ---- PDC ----
    @Override
    public <P, C> SnowItemImpl data(NamespacedKey key, PersistentDataType<P, C> type, C value) {
        return step((m, c) -> m.getPersistentDataContainer().set(key, type, value));
    }

    @Override
    public <P, C> SnowItemImpl data(Plugin plugin, String key, PersistentDataType<P, C> type, C value) {
        return data(new NamespacedKey(plugin, key), type, value);
    }

    @Override
    public SnowItemImpl tag(Plugin plugin, String key, String value) {
        return data(plugin, key, PersistentDataType.STRING, value);
    }

    @Override
    public SnowItemImpl tag(Plugin plugin, String key, int value) {
        return data(plugin, key, PersistentDataType.INTEGER, value);
    }

    @Override
    public SnowItemImpl tag(Plugin plugin, String key, double value) {
        return data(plugin, key, PersistentDataType.DOUBLE, value);
    }

    @Override
    public SnowItemImpl tag(Plugin plugin, String key, boolean value) {
        return data(plugin, key, PersistentDataType.BOOLEAN, value);
    }

    /** 커스텀 아이템 식별자. hasId로 확인 */
    @Override
    public SnowItemImpl id(Plugin plugin, String id) {
        return data(SnowItem.ID_KEY, PersistentDataType.STRING,
                plugin.getName().toLowerCase(Locale.ROOT) + ":" + id.toLowerCase(Locale.ROOT));
    }

    // ---- 머리 ----
    @Override
    public SnowItemImpl skullOwner(OfflinePlayer player) {
        return meta(SkullMeta.class, m -> m.setOwningPlayer(player));
    }

    /** base64 값, 텍스처 URL, 64자리 해시 모두 가능 */
    @Override
    public SnowItemImpl skullTexture(String texture) {
        PlayerProfile profile = profile(texture);
        return meta(SkullMeta.class, m -> m.setOwnerProfile(profile));
    }

    // ---- 색, 포션, 책, 배너, 기타 ----
    /** 가죽 방어구와 포션에 적용 */
    @Override
    public SnowItemImpl color(Color color) {
        return step((m, c) -> {
            if (m instanceof LeatherArmorMeta leather) leather.setColor(color);
            else if (m instanceof PotionMeta potion) potion.setColor(color);
        });
    }

    @Override
    public SnowItemImpl color(int rgb) { return color(Color.fromRGB(rgb)); }

    @Override
    public SnowItemImpl color(String hex) { return color(parseColor(hex)); }

    @Override
    public SnowItemImpl potion(PotionType type) {
        return meta(PotionMeta.class, m -> m.setBasePotionType(type));
    }

    @Override
    public SnowItemImpl effect(PotionEffect effect) {
        return meta(PotionMeta.class, m -> m.addCustomEffect(effect, true));
    }

    @Override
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

    @Override
    public SnowItemImpl banner(DyeColor color, PatternType type) {
        return meta(BannerMeta.class, m -> m.addPattern(new org.bukkit.block.banner.Pattern(color, type)));
    }

    @Override
    public SnowItemImpl trim(TrimMaterial material, TrimPattern pattern) {
        return meta(ArmorMeta.class, m -> m.setTrim(new ArmorTrim(material, pattern)));
    }

    /** 폭죽은 power와 효과들, 폭죽 별은 첫 효과 */
    @Override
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
    @Override
    public SnowItemImpl meta(Consumer<ItemMeta> action) {
        return step((m, c) -> action.accept(m));
    }

    /** 해당 타입의 메타일 때만 실행 (예: CompassMeta, CrossbowMeta, BundleMeta) */
    @Override
    public <M extends ItemMeta> SnowItemImpl meta(Class<M> type, Consumer<M> action) {
        return step((m, c) -> {
            if (type.isInstance(m)) action.accept(type.cast(m));
        });
    }

    // ---- 결과 ----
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
        }, stack.getType() + "|" + (name == null ? "" : name.template()) + "|" + (itemName == null ? "" : itemName.template()), stack.getType());
        var adapter = SnowImpl.get().textAdapter();
        if (name != null) adapter.displayName(meta, ctx.mini(name));
        if (itemName != null) adapter.itemName(meta, ctx.mini(itemName));
        List<String> lines = lore.stream().map(ctx::mini).flatMap(SnowItemImpl::lines).toList();
        if (loreSet) adapter.lore(meta, lines);
        else if (!lines.isEmpty()) adapter.addLore(meta, lines); // 아이템에 있던 설명은 그대로 둠
        for (Step step : steps) step.apply(meta, ctx);
        stack.setItemMeta(meta);
        for (Map.Entry<String, Integer> entry : customEnchants.entrySet()) {
            CustomEnchant enchant = SnowImpl.get().systems().enabled() ? CustomEnchant.fromId(entry.getKey()) : null;
            if (enchant != null && enchant.exists()) stack = enchant.apply(stack, entry.getValue());
            else warn("enchantments", entry.getKey(), java.util.stream.Stream.concat(java.util.stream.StreamSupport.stream(Registry.ENCHANTMENT.spliterator(), false).map(value -> value.getKey().getKey()),
                    SnowImpl.get().systems().enabled() ? CustomEnchant.all().stream().map(CustomEnchant::id) : java.util.stream.Stream.of()).toList());
        }
        return stack;
    }

    /** 여러 줄인 번역을 나눔. 앞에 적은 색은 모든 줄에 이어짐 */
    private static java.util.stream.Stream<String> lines(String built) {
        if (built.indexOf('\n') < 0) return java.util.stream.Stream.of(built);
        Matcher lead = LEADING_TAGS.matcher(built);
        String style = lead.find() ? lead.group() : "";
        String[] part = built.split("\n", -1);
        for (int i = 1; i < part.length; i++) part[i] = style + part[i];
        return Arrays.stream(part);
    }

    /** 인벤토리에 넣고 남는 건 반환 */
    @Override
    public Map<Integer, ItemStack> give(Player player) {
        return player.getInventory().addItem(build(player));
    }

    @Override
    public void giveOrDrop(Player player) {
        give(player).values().forEach(left ->
                player.getWorld().dropItemNaturally(player.getLocation(), left));
    }

    // ---- 설정 파일에서 읽기 ----
    /**
     * 키: material, amount, name, item-name, lore, enchantments(이름: 레벨), flags, hide-all,
     * unbreakable, glow, custom-model-data, item-model, texture, armor, max-stack-size, rarity, damage,
     * repair-cost, color, skull-texture, potion, attributes(목록)
     *
     * <p>attributes 항목: attribute, amount, operation(ADD_NUMBER 등), slot
     * (any, mainhand, offhand, hand, head, chest, legs, feet, armor, body)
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
                else item.customEnchants.put(key.toLowerCase(Locale.ROOT), enchants.getInt(key, 1)); // 커스텀 인챈트일 수 있으므로 만들 때 확인함
            }
        }
        for (String flag : s.getStringList("flags")) {
            try {
                item.flags(ItemFlag.valueOf(flag.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                warn("flags", flag, Arrays.stream(ItemFlag.values()).map(value -> value.name().toLowerCase(Locale.ROOT)).toList());
            }
        }
        if (s.getBoolean("hide-all")) item.hideAll();
        if (s.getBoolean("unbreakable")) item.unbreakable();
        if (s.getBoolean("glow")) item.glow();
        if (s.contains("custom-model-data")) item.customModelData((float) s.getDouble("custom-model-data"));
        if (s.contains("item-model")) item.itemModel(s.getString("item-model", ""));
        if (s.contains("texture")) item.texture(ItemTexture.fromId(s.getString("texture", "")));
        if (s.contains("armor")) item.armor(ArmorTexture.fromId(s.getString("armor", "")));
        if (s.contains("max-stack-size")) item.maxStackSize(s.getInt("max-stack-size"));
        if (s.contains("rarity")) {
            try {
                item.rarity(ItemRarity.valueOf(s.getString("rarity", "").toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                warn("rarity", s.getString("rarity"), List.of("common", "uncommon", "rare", "epic"));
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
            else warn("potion", s.getString("potion"), List.of());
        }
        for (Map<?, ?> map : s.getMapList("attributes")) {
            item.attributeFrom(map);
        }
        return item;
    }

    private void attributeFrom(Map<?, ?> map) {
        Attribute attribute = SnowImpl.get().bridge().registries()
                .attribute(String.valueOf(map.get("attribute"))).orElse(null);
        if (attribute == null) warn("attributes", String.valueOf(map.get("attribute")), SnowImpl.get().bridge().registries().attributeKeys().stream().map(key -> key.substring(key.indexOf(':') + 1)).toList());
        if (attribute == null || !(map.get("amount") instanceof Number amount)) return;
        AttributeModifier.Operation operation = AttributeModifier.Operation.ADD_NUMBER;
        if (map.get("operation") != null) {
            try {
                operation = AttributeModifier.Operation.valueOf(
                        String.valueOf(map.get("operation")).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
            }
        }
        EquipmentSlotGroup slot = map.get("slot") == null ? null
                : EquipmentSlotGroup.getByName(String.valueOf(map.get("slot")).toLowerCase(Locale.ROOT));
        attribute(attribute, amount.doubleValue(), operation, slot == null ? EquipmentSlotGroup.ANY : slot);
    }

    private static final Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 틀린 값 때문에 아이템 전체를 못 쓰게 하지는 않되, 조용히 넘어가지도 않음 */
    private static void warn(String key, String value, List<String> allowed) {
        if (WARNED.size() < 500 && WARNED.add(key + value)) Bukkit.getLogger().warning("[SnowLibrary] 아이템의 " + key + "에 쓸 수 없는 값 '" + value + "'을(를) 건너뜁니다." + Suggest.hint(String.valueOf(value), allowed));
    }

    @Override
    public SnowItemImpl enchant(String enchant, int level) {
        NamespacedKey id = NamespacedKey.fromString(enchant.toLowerCase(Locale.ROOT));
        Enchantment vanilla = id == null ? null : Registry.ENCHANTMENT.get(id);
        if (vanilla != null) return enchant(vanilla, level);
        customEnchants.put(enchant.toLowerCase(Locale.ROOT), level);
        return this;
    }

    // ---- 내부 ----
    private SnowItemImpl step(Step step) {
        steps.add(step);
        return this;
    }

    /**
     * 서버는 같은 속성에서 key가 같은 modifier를 하나만 적용하므로 아이템마다 다른 key를 씀.
     * 같은 설정의 아이템은 겹쳐져야 하므로 임의 값 대신 내용으로 만듦.
     */
    static NamespacedKey modifierKey(String identity, int index, double amount,
                                     AttributeModifier.Operation operation, EquipmentSlotGroup slot) {
        String source = identity + "|" + index + "|" + amount + "|" + operation.name() + "|" + slot;
        return Objects.requireNonNull(NamespacedKey.fromString(
                "snowlib:modifier_" + UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8))));
    }

    private static EquipmentSlot wearSlot(Material type) {
        String name = type.name();
        if (name.endsWith("_HELMET")) return EquipmentSlot.HEAD;
        if (name.endsWith("_CHESTPLATE") || name.equals("ELYTRA")) return EquipmentSlot.CHEST;
        if (name.endsWith("_LEGGINGS")) return EquipmentSlot.LEGS;
        return name.endsWith("_BOOTS") ? EquipmentSlot.FEET : null;
    }

    private static EquipmentSlotGroup group(EquipmentSlot slot) {
        if (slot == null) return EquipmentSlotGroup.ANY;
        return switch (slot) {
            case HAND -> EquipmentSlotGroup.MAINHAND;
            case OFF_HAND -> EquipmentSlotGroup.OFFHAND;
            case FEET -> EquipmentSlotGroup.FEET;
            case LEGS -> EquipmentSlotGroup.LEGS;
            case CHEST -> EquipmentSlotGroup.CHEST;
            case HEAD -> EquipmentSlotGroup.HEAD;
            default -> EquipmentSlotGroup.ANY;
        };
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
