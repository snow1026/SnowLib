package io.github.lumpq.snowlib.item;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.component.SnowComponent;
import io.github.lumpq.snowlib.pack.ArmorTexture;
import io.github.lumpq.snowlib.pack.ItemTexture;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.banner.PatternType;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionType;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Bukkit {@link ItemStack}를 선언형으로 구성하는 fluent builder입니다.
 *
 * <p>대부분의 변경은 {@link #build(CommandSender)} 시점에 복제본에 적용되므로 원본 스택은 보존됩니다.
 * 텍스트 속성은 {@link SnowText}와 동일하게 일반 변수 치환 및 sender별 placeholder를 지원합니다.
 *
 * <pre>{@code
 * ItemStack sword = SnowItem.of(Material.DIAMOND_SWORD)
 *         .name("<aqua>서리 검")
 *         .lore("<gray>소유자: <player>")
 *         .enchant(Enchantment.SHARPNESS, 5)
 *         .id(plugin, "frost_sword")
 *         .build(player);
 * }</pre>
 *
 * <p>메서드는 이 builder를 직접 변경하고 같은 객체를 반환합니다. 공유하는 builder를 변형하려면 먼저 {@link #copy()}를 호출하세요.
 * 재료와 맞지 않는 전용 설정(예: 검에 {@link #potion(PotionType)})은 오류 없이 무시됩니다.
 *
 * <p>일부 기능은 최신 서버에서만 지원됩니다. 지원하지 않는 서버에서는 기능별로 경고를 한 번 기록하고 무시합니다.
 */
@SuppressWarnings({"unused", "UnusedReturnValue", "UnstableApiUsage"})
public interface SnowItem extends SnowComponent<SnowItem, ItemStack> {
    /** 아이템 custom ID를 저장할 때 사용하는 SnowLibrary PDC key입니다. */
    NamespacedKey ID_KEY = Objects.requireNonNull(NamespacedKey.fromString("snowlib:id"));

    // ---- 생성 ----
    /**
     * 새 재료의 기본값으로 아이템 builder를 생성합니다.
     *
     * @param material 결과 아이템의 재료
     * @return 새 아이템 builder
     */
    static SnowItem of(Material material) {
        return SnowProvider.get().item(material);
    }

    /**
     * 기존 아이템을 복사해 수정할 builder를 생성합니다.
     * 이름이나 lore를 설정하면 기존 해당 값은 대체됩니다.
     *
     * @param item 복사할 아이템
     * @return 원본과 분리된 아이템 builder
     */
    static SnowItem of(ItemStack item) {
        return SnowProvider.get().item(item);
    }

    /**
     * Bukkit material 이름 또는 key로 새 아이템 builder를 생성합니다.
     *
     * @param materialName material 상수명 또는 Bukkit이 인식하는 key
     * @return 새 아이템 builder
     * @throws IllegalArgumentException material을 찾을 수 없는 경우
     */
    static SnowItem of(String materialName) {
        Material material = Material.matchMaterial(materialName);
        if (material == null) throw new IllegalArgumentException("알 수 없는 아이템: " + materialName);
        return of(material);
    }

    /**
     * builder를 callback에서 구성하고 완성된 아이템을 반환하는 편의 메서드입니다.
     *
     * @param material 기본 재료
     * @param block 아이템 구성 callback
     * @return 구성된 아이템 스택
     */
    static ItemStack build(Material material, Consumer<SnowItem> block) {
        SnowItem item = of(material);
        block.accept(item);
        return item.build();
    }

    /**
     * 기존 스택의 복사본을 callback에서 편집하고 완성된 아이템을 반환합니다.
     *
     * @param stack 편집할 원본 스택
     * @param block 아이템 구성 callback
     * @return 편집된 복사본
     */
    static ItemStack edit(ItemStack stack, Consumer<SnowItem> block) {
        SnowItem item = of(stack);
        block.accept(item);
        return item.build();
    }

    // ---- 커스텀 아이템 식별 / PDC 읽기 ----
    /**
     * 아이템에 저장된 SnowLibrary 커스텀 ID를 읽습니다.
     *
     * @param item 검사할 스택
     * @return {@link #id(Plugin, String)}로 저장한 {@code plugin:id} 값; 값이 없으면 {@code null}
     */
    static String idOf(ItemStack item) {
        return get(item, ID_KEY, PersistentDataType.STRING);
    }

    /**
     * 아이템이 지정 플러그인의 커스텀 ID를 갖는지 확인합니다.
     *
     * @param item 검사할 스택
     * @param plugin ID의 namespace로 사용할 플러그인
     * @param id 플러그인 내부 ID
     * @return 저장된 식별자가 일치하면 {@code true}
     */
    static boolean hasId(ItemStack item, Plugin plugin, String id) {
        return (plugin.getName().toLowerCase(Locale.ROOT) + ":" + id.toLowerCase(Locale.ROOT)).equals(idOf(item));
    }

    /**
     * 아이템 PDC에서 typed 값을 읽습니다.
     *
     * @param item 조회할 스택; {@code null}이거나 메타가 없으면 {@code null}
     * @param key PDC key
     * @param type Bukkit persistent data type
     * @param <P> primitive 저장 타입
     * @param <C> 복합 Java 타입
     * @return 저장된 값 또는 없는 경우 {@code null}
     */
    static <P, C> C get(ItemStack item, NamespacedKey key, PersistentDataType<P, C> type) {
        if (item == null || !item.hasItemMeta()) return null;
        return Objects.requireNonNull(item.getItemMeta()).getPersistentDataContainer().get(key, type);
    }

    /**
     * 플러그인 namespace와 문자열 key를 이용해 PDC 값을 읽습니다.
     *
     * @param item 조회할 스택
     * @param plugin namespace 소유 플러그인
     * @param key namespace 내 key
     * @param type Bukkit persistent data type
     * @param <P> primitive 저장 타입
     * @param <C> 복합 Java 타입
     * @return 저장된 값 또는 없는 경우 {@code null}
     */
    static <P, C> C get(ItemStack item, Plugin plugin, String key, PersistentDataType<P, C> type) {
        return get(item, new NamespacedKey(plugin, key), type);
    }

    // ---- 글로 저장 ----
    /**
     * 아이템의 모든 데이터를 글로 바꿉니다. 데이터베이스나 설정 파일에 저장할 때 씁니다.
     *
     * @param item 아이템
     * @return {@link #load}로 되돌릴 수 있는 글
     */
    static String save(ItemStack item) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("item", item);
        return yaml.saveToString();
    }

    /**
     * {@link #save}로 바꾼 글을 아이템으로 되돌립니다. 더 새로운 Minecraft에서 저장한 아이템은 읽을 수 없습니다.
     *
     * @param text 저장한 글
     * @return 아이템
     * @throws IllegalArgumentException 아이템이 아닌 글인 경우
     */
    static ItemStack load(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException e) {
            throw new IllegalArgumentException("아이템을 읽을 수 없습니다.", e);
        }
        ItemStack item = yaml.getItemStack("item");
        if (item == null) throw new IllegalArgumentException("아이템이 들어 있지 않습니다.");
        return item;
    }

    // ---- 결과 ----
    /**
     * context 없이 완성 아이템을 반환하는 {@link #build(CommandSender)}의 편의 별칭입니다.
     *
     * @return 완성된 아이템 스택
     */
    default ItemStack item() { return build(); }

    /**
     * context를 지정해 완성 아이템을 반환하는 {@link #build(CommandSender)}의 별칭입니다.
     *
     * @param context sender별 텍스트 치환에 사용할 context
     * @return 완성된 아이템 스택
     */
    default ItemStack item(CommandSender context) { return build(context); }

    /**
     * 같은 아이템 builder에 적용할 구성 callback을 실행합니다.
     *
     * @param block 현재 builder를 구성할 callback
     * @return fluent builder
     */
    SnowItem configure(Consumer<SnowItem> block);

    /**
     * 플레이어를 context로 아이템을 완성해 설정된 수량만큼 인벤토리에 추가합니다.
     *
     * @param player 받을 플레이어
     * @return 인벤토리에 들어가지 못한 나머지 스택; 모두 들어갔으면 빈 맵
     */
    Map<Integer, ItemStack> give(Player player);

    /**
     * 아이템을 인벤토리에 넣고 공간이 부족한 수량은 플레이어 위치에 떨어뜨립니다.
     *
     * @param player 받을 플레이어
     */
    void giveOrDrop(Player player);

    // ---- 기본 ----
    /**
     * 아이템 재료를 변경합니다.
     *
     * @param material 새 재료
     * @return fluent item builder
     */
    SnowItem type(Material material);

    /**
     * 스택 수량을 설정합니다. 재료별 최대 스택 수량으로 자동 조정하지 않습니다.
     *
     * @param amount 스택 수량
     * @return fluent item builder
     */
    SnowItem amount(int amount);

    // ---- 텍스트 ----
    /**
     * MiniMessage 표시 이름을 지정합니다. 기존 display name을 대체합니다.
     *
     * @param mini 표시 이름 template
     * @return fluent item builder
     */
    SnowItem name(String mini);

    /**
     * 치환 변수를 포함할 수 있는 표시 이름을 지정합니다.
     *
     * @param text 표시 이름 텍스트
     * @return fluent item builder
     */
    SnowItem name(SnowText text);

    /**
     * 모루 변경 이후에도 유지되는 item name 컴포넌트를 지정합니다.
     *
     * @param mini item name template
     * @return fluent item builder
     */
    SnowItem itemName(String mini);

    /**
     * 치환 변수를 포함할 수 있는 item name 컴포넌트를 지정합니다.
     *
     * @param text item name 텍스트
     * @return fluent item builder
     */
    SnowItem itemName(SnowText text);

    /**
     * lore 전체를 교체합니다. 각 문자열은 한 줄이며 개행 문자는 추가 행으로 분리될 수 있습니다.
     *
     * @param lines lore 행 문자열
     * @return fluent item builder
     */
    SnowItem lore(String... lines);

    /**
     * MiniMessage 객체 목록으로 lore 전체를 교체합니다.
     *
     * @param lines 치환 가능한 lore 행
     * @return fluent item builder
     */
    SnowItem lore(List<SnowText> lines);

    /**
     * 현재 lore 끝에 행을 추가합니다. 기존 아이템으로 만들었다면 그 아이템의 lore도 그대로 남습니다. 문자열 안의 개행은 별도 행으로 나뉩니다.
     *
     * @param lines 추가할 행 문자열
     * @return fluent item builder
     */
    SnowItem addLore(String... lines);

    /**
     * lore를 빈 목록으로 교체합니다.
     *
     * @return fluent item builder
     */
    SnowItem clearLore();

    // ---- 인챈트 ----
    /**
     * 기존 레벨을 덮어쓰고 지정 인챈트를 추가합니다.
     *
     * @param enchantment 추가할 인챈트
     * @param level 인챈트 레벨
     * @return fluent item builder
     */
    SnowItem enchant(Enchantment enchantment, int level);

    /**
     * 이름으로 인챈트를 추가합니다. 바닐라와 {@link io.github.lumpq.snowlib.system.CustomEnchant 커스텀 인챈트}를 모두 쓸 수 있습니다.
     *
     * @param enchant {@code sharpness}나 {@code myplugin:vampire}; 없는 이름이면 콘솔에 알리고 건너뜀
     * @param level 인챈트 레벨
     * @return fluent item builder
     */
    SnowItem enchant(String enchant, int level);

    /**
     * 지정 인챈트를 제거합니다.
     *
     * @param enchantment 제거할 인챈트
     * @return fluent item builder
     */
    SnowItem removeEnchant(Enchantment enchantment);

    /**
     * 일반 인챈트를 모두 제거합니다.
     *
     * @return fluent item builder
     */
    SnowItem clearEnchants();

    /**
     * enchanted book의 저장 인챈트를 추가합니다.
     *
     * @param enchantment 추가할 인챈트
     * @param level 저장할 인챈트 레벨
     * @return fluent item builder
     */
    SnowItem storedEnchant(Enchantment enchantment, int level);

    /**
     * enchantment가 없어도 기본 인챈트 glint를 강제로 표시합니다.
     *
     * @return fluent item builder
     */
    SnowItem glow();

    /**
     * enchantment glint 표시 override를 설정합니다.
     *
     * @param glint {@code true} 강제 표시, {@code false} 강제 숨김, {@code null} 기본 동작
     * @return fluent item builder
     */
    SnowItem glint(Boolean glint);

    // ---- 표시와 내구도 ----
    /**
     * 지정한 tooltip flag를 추가합니다.
     *
     * @param flags 추가할 tooltip flags
     * @return fluent item builder
     */
    SnowItem flags(ItemFlag... flags);

    /**
     * Bukkit이 제공하는 모든 {@link ItemFlag}를 추가합니다.
     *
     * @return fluent item builder
     */
    SnowItem hideAll();

    /**
     * 아이템 tooltip 전체 숨김 설정을 활성화합니다.
     *
     * @return fluent item builder
     */
    SnowItem hideTooltip();

    /**
     * tooltip style namespaced key를 설정합니다. 1.21.3 미만 서버에서는 무시됩니다.
     *
     * @param key {@code namespace:path} 형식의 key; 형식이 잘못되면 style이 해제됨
     * @return fluent item builder
     */
    SnowItem tooltipStyle(String key);

    /**
     * 아이템을 unbreakable로 표시합니다.
     *
     * @return fluent item builder
     */
    SnowItem unbreakable();

    /**
     * 아이템의 unbreakable 상태를 설정합니다.
     *
     * @param value unbreakable 여부
     * @return fluent item builder
     */
    SnowItem unbreakable(boolean value);

    /**
     * damageable 메타데이터의 현재 손상도를 설정합니다.
     *
     * @param damage 현재 손상도
     * @return fluent item builder
     */
    SnowItem damage(int damage);

    /**
     * damageable 메타데이터의 최대 내구도를 설정합니다.
     *
     * @param maxDamage 최대 내구도
     * @return fluent item builder
     */
    SnowItem maxDamage(int maxDamage);

    /**
     * 수리 가능한 아이템의 모루 수리 비용을 설정합니다.
     *
     * @param cost 수리 비용
     * @return fluent item builder
     */
    SnowItem repairCost(int cost);

    // ---- 데이터 컴포넌트 ----
    /**
     * custom model data를 float 목록으로 설정합니다.
     * 1.21.4 미만 서버에서는 첫 값이 정수로 사용됩니다.
     *
     * @param values model data 값 목록
     * @return fluent item builder
     */
    SnowItem customModelData(float... values);

    /**
     * 정수 하나로 custom model data를 설정하는 편의 메서드입니다.
     *
     * @param value 정수형 custom model data
     * @return fluent item builder
     */
    default SnowItem customModelData(int value) {
        return customModelData((float) value);
    }

    /**
     * custom model data의 문자열 목록을 설정합니다. 1.21.4 미만 서버에서는 무시됩니다.
     *
     * @param values 문자열 값 목록
     * @return fluent item builder
     */
    SnowItem customModelDataStrings(String... values);

    /**
     * namespaced item model key를 설정합니다. 1.21.3 미만 서버에서는 무시됩니다.
     *
     * @param key {@code namespace:path} 형식의 key; 형식이 잘못되면 model이 해제됨
     * @return fluent item builder
     */
    SnowItem itemModel(String key);

    /**
     * 서버 리소스팩의 텍스처나 3D 모델을 적용합니다. 서버 버전에 맞춰 item model 또는 custom model data를 설정하므로
     * {@link #itemModel(String)}, {@link #customModelData(float...)}와 함께 쓰면 나중에 호출한 값이 적용됩니다.
     *
     * @param texture 적용할 아이템 텍스처
     * @return fluent item builder
     */
    SnowItem texture(ItemTexture texture);

    /**
     * 입었을 때의 모습을 바꿉니다. 장착 부위는 재료(투구, 흉갑, 레깅스, 신발, 겉날개)로 정하며, 그 외 재료에서는 경고 후 무시합니다.
     * 겉날개에는 날개 이미지만, 나머지에는 갑옷 이미지만 적용됩니다.
     * 1.21.3 미만 서버에서는 무시됩니다.
     *
     * @param texture 적용할 갑옷 텍스처
     * @return fluent item builder
     */
    SnowItem armor(ArmorTexture texture);

    /**
     * 지정한 부위에 장착할 수 있게 만들고 입었을 때의 모습을 정합니다. 갑옷이 아닌 재료에도 쓸 수 있습니다.
     * 1.21.3 미만 서버에서는 무시됩니다.
     *
     * @param texture 적용할 갑옷 텍스처
     * @param slot 장착 부위
     * @return fluent item builder
     */
    SnowItem armor(ArmorTexture texture, EquipmentSlot slot);

    /**
     * 아이템의 최대 스택 수량을 설정합니다.
     *
     * @param size 최대 스택 수량
     * @return fluent item builder
     */
    SnowItem maxStackSize(int size);

    /**
     * 아이템 rarity를 설정합니다.
     *
     * @param rarity 적용할 rarity
     * @return fluent item builder
     */
    SnowItem rarity(ItemRarity rarity);

    /**
     * 아이템 enchantable 값을 설정합니다. 1.21.3 미만 서버에서는 무시됩니다.
     *
     * @param value enchantable 값
     * @return fluent item builder
     */
    SnowItem enchantable(int value);

    /**
     * 아이템 glider 컴포넌트 값을 설정합니다. 1.21.3 미만 서버에서는 무시됩니다.
     *
     * @param value glider 활성 여부
     * @return fluent item builder
     */
    SnowItem glider(boolean value);

    // ---- 속성 ----
    /**
     * 기본 ADD_NUMBER 연산 및 전체 장착 슬롯에 적용하는 속성 modifier를 추가합니다.
     *
     * <p>modifier key는 재료, 이름과 modifier 설정으로 자동 생성되므로 투구와 흉갑처럼 서로 다른 아이템의 효과는 합산됩니다.
     * 서버는 같은 속성에서 key가 같은 modifier를 하나만 적용하므로, 똑같은 아이템을 양손에 들면 한 번만 적용됩니다.
     *
     * @param attribute 변경할 attribute
     * @param amount modifier 값
     * @return fluent item builder
     */
    SnowItem attribute(Attribute attribute, double amount);

    /**
     * 지정 연산과 장착 슬롯을 사용하는 속성 modifier를 생성해 추가합니다.
     * {@code slot}이 {@code null}이면 모든 슬롯으로 취급합니다.
     * 리터럴 {@code null}은 {@link EquipmentSlotGroup} 오버로드와 모호하므로 {@link EquipmentSlotGroup#ANY}를 사용하세요.
     *
     * @param attribute 변경할 attribute
     * @param amount modifier 값
     * @param operation modifier 연산
     * @param slot 적용할 장착 슬롯
     * @return fluent item builder
     */
    SnowItem attribute(Attribute attribute, double amount, AttributeModifier.Operation operation, EquipmentSlot slot);

    /**
     * 지정 연산과 장착 슬롯 그룹을 사용하는 속성 modifier를 생성해 추가합니다.
     * 모든 슬롯은 {@link EquipmentSlotGroup#ANY}, 양손은 {@link EquipmentSlotGroup#HAND},
     * 방어구 전체는 {@link EquipmentSlotGroup#ARMOR}를 사용합니다.
     *
     * @param attribute 변경할 attribute
     * @param amount modifier 값
     * @param operation modifier 연산
     * @param slot 적용할 장착 슬롯 그룹
     * @return fluent item builder
     */
    SnowItem attribute(Attribute attribute, double amount, AttributeModifier.Operation operation, EquipmentSlotGroup slot);

    /**
     * Bukkit attribute modifier를 지정 속성에 추가합니다. 동시에 장착하는 아이템끼리는 modifier key가 달라야 합니다.
     *
     * @param attribute 변경할 attribute
     * @param modifier 추가할 modifier
     * @return fluent item builder
     */
    SnowItem attribute(Attribute attribute, AttributeModifier modifier);

    /**
     * 아이템의 attribute modifier를 모두 제거합니다.
     *
     * @return fluent item builder
     */
    SnowItem clearAttributes();

    // ---- PDC ----
    /**
     * 지정 key와 타입으로 PDC 값을 기록합니다.
     *
     * @param key persistent data key
     * @param type Bukkit persistent data type
     * @param value 기록할 값
     * @param <P> primitive 저장 타입
     * @param <C> 복합 Java 타입
     * @return fluent item builder
     */
    <P, C> SnowItem data(NamespacedKey key, PersistentDataType<P, C> type, C value);

    /**
     * 플러그인 namespace의 key와 타입으로 PDC 값을 기록합니다.
     *
     * @param plugin key namespace를 소유한 플러그인
     * @param key namespace 안의 key 이름
     * @param type Bukkit persistent data type
     * @param value 기록할 값
     * @param <P> primitive 저장 타입
     * @param <C> 복합 Java 타입
     * @return fluent item builder
     */
    <P, C> SnowItem data(Plugin plugin, String key, PersistentDataType<P, C> type, C value);

    /**
     * 플러그인 namespace로 문자열 태그를 기록합니다.
     *
     * @param plugin namespace 소유 플러그인
     * @param key namespace 내 key
     * @param value 문자열 값
     * @return fluent item builder
     */
    SnowItem tag(Plugin plugin, String key, String value);

    /**
     * 플러그인 namespace로 정수 태그를 기록합니다.
     *
     * @param plugin namespace 소유 플러그인
     * @param key namespace 내 key
     * @param value 정수 값
     * @return fluent item builder
     */
    SnowItem tag(Plugin plugin, String key, int value);

    /**
     * 플러그인 namespace로 실수 태그를 기록합니다.
     *
     * @param plugin namespace 소유 플러그인
     * @param key namespace 내 key
     * @param value 실수 값
     * @return fluent item builder
     */
    SnowItem tag(Plugin plugin, String key, double value);

    /**
     * 플러그인 namespace로 boolean 태그를 기록합니다.
     *
     * @param plugin namespace 소유 플러그인
     * @param key namespace 내 key
     * @param value boolean 값
     * @return fluent item builder
     */
    SnowItem tag(Plugin plugin, String key, boolean value);

    /**
     * {@code plugin-name:id} 형식의 SnowLibrary 커스텀 아이템 식별자를 기록합니다.
     *
     * @param plugin ID namespace로 사용할 플러그인
     * @param id 플러그인 내부 아이템 ID
     * @return fluent item builder
     */
    SnowItem id(Plugin plugin, String id);

    // ---- 머리, 색, 포션, 책, 배너, 기타 ----
    /**
     * player head 소유자를 설정합니다.
     *
     * @param player head texture를 가져올 offline player
     * @return fluent item builder
     */
    SnowItem skullOwner(OfflinePlayer player);

    /**
     * player profile texture를 적용합니다. base64 문자열, texture URL 또는 64자리 hash를 받습니다.
     *
     * @param texture 적용할 texture 정보
     * @return fluent item builder
     * @throws IllegalArgumentException 입력에서 올바른 texture URL을 얻을 수 없는 경우
     */
    SnowItem skullTexture(String texture);

    /**
     * 가죽 방어구 또는 potion meta가 지원하는 색을 설정합니다. 다른 meta 유형에서는 변경하지 않습니다.
     *
     * @param color 적용할 Bukkit color
     * @return fluent item builder
     */
    SnowItem color(Color color);

    /**
     * 24-bit RGB 정수로 지원되는 meta 색을 설정합니다.
     *
     * @param rgb 24-bit RGB 값
     * @return fluent item builder
     */
    SnowItem color(int rgb);

    /**
     * {@code #RRGGBB} 또는 {@code RRGGBB} 문자열로 지원되는 meta 색을 설정합니다.
     *
     * @param hex 16진수 색상 문자열
     * @return fluent item builder
     * @throws IllegalArgumentException 색상 형식이 잘못된 경우
     */
    SnowItem color(String hex);

    /**
     * potion meta의 base potion type을 설정합니다.
     *
     * @param type potion type
     * @return fluent item builder
     */
    SnowItem potion(PotionType type);

    /**
     * potion meta에 custom effect를 추가하고 동일 타입 effect를 교체합니다.
     *
     * @param effect 추가할 potion effect
     * @return fluent item builder
     */
    SnowItem effect(PotionEffect effect);

    /**
     * 책의 저자와 제목을 설정하고 페이지를 뒤에 추가합니다. 모두 MiniMessage 색·서식을 사용할 수 있지만
     * 변수와 placeholder는 페이지에만 적용됩니다. hover·click 등 legacy 형식에 없는 기능은 제거됩니다.
     *
     * @param author 책 저자
     * @param title 책 제목
     * @param pages 페이지별 MiniMessage 문자열
     * @return fluent item builder
     */
    SnowItem book(String author, String title, String... pages);

    /**
     * banner meta에 지정 색상·패턴을 추가합니다.
     *
     * @param color pattern 색상
     * @param type pattern 종류
     * @return fluent item builder
     */
    SnowItem banner(DyeColor color, PatternType type);

    /**
     * armor meta에 trim을 설정합니다.
     *
     * @param material trim 재료
     * @param pattern trim pattern
     * @return fluent item builder
     */
    SnowItem trim(TrimMaterial material, TrimPattern pattern);

    /**
     * firework meta의 power와 효과를 설정하거나 firework star에 첫 효과를 설정합니다.
     *
     * @param power firework 비행 단계
     * @param effects 추가할 firework 효과
     * @return fluent item builder
     */
    SnowItem firework(int power, FireworkEffect... effects);

    // ---- 나머지 모든 ItemMeta ----
    /**
     * build 시점에 전체 {@link ItemMeta}를 직접 변경할 callback을 추가합니다.
     *
     * @param action item meta 변경 callback
     * @return fluent item builder
     */
    SnowItem meta(Consumer<ItemMeta> action);

    /**
     * 메타가 지정 subtype일 때만 실행할 callback을 추가합니다.
     *
     * @param type 필요한 Bukkit meta subtype
     * @param action 해당 subtype의 변경 callback
     * @param <M> meta subtype
     * @return fluent builder
     */
    <M extends ItemMeta> SnowItem meta(Class<M> type, Consumer<M> action);
}
