package io.github.lumpq.snowlib.trade;

import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.ledger.Ledger;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 치러야 하는 값입니다. 재화, 아이템, 경험치 레벨을 섞을 수 있고, 하나라도 모자라면 아무것도 빼지 않습니다.
 *
 * <pre>{@code
 * Price price = Price.all(Price.currency("gold", 100), Price.item("diamond", 2));
 * if (price.pay(player)) open(player);
 * else SnowText.of("<red>필요한 것: " + price.text()).send(player);
 * }</pre>
 */
public interface Price {
    /** 값을 치르지 않아도 됩니다. */
    Price FREE = new Price() {
        @Override
        public boolean has(Player player) { return true; }

        @Override
        public void take(Player player) {}

        @Override
        public boolean refund(Player player) { return true; }

        @Override
        public Price times(int count) { return this; }

        @Override
        public String text() { return "무료"; }
    };

    /**
     * 값을 가지고 있는지 확인합니다.
     *
     * @param player 플레이어
     * @return 치를 수 있으면 {@code true}
     */
    boolean has(Player player);

    /**
     * 확인하지 않고 값을 뺍니다. 보통 {@link #pay}를 쓰세요.
     *
     * @param player 플레이어
     */
    void take(Player player);

    /**
     * 같은 값을 돌려줍니다. 물건을 팔 때도 씁니다.
     *
     * @param player 플레이어
     * @return 돌려주지 못했으면 {@code false}
     */
    boolean refund(Player player);

    /**
     * 여러 개를 살 때의 값을 구합니다.
     *
     * @param count 개수
     * @return 곱한 값
     */
    Price times(int count);

    /** {@return 보여 줄 MiniMessage 글} */
    String text();

    /**
     * 값을 치릅니다.
     *
     * @param player 플레이어
     * @return 치렀으면 {@code true}; 모자라면 아무것도 빼지 않고 {@code false}
     */
    default boolean pay(Player player) {
        if (!has(player)) return false;
        take(player);
        return true;
    }

    /**
     * 재화로 치릅니다.
     *
     * @param currency 재화의 이름
     * @param amount 양
     * @return 값
     */
    static Price currency(String currency, double amount) {
        record Money(String currency, double amount) implements Price {
            private Currency entry() { return Currency.fromId(currency); }

            @Override
            public boolean has(Player player) { return entry().balance(player) >= amount; }

            @Override
            public void take(Player player) { if (amount > 0) entry().take(player, amount, "price"); }

            @Override
            public boolean refund(Player player) { return amount <= 0 || entry().give(player, amount, "price"); }

            @Override
            public Price times(int count) { return new Money(currency, amount * count); }

            @Override
            public String text() { return entry().format(amount); }
        }
        return new Money(currency, amount);
    }

    /**
     * 아이템으로 치릅니다.
     *
     * @param id 바닐라 이름이나 커스텀 ID
     * @param amount 개수
     * @return 값
     */
    static Price item(String id, int amount) {
        record Goods(String id, int amount) implements Price {
            @Override
            public boolean has(Player player) { return Items.count(player.getInventory(), Items.is(id)) >= amount; }

            @Override
            public void take(Player player) { if (Items.take(player.getInventory(), Items.is(id), amount)) Ledger.item(player, Items.of(id, 1, player), -amount, "price"); }

            @Override
            public boolean refund(Player player) {
                Items.give(player, id, amount);
                Ledger.item(player, Items.of(id, 1, player), amount, "price");
                return true;
            }

            @Override
            public Price times(int count) { return new Goods(id, Math.multiplyExact(amount, count)); }

            @Override
            public String text() {
                var item = Items.of(id, 1, null);
                var meta = item.getItemMeta();
                String name = meta != null && meta.hasDisplayName() ? io.github.lumpq.snowlib.text.SnowText.ofLegacy(meta.getDisplayName()).template()
                        : "<lang:" + item.getTranslationKey() + ">";
                return name + "<reset> " + amount + "개";
            }
        }
        return new Goods(id, amount);
    }

    /**
     * 경험치 레벨로 치릅니다.
     *
     * @param levels 레벨
     * @return 값
     */
    static Price levels(int levels) {
        record Levels(int levels) implements Price {
            @Override
            public boolean has(Player player) { return player.getLevel() >= levels; }

            @Override
            public void take(Player player) { player.giveExpLevels(-levels); }

            @Override
            public boolean refund(Player player) {
                player.giveExpLevels(levels);
                return true;
            }

            @Override
            public Price times(int count) { return new Levels(Math.multiplyExact(levels, count)); }

            @Override
            public String text() { return "경험치 " + levels + "레벨"; }
        }
        return new Levels(levels);
    }

    /**
     * 여러 값을 모두 치릅니다. 같은 종류를 두 번 적지 말고 합쳐서 적으세요.
     *
     * @param prices 값들
     * @return 합친 값
     */
    static Price all(Price... prices) {
        record All(List<Price> prices) implements Price {
            @Override
            public boolean has(Player player) { return prices.stream().allMatch(price -> price.has(player)); }

            @Override
            public void take(Player player) { prices.forEach(price -> price.take(player)); }

            @Override
            public boolean refund(Player player) {
                List<Price> done = new java.util.ArrayList<>();
                for (Price price : prices) {
                    if (!price.refund(player)) { // 하나라도 막히면 준 것을 다시 거둠
                        done.forEach(given -> given.take(player));
                        return false;
                    }
                    done.add(price);
                }
                return true;
            }

            @Override
            public Price times(int count) { return new All(prices.stream().map(price -> price.times(count)).toList()); }

            @Override
            public String text() { return prices.stream().map(Price::text).collect(Collectors.joining(", ")); }
        }
        return new All(List.copyOf(Arrays.asList(prices)));
    }

    /**
     * 설정 파일에 적은 값을 읽습니다.
     *
     * @param text {@code currency:gold 100}, {@code item:diamond 2}, {@code level 5}를 쉼표로 이은 글. {@code free}나 빈 글이면 무료
     * @return 값
     * @throws IllegalArgumentException 형식이 틀린 경우
     */
    static Price parse(String text) {
        if (text.isBlank() || text.trim().equalsIgnoreCase("free")) return FREE;
        List<Price> result = Arrays.stream(text.split(",")).map(part -> {
            String[] words = part.trim().split("\\s+");
            try {
                if (words[0].startsWith("currency:")) return currency(words[0].substring(9), Double.parseDouble(words[1]));
                if (words[0].startsWith("item:")) return item(words[0].substring(5), words.length > 1 ? Integer.parseInt(words[1]) : 1);
                if (words[0].equals("level")) return levels(Integer.parseInt(words[1]));
            } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
                // 아래에서 알림
            }
            throw new IllegalArgumentException("값은 'currency:gold 100, item:diamond 2, level 5' 형식입니다: " + part.trim());
        }).toList();
        return result.size() == 1 ? result.getFirst() : all(result.toArray(Price[]::new));
    }
}
