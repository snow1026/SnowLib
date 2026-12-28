package io.github.lumpq.snowlib.content;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * 모양과 동작을 함께 정의한 아이템입니다. {@code plugins/SnowLibrary/content/items}의 yml이나 코드로 만듭니다.
 *
 * <pre>{@code
 * CustomItem wand = CustomItem.builder(plugin, "wand")
 *         .item(SnowItem.of(Material.STICK).name("<aqua>지팡이"))
 *         .on(ItemTrigger.RIGHT_CLICK, use -> use.getPlayer().launchProjectile(Snowball.class))
 *         .cooldown(ItemTrigger.RIGHT_CLICK, Duration.ofSeconds(3))
 *         .build();
 * player.getInventory().addItem(wand.item(1));
 * }</pre>
 *
 * <p>아이템에는 ID만 저장합니다. 동작을 고치면 이미 지급한 아이템에도 바로 적용되고, 이름이나 능력치는 새로 만든 아이템부터 바뀝니다.
 * 바닐라 제작법의 재료로 쓰이지 않으며 블록으로 설치되지 않습니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 */
@SuppressWarnings("unused")
public record CustomItem(String id) {
    /**
     * ID로 아이템을 가리킵니다. 등록하지 않으며 존재 여부도 확인하지 않습니다.
     *
     * @param id {@code namespace:path}; namespace를 생략하면 SnowLibrary 폴더에서 먼저 찾고, 없으면 하나뿐인 같은 이름을 씀
     * @return 해당 ID의 아이템
     * @throws IllegalArgumentException ID에 사용할 수 없는 문자가 있는 경우
     */
    public static CustomItem fromId(String id) { return new CustomItem(SnowProvider.get().content().resolve("items", id)); }

    /**
     * 정의되어 있는지 확인합니다.
     *
     * @return 지금 정의되어 있으면 {@code true}
     */
    public boolean exists() { return SnowProvider.get().content().exists("items", id); }

    /**
     * 아이템 스택이 어떤 커스텀 아이템인지 확인합니다.
     *
     * @param stack 확인할 아이템; {@code null} 가능
     * @return 커스텀 아이템; 등록된 것이 아니면 {@code null}
     */
    public static CustomItem of(ItemStack stack) {
        return SnowProvider.get().content().customItem(stack);
    }

    /**
     * 등록된 모든 커스텀 아이템을 반환합니다.
     *
     * @return ID순으로 정렬된 목록
     */
    public static List<CustomItem> all() { return SnowProvider.get().content().customItems(); }

    /**
     * 코드로 아이템을 정의하는 builder를 만듭니다.
     *
     * @param plugin 아이템을 소유할 플러그인; 비활성화되면 등록이 해제됨
     * @param name 플러그인 안에서 고유한 이름
     * @return 새 builder
     */
    public static Builder builder(Plugin plugin, String name) { return new Builder(plugin, name); }

    /**
     * 아이템 스택을 만듭니다.
     *
     * @param amount 개수
     * @return 새 아이템
     * @throws IllegalArgumentException 등록되지 않은 아이템인 경우
     */
    public ItemStack item(int amount) {
        return SnowProvider.get().content().item(id, amount, null)
                .orElseThrow(() -> new IllegalArgumentException("등록되지 않은 아이템: " + id));
    }

    /**
     * 아이템 스택이 이 아이템인지 확인합니다.
     *
     * @param stack 확인할 아이템; {@code null} 가능
     * @return 이 아이템이면 {@code true}
     */
    public boolean matches(ItemStack stack) { return equals(of(stack)); }

    /**
     * 아이템 정의입니다. 보통 {@link #builder(Plugin, String)}를 사용하세요.
     *
     * @param item 아이템의 모양과 능력치
     * @param permission 동작에 필요한 권한; 없으면 {@code null}
     * @param vanillaCrafting 바닐라 제작법의 재료로 쓸 수 있는지 여부
     * @param uses 동작별 설정
     */
    public record Definition(SnowItem item, String permission, boolean vanillaCrafting, Map<ItemTrigger, Use> uses) {}

    /**
     * 동작 하나의 설정입니다.
     *
     * @param actions 순서대로 실행할 액션
     * @param handler 액션보다 먼저 실행할 코드; 없으면 {@code null}
     * @param cooldown 다시 쓸 수 있을 때까지의 시간
     * @param consume 쓰면 하나 줄어드는지 여부
     * @param cancel 바닐라의 오른쪽 클릭 동작을 막을지 여부
     */
    public record Use(List<String> actions, Consumer<CustomItemUseEvent> handler, Duration cooldown, boolean consume, boolean cancel) {}

    /** 커스텀 아이템 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final Map<ItemTrigger, Use> uses = new EnumMap<>(ItemTrigger.class);
        private final Map<String, Object> traits = new LinkedHashMap<>();
        private SnowItem item;
        private String permission;
        private boolean vanillaCrafting;

        private Builder(Plugin plugin, String name) {
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * 아이템의 모양과 능력치를 정합니다. 등록한 뒤 바꾼 내용은 반영되지 않습니다.
         *
         * @param value 아이템 builder
         * @return fluent builder
         */
        public Builder item(SnowItem value) {
            item = value;
            return this;
        }

        /**
         * 동작에 실행할 코드를 지정합니다. 플레이어를 소유한 스레드에서 실행됩니다.
         *
         * @param trigger 반응할 동작
         * @param handler 실행할 코드
         * @return fluent builder
         */
        public Builder on(ItemTrigger trigger, Consumer<CustomItemUseEvent> handler) {
            Use old = use(trigger);
            uses.put(trigger, new Use(old.actions(), handler, old.cooldown(), old.consume(), old.cancel()));
            return this;
        }

        /**
         * 동작에 실행할 액션을 지정합니다.
         *
         * @param trigger 반응할 동작
         * @param actions {@code message <red>안녕} 형식의 액션
         * @return fluent builder
         */
        public Builder actions(ItemTrigger trigger, String... actions) {
            Use old = use(trigger);
            uses.put(trigger, new Use(List.of(actions), old.handler(), old.cooldown(), old.consume(), old.cancel()));
            return this;
        }

        /**
         * 동작의 재사용 대기시간을 지정합니다.
         *
         * @param trigger 대상 동작
         * @param cooldown 대기시간
         * @return fluent builder
         */
        public Builder cooldown(ItemTrigger trigger, Duration cooldown) {
            Use old = use(trigger);
            uses.put(trigger, new Use(old.actions(), old.handler(), cooldown, old.consume(), old.cancel()));
            return this;
        }

        /**
         * 동작을 실행하면 아이템이 하나 줄어들게 합니다. 크리에이티브에서는 줄어들지 않습니다.
         *
         * @param trigger 대상 동작
         * @return fluent builder
         */
        public Builder consume(ItemTrigger trigger) {
            Use old = use(trigger);
            uses.put(trigger, new Use(old.actions(), old.handler(), old.cooldown(), true, old.cancel()));
            return this;
        }

        /**
         * 오른쪽 클릭 동작을 실행한 뒤에도 바닐라 동작(먹기, 던지기 등)을 그대로 하게 합니다.
         *
         * @param trigger 대상 동작
         * @return fluent builder
         */
        public Builder keepVanilla(ItemTrigger trigger) {
            Use old = use(trigger);
            uses.put(trigger, new Use(old.actions(), old.handler(), old.cooldown(), old.consume(), false));
            return this;
        }

        /**
         * 동작에 필요한 권한을 지정합니다.
         *
         * @param value 권한 노드
         * @return fluent builder
         */
        public Builder permission(String value) {
            permission = value;
            return this;
        }

        /**
         * 같은 재료의 바닐라 아이템처럼 제작, 제련, 연료에 쓸 수 있게 합니다.
         *
         * @return fluent builder
         */
        public Builder vanillaCrafting() {
            vanillaCrafting = true;
            return this;
        }

        /**
         * 능력치, 무작위 옵션, 강화, 장비 칸처럼 yml에서 쓰는 설정을 정합니다.
         *
         * <p>{@code stats}, {@code abilities}, {@code damage-type}, {@code require}, {@code equip}, {@code tags}, {@code affixes}, {@code upgrade}, {@code sockets}, {@code gem}
         *
         * @param path yml의 이름; 하위 설정은 {@code stats.strength}처럼 점으로 이음
         * @param value 값
         * @return fluent builder
         */
        public Builder set(String path, Object value) {
            traits.put(path, value);
            return this;
        }

        /**
         * 아이템을 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다.
         *
         * @return 등록된 아이템
         * @throws NullPointerException item을 지정하지 않은 경우
         * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있는 경우
         */
        public CustomItem build() {
            Objects.requireNonNull(item, "item(...)을 먼저 지정하세요.");
            return SnowProvider.get().content().registerItem(plugin, name, new Definition(item, permission, vanillaCrafting, Map.copyOf(uses)), traits);
        }

        private Use use(ItemTrigger trigger) {
            return uses.getOrDefault(trigger, new Use(List.of(), null, Duration.ZERO, false, true));
        }
    }
}
