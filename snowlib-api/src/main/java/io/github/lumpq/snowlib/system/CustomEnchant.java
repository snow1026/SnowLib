package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;

/**
 * 직접 만든 인챈트입니다. 바닐라 아이템과 커스텀 아이템에 모두 붙습니다. yml에서는 {@code content/enchants}에 정의합니다.
 *
 * <pre>{@code
 * CustomEnchant.builder(plugin, "vampire").name("<red>흡혈").maxLevel(5).items("sword", "axe")
 *         .chance("10 + level * 5").cooldown(2)
 *         .onHit(Effects.on(Targets.self(), Effects.heal("damage * 0.1 * level")))
 *         .register();
 *
 * ItemStack sword = CustomEnchant.fromId("vampire").apply(item, 3);
 * }</pre>
 *
 * <p>설정: {@code name}, {@code max}, {@code lore}, {@code items}, {@code conflicts}, {@code stats}, {@code abilities}, {@code chance},
 * {@code cooldown}, {@code hit}, {@code hurt}, {@code kill}, {@code break}(효과 목록), {@code weight}(인챈트 테이블에서 나올 비중), {@code curse}.
 * 수식에서 {@code level}은 인챈트의 레벨입니다.
 *
 * <p>인챈트 테이블, 모루, 숫돌에서 바닐라 인챈트처럼 다룰 수 있고, 책은 인벤토리에서 들어 아이템을 클릭해도 붙습니다.
 */
@SuppressWarnings("unused")
public interface CustomEnchant extends SnowEntry {
    /**
     * ID로 인챈트를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static CustomEnchant fromId(String id) { return SnowProvider.get().systems().entry(CustomEnchant.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<CustomEnchant> all() { return SnowProvider.get().systems().entries(CustomEnchant.class); }

    /**
     * 아이템에 붙은 인챈트를 읽습니다. 인챈트 책에 담긴 것도 읽습니다.
     *
     * @param item 아이템
     * @return 인챈트와 레벨; 정의가 사라진 것은 빠짐
     */
    static Map<CustomEnchant, Integer> of(ItemStack item) { return SnowProvider.get().systems().enchants(item); }

    /**
     * 코드로 인챈트를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /** {@return 최대 레벨} */
    int maxLevel();

    /** {@return 저주인지 여부; 저주는 숫돌로 지워지지 않음} */
    boolean curse();

    /**
     * 붙일 수 있는 아이템인지 확인합니다. 이미 붙은 다른 인챈트와의 충돌도 확인합니다.
     *
     * @param item 아이템
     * @return 붙일 수 있으면 {@code true}
     */
    boolean fits(ItemStack item);

    /**
     * 레벨을 읽습니다.
     *
     * @param item 아이템
     * @return 붙지 않았으면 0
     */
    int level(ItemStack item);

    /**
     * 인챈트를 붙이거나 레벨을 바꿉니다. 붙일 수 있는 아이템인지는 확인하지 않습니다.
     *
     * @param item 아이템
     * @param level 레벨; 0이면 지움. 최대 레벨보다 커도 됨
     * @return 설명까지 고친 새 아이템
     */
    ItemStack apply(ItemStack item, int level);

    /**
     * 인챈트 책을 만듭니다.
     *
     * @param level 레벨
     * @return 책
     */
    ItemStack book(int level);

    /** {@link CustomEnchant}의 설정을 이름 있는 메서드로 정하는 builder입니다. 여기에 없는 설정은 {@link #set}으로 정합니다. */
    final class Builder extends GrantBuilder<CustomEnchant, Builder> {
        private Builder(Plugin plugin, String name) { super(plugin, CustomEnchant.class, name); }

        /**
         * 표시할 이름을 정합니다. 레벨은 뒤에 로마 숫자로 붙습니다.
         *
         * @param mini MiniMessage 이름
         * @return 이 builder
         */
        public Builder name(String mini) { return set("name", mini); }

        /**
         * 책에 적을 설명을 정합니다.
         *
         * @param lines 설명; {@code <level>}은 레벨, {@code <chance>}는 발동 확률
         * @return 이 builder
         */
        public Builder lore(String... lines) { return list("lore", (Object[]) lines); }

        /**
         * 최대 레벨을 정합니다.
         *
         * @param level 1 이상
         * @return 이 builder
         */
        public Builder maxLevel(int level) { return set("max", level); }

        /**
         * 붙일 수 있는 아이템을 정합니다. 정하지 않으면 무엇에나 붙습니다.
         *
         * @param kinds {@code weapon}, {@code sword}, {@code axe}, {@code bow}, {@code tool}, {@code pickaxe}, {@code armor}, {@code helmet},
         *         {@code chestplate}, {@code leggings}, {@code boots}, {@code shield}, 재료 이름이나 커스텀 아이템의 ID와 태그
         * @return 이 builder
         */
        public Builder items(String... kinds) { return list("items", (Object[]) kinds); }

        /**
         * 함께 붙일 수 없는 인챈트를 정합니다.
         *
         * @param enchants 커스텀 인챈트의 이름이나 {@code sharpness} 같은 바닐라 인챈트
         * @return 이 builder
         */
        public Builder conflicts(String... enchants) { return list("conflicts", (Object[]) enchants); }

        /**
         * 효과가 발동할 확률을 정합니다. 능력치와 기술에는 적용되지 않습니다.
         *
         * @param percent 0부터 100까지의 숫자나 수식
         * @return 이 builder
         */
        public Builder chance(Object percent) { return set("chance", percent); }

        /**
         * 발동한 뒤 다시 발동할 때까지의 시간을 정합니다.
         *
         * @param seconds 초, {@code Duration}이나 수식
         * @return 이 builder
         */
        public Builder cooldown(Object seconds) { return set("cooldown", seconds); }

        /**
         * 인챈트 테이블에서 나올 비중을 정합니다. 정하지 않으면 나오지 않습니다.
         *
         * @param weight 다른 커스텀 인챈트와 비교한 비중
         * @return 이 builder
         */
        public Builder table(double weight) { return set("weight", weight); }

        /**
         * 저주로 만듭니다.
         *
         * @return 이 builder
         */
        public Builder curse() { return set("curse", true); }

        /**
         * 때렸을 때 실행합니다. 대상은 맞은 쪽이고, {@code damage}는 준 피해입니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onHit(Effect... effects) { return effects("hit", effects); }

        /**
         * 이 인챈트가 붙은 갑옷을 입고 맞았을 때 실행합니다. 대상은 때린 쪽입니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onHurt(Effect... effects) { return effects("hurt", effects); }

        /**
         * 처치했을 때 실행합니다. 위치는 쓰러진 곳입니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onKill(Effect... effects) { return effects("kill", effects); }

        /**
         * 블록을 캤을 때 실행합니다. 위치는 그 블록입니다.
         *
         * @param effects 실행할 효과
         * @return 이 builder
         */
        public Builder onBreak(Effect... effects) { return effects("break", effects); }
    }
}
