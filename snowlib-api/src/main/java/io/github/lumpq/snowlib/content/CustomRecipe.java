package io.github.lumpq.snowlib.content;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.pack.CustomBlock;
import org.bukkit.Material;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 커스텀 아이템을 재료와 결과로 쓸 수 있는 제작법입니다. {@code plugins/SnowLibrary/content/recipes}의 yml이나 코드로 만듭니다.
 *
 * <pre>{@code
 * CustomRecipe.of(plugin, "ruby_sword", CustomRecipe.Type.SHAPED)
 *         .shape("R", "R", "S")
 *         .ingredient('R', CustomItem.fromId("ruby"))
 *         .ingredient('S', Material.STICK)
 *         .result(CustomItem.fromId("ruby_sword"), 1)
 *         .register();
 * }</pre>
 *
 * <p>아이템은 문자열 ID로 가리킵니다. {@code diamond}처럼 namespace가 없으면 바닐라 재료, {@code snowlib:ruby}는 커스텀 아이템·새 블록·가구,
 * {@code #planks}는 바닐라 태그입니다.
 *
 * @param id {@code namespace:path} 형식의 ID
 * @param type 제작 방식
 * @param result 결과 아이템의 ID
 * @param amount 결과 개수
 * @param shape {@link Type#SHAPED}의 모양; 다른 방식은 비어 있음
 * @param keys 모양에 쓴 문자와 재료 ID
 * @param ingredients 모양이 없는 방식의 재료 ID; {@link Type#SMITHING}은 형판, 바탕, 추가 재료 순서
 * @param experience 제련 경험치
 * @param ticks 제련 시간(틱)
 */
@SuppressWarnings("unused")
public record CustomRecipe(String id, Type type, String result, int amount, List<String> shape, Map<Character, String> keys,
                           List<String> ingredients, float experience, int ticks) {
    /** 제작 방식입니다. */
    public enum Type {
        /** 모양이 있는 조합 */
        SHAPED(0),
        /** 모양이 없는 조합 */
        SHAPELESS(0),
        /** 화로 */
        FURNACE(200),
        /** 용광로 */
        BLASTING(100),
        /** 훈연기 */
        SMOKING(100),
        /** 모닥불 */
        CAMPFIRE(600),
        /** 대장장이 작업대 */
        SMITHING(0),
        /** 석재 절단기 */
        STONECUTTING(0);

        private final int ticks;

        Type(int ticks) { this.ticks = ticks; }

        /** {@return 바닐라의 기본 제련 시간(틱); 제련이 아니면 0} */
        public int defaultTicks() { return ticks; }

        /** {@return 시간을 들여 굽는 방식인지 여부} */
        public boolean cooking() { return ticks > 0; }

        /** {@return yml에서 쓰는 이름} */
        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    /**
     * 내용을 검사하고 변경할 수 없는 복사본으로 만듭니다.
     *
     * @throws IllegalArgumentException 재료의 수나 모양이 제작 방식에 맞지 않는 경우
     */
    public CustomRecipe {
        shape = List.copyOf(shape);
        keys = Map.copyOf(keys);
        ingredients = List.copyOf(ingredients);
        if (result == null || result.isBlank()) throw new IllegalArgumentException("result를 지정하세요.");
        if (amount < 1 || amount > 99) throw new IllegalArgumentException("amount는 1부터 99까지입니다: " + amount);
        if (type == Type.SHAPED) checkShape(shape, keys);
        else {
            int size = ingredients.size();
            boolean valid = type == Type.SHAPELESS ? size >= 1 && size <= 9 : size == (type == Type.SMITHING ? 3 : 1);
            if (!valid) {
                throw new IllegalArgumentException(type.key() + " 제작법의 재료 수가 맞지 않습니다: " + size
                        + (type == Type.SMITHING ? " (형판, 바탕, 추가 재료가 필요합니다)" : ""));
            }
        }
    }

    private static void checkShape(List<String> shape, Map<Character, String> keys) {
        if (shape.isEmpty() || shape.size() > 3) throw new IllegalArgumentException("shape는 1줄부터 3줄까지입니다.");
        int width = shape.getFirst().length();
        boolean empty = true;
        for (String row : shape) {
            if (row.length() != width || width < 1 || width > 3) throw new IllegalArgumentException("shape의 줄은 같은 길이로 1칸부터 3칸까지입니다.");
            for (char c : row.toCharArray()) {
                if (c == ' ') continue;
                empty = false;
                if (!keys.containsKey(c)) throw new IllegalArgumentException("shape의 '" + c + "'에 해당하는 재료가 없습니다.");
            }
        }
        if (empty) throw new IllegalArgumentException("shape에 재료가 없습니다.");
    }

    /**
     * 제작법 builder를 만듭니다.
     *
     * @param plugin 제작법을 소유할 플러그인; 비활성화되면 등록이 해제됨
     * @param name 플러그인 안에서 고유한 이름
     * @param type 제작 방식
     * @return 새 builder
     */
    public static Builder of(Plugin plugin, String name, Type type) { return new Builder(plugin, name, type); }

    /** 제작법 builder입니다. */
    public static final class Builder {
        private final Plugin plugin;
        private final String name;
        private final Type type;
        private final Map<Character, String> keys = new LinkedHashMap<>();
        private final List<String> ingredients = new ArrayList<>();
        private List<String> shape = List.of();
        private String result;
        private int amount = 1;
        private float experience;
        private int ticks;

        private Builder(Plugin plugin, String name, Type type) {
            this.plugin = plugin;
            this.name = name;
            this.type = type;
            this.ticks = type.defaultTicks();
        }

        /**
         * 조합 모양을 지정합니다. 빈칸은 공백입니다.
         *
         * @param rows 위에서부터 한 줄씩; 최대 3줄, 한 줄은 최대 3칸
         * @return fluent builder
         */
        public Builder shape(String... rows) {
            shape = List.of(rows);
            return this;
        }

        /**
         * 모양에 쓴 문자의 재료를 지정합니다.
         *
         * @param key 모양에 쓴 문자
         * @param item 재료 ID
         * @return fluent builder
         */
        public Builder ingredient(char key, String item) {
            keys.put(key, item);
            return this;
        }

        /**
         * 모양에 쓴 문자의 재료를 지정합니다.
         *
         * @param key 모양에 쓴 문자
         * @param material 바닐라 재료
         * @return fluent builder
         */
        public Builder ingredient(char key, Material material) { return ingredient(key, material.getKey().toString()); }

        /**
         * 모양에 쓴 문자의 재료를 지정합니다.
         *
         * @param key 모양에 쓴 문자
         * @param item 커스텀 아이템
         * @return fluent builder
         */
        public Builder ingredient(char key, CustomItem item) { return ingredient(key, item.id()); }

        /**
         * 모양에 쓴 문자의 재료를 지정합니다.
         *
         * @param key 모양에 쓴 문자
         * @param block 새 블록
         * @return fluent builder
         */
        public Builder ingredient(char key, CustomBlock block) { return ingredient(key, block.id()); }

        /**
         * 모양이 없는 방식의 재료를 순서대로 추가합니다. 대장장이는 형판, 바탕, 추가 재료 순서입니다.
         *
         * @param items 재료 ID
         * @return fluent builder
         */
        public Builder ingredients(String... items) {
            ingredients.addAll(List.of(items));
            return this;
        }

        /**
         * 결과를 지정합니다.
         *
         * @param item 결과 아이템의 ID
         * @param amount 개수
         * @return fluent builder
         */
        public Builder result(String item, int amount) {
            result = item;
            this.amount = amount;
            return this;
        }

        /**
         * 결과를 지정합니다.
         *
         * @param material 바닐라 재료
         * @param amount 개수
         * @return fluent builder
         */
        public Builder result(Material material, int amount) { return result(material.getKey().toString(), amount); }

        /**
         * 결과를 지정합니다.
         *
         * @param item 커스텀 아이템
         * @param amount 개수
         * @return fluent builder
         */
        public Builder result(CustomItem item, int amount) { return result(item.id(), amount); }

        /**
         * 결과를 지정합니다.
         *
         * @param block 새 블록
         * @param amount 개수
         * @return fluent builder
         */
        public Builder result(CustomBlock block, int amount) { return result(block.id(), amount); }

        /**
         * 제련 경험치와 시간을 지정합니다.
         *
         * @param experience 하나를 구울 때의 경험치
         * @param time 걸리는 시간
         * @return fluent builder
         */
        public Builder cooking(float experience, Duration time) {
            this.experience = experience;
            this.ticks = (int) Math.max(1, time.toMillis() / 50);
            return this;
        }

        /**
         * 제작법을 등록합니다. 같은 플러그인이 같은 이름으로 등록한 것은 대체됩니다. 커스텀 아이템보다 먼저 등록해도 됩니다.
         *
         * @return 등록된 제작법
         * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있거나, 재료의 수나 모양이 제작 방식에 맞지 않는 경우
         */
        public CustomRecipe register() {
            return SnowProvider.get().content().registerRecipe(plugin,
                    new CustomRecipe(name, type, result, amount, shape, keys, ingredients, experience, ticks));
        }
    }
}
