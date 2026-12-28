package io.github.lumpq.snowlib.command;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.*;
import java.util.function.Predicate;

/**
 * Bukkit 게임 registry와 데이터 형식을 이용하는 명령 인자 팩토리입니다.
 *
 * <p>Registry 기반 값은 서버가 제공하는 registry를 조회하므로, 입력 키와 자동완성은 서버 버전에 따라 달라질 수 있습니다.
 */
@SuppressWarnings("unused")
public final class GameArguments {
    private static List<String> offlineNames = List.of();
    private static long offlineExpires;

    private GameArguments() {}

    /**
     * legacy material을 제외한 material 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return material key 자동완성을 제공하는 인자
     */
    public static Argument<Material> material(String name) {
        return materials(name, m -> true);
    }

    /**
     * 아이템으로 사용할 수 있는 재료만 허용하는 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return item material 인자
     */
    public static Argument<Material> item(String name) {
        return materials(name, Material::isItem);
    }

    /**
     * 블록 재료만 허용하는 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return block material 인자
     */
    public static Argument<Material> blockType(String name) {
        return materials(name, Material::isBlock);
    }

    /**
     * 사용자 필터를 만족하는 material 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @param filter 허용할 재료를 판별하는 조건; legacy 재료는 항상 제외됨
     * @return 조건에 맞는 registry key 자동완성을 제공하는 인자
     */
    public static Argument<Material> materials(String name, Predicate<Material> filter) {
        Predicate<Material> allowed = m -> !m.name().startsWith("LEGACY_") && filter.test(m);
        return Arguments.custom(name, (sender, input) -> {
            Material m = Material.matchMaterial(input);
            if (m == null || !allowed.test(m)) throw new CommandException("사용할 수 없는 값: " + input);
            return m;
        }).suggests(ctx -> Arrays.stream(Material.values())
                .filter(allowed)
                .map(m -> m.getKey().toString())
                .toList());
    }

    /**
     * Bukkit registry에서 key로 값을 조회하는 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @param registry 조회할 Bukkit registry
     * @param <T> registry 값 타입
     * @return namespace key를 파싱하고 registry 항목을 제안하는 인자
     */
    public static <T extends Keyed> Argument<T> registry(String name, Registry<T> registry) {
        return Arguments.custom(name, (sender, input) -> {
            NamespacedKey key = NamespacedKey.fromString(input.toLowerCase(Locale.ROOT));
            T value = key == null ? null : registry.get(key);
            if (value == null) throw new CommandException("알 수 없는 값: " + input);
            return value;
        }).suggests(ctx -> {
            List<String> keys = new ArrayList<>();
            registry.forEach(value -> keys.add(value.getKey().toString()));
            return keys;
        });
    }

    /**
     * Bukkit enchantment registry를 조회하는 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return enchantment registry 인자
     */
    public static Argument<Enchantment> enchantment(String name) {
        return registry(name, Registry.ENCHANTMENT);
    }

    /**
     * Bukkit potion effect registry를 조회하는 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return potion effect registry 인자
     */
    public static Argument<PotionEffectType> effect(String name) {
        return registry(name, Registry.EFFECT);
    }

    /**
     * Bukkit entity type registry를 조회하는 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return entity type registry 인자
     */
    public static Argument<EntityType> entityType(String name) {
        return registry(name, Registry.ENTITY_TYPE);
    }

    /**
     * Bukkit sound registry를 조회하는 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return sound registry 인자
     */
    public static Argument<Sound> sound(String name) {
        return Arguments.custom(name, (sender, input) -> Snow.get().lookup().sound(input)
                        .orElseThrow(() -> new CommandException("알 수 없는 소리: " + input))).suggests(ctx -> Snow.get().lookup().soundKeys());
    }

    /**
     * Bukkit biome registry를 조회하는 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return biome registry 인자
     */
    public static Argument<Biome> biome(String name) {
        return registry(name, Registry.BIOME);
    }

    /**
     * Bukkit attribute registry를 조회하는 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return attribute registry 인자
     */
    public static Argument<Attribute> attribute(String name) {
        return Arguments.custom(name, (sender, input) -> Snow.get().lookup().attribute(input)
                        .orElseThrow(() -> new CommandException("알 수 없는 속성: " + input))).suggests(ctx -> Snow.get().lookup().attributeKeys());
    }

    /**
     * {@link GameMode} 상수 이름을 파싱하는 인자를 생성합니다.
     *
     * @param name 인자 이름
     * @return game mode 인자
     */
    public static Argument<GameMode> gameMode(String name) {
        return Arguments.enumOf(name, GameMode.class);
    }

    /**
     * 입력 문자열에서 sound 값을 찾아봅니다.
     *
     * <p>{@code minecraft:ui.button.click} key와 {@code UI_BUTTON_CLICK} 형식을 모두 시도합니다.
     *
     * @param name registry key 또는 enum 스타일 이름
     * @return 발견한 sound; 일치 항목이 없으면 {@code null}
     */
    public static Sound findSound(String name) {
        return Snow.get().lookup().sound(name).orElse(null);
    }

    /**
     * Bukkit item parser 형식의 완성된 아이템 스택 인자를 만듭니다.
     *
     * <p>예: {@code minecraft:diamond_sword[damage=3]}. 입력 토큰에는 공백을 포함할 수 없습니다.
     *
     * @param name 인자 이름
     * @return 아이템 생성 parser와 material 자동완성을 가진 인자
     */
    public static Argument<ItemStack> itemStack(String name) {
        return Arguments.custom(name, (sender, input) -> {
            try {
                return Bukkit.getItemFactory().createItemStack(input);
            } catch (IllegalArgumentException e) {
                throw new CommandException("잘못된 아이템: " + input);
            }
        }).suggests(ctx -> Arrays.stream(Material.values())
                .filter(m -> !m.name().startsWith("LEGACY_") && m.isItem())
                .map(m -> m.getKey().toString())
                .toList());
    }

    /**
     * Bukkit block data 문법을 파싱하는 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @return block data parser와 블록 재료 자동완성을 가진 인자
     */
    public static Argument<BlockData> blockData(String name) {
        return Arguments.custom(name, (sender, input) -> {
            try {
                return Bukkit.createBlockData(input);
            } catch (IllegalArgumentException e) {
                throw new CommandException("잘못된 블록: " + input);
            }
        }).suggests(ctx -> Arrays.stream(Material.values())
                .filter(m -> !m.name().startsWith("LEGACY_") && m.isBlock())
                .map(m -> m.getKey().toString())
                .toList());
    }

    /**
     * 서버의 offline player 목록에서 이름이 일치하는 플레이어를 조회합니다.
     *
     * <p>자동완성용 이름 목록은 매 입력마다 전체 조회하지 않도록 30초간 캐시합니다.
     *
     * @param name 인자 이름
     * @return 오프라인 플레이어 이름 자동완성을 제공하는 인자
     */
    public static Argument<OfflinePlayer> offlinePlayer(String name) {
        return Arguments.custom(name, (sender, input) -> {
            for (OfflinePlayer p : Bukkit.getOfflinePlayers()) {
                if (input.equalsIgnoreCase(p.getName())) return p;
            }
            throw new CommandException("접속 기록이 없습니다: " + input);
        }).suggests(ctx -> offlineNames());
    }

    // 키 입력마다 전체 조회하지 않도록 30초 캐시
    private static synchronized List<String> offlineNames() {
        if (SnowTime.now() > offlineExpires) {
            offlineNames = Arrays.stream(Bukkit.getOfflinePlayers()).map(OfflinePlayer::getName).filter(Objects::nonNull).toList();
            offlineExpires = SnowTime.now() + 30_000;
        }
        return offlineNames;
    }
}
