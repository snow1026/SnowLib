package io.github.lumpq.snowlib.trade;

import io.github.lumpq.snowlib.data.DataMap;
import io.github.lumpq.snowlib.text.Numbers;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Bukkit;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.ledger.Ledger;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * 물건을 사고파는 창입니다. 왼쪽 클릭으로 사고 오른쪽 클릭으로 팔며, 웅크리면 한 묶음씩 거래합니다.
 *
 * <pre>{@code
 * Shop.of(plugin, "<gold>대장간")
 *         .add("iron_sword", 1, Price.currency("gold", 50), Price.currency("gold", 10))   // 사는 값, 파는 값
 *         .buy("myplugin:ruby", 1, Price.item("diamond", 3))
 *         .sell("rotten_flesh", 16, Price.currency("gold", 1))
 *         .open(player);
 * }</pre>
 *
 * <p>물건이 45개를 넘으면 페이지가 나뉩니다. 한 번 만들어 여러 명에게 열어도 됩니다.
 */
public final class Shop {
    /**
     * 파는 물건 하나입니다.
     *
     * @param item 바닐라 이름이나 커스텀 ID
     * @param amount 한 번에 거래하는 개수
     * @param buy 플레이어가 사는 값; {@code null}이면 살 수 없음
     * @param sell 플레이어가 팔고 받는 값; {@code null}이면 팔 수 없음
     * @param visible 보이는 조건
     */
    public record Offer(String item, int amount, Price buy, Price sell, Predicate<Player> visible) {}

    /** @param per 다시 찰 때까지의 시간; null이면 다시 차지 않음 */
    private record Limit(int count, Duration per) {}

    /** 쓴 횟수. 저장되므로 필드 이름을 바꾸지 않음 */
    private record Used(int count, long until) {}

    private final Plugin plugin;
    private final Map<String, Limit> limits = new HashMap<>(); // 한 사람이 살 수 있는 횟수
    private final Map<String, Limit> stocks = new HashMap<>(); // 모두가 함께 쓰는 재고
    private final Map<String, Used> used = new ConcurrentHashMap<>();
    private DataMap<Used> store;
    private final String title;
    private final List<Offer> offers = new ArrayList<>();
    private BiConsumer<Player, Offer> bought = (player, offer) -> {};
    private BiConsumer<Player, Offer> sold = (player, offer) -> {};

    private Shop(Plugin plugin, String title) {
        this.plugin = plugin;
        this.title = title;
    }

    /**
     * 빈 상점을 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param title MiniMessage 제목
     * @return 새 상점
     */
    public static Shop of(Plugin plugin, String title) { return new Shop(plugin, title); }

    /**
     * 사고팔 수 있는 물건을 추가합니다.
     *
     * @param item 바닐라 이름이나 커스텀 ID
     * @param amount 한 번에 거래하는 개수
     * @param buy 사는 값; {@code null}이면 살 수 없음
     * @param sell 팔고 받는 값; {@code null}이면 팔 수 없음
     * @return 이 상점
     */
    public Shop add(String item, int amount, Price buy, Price sell) { return add(new Offer(item, amount, buy, sell, player -> true)); }

    /**
     * 조건까지 정해 물건을 추가합니다.
     *
     * @param offer 물건
     * @return 이 상점
     */
    public Shop add(Offer offer) {
        if (offer.amount() < 1 || offer.amount() > 64) throw new IllegalArgumentException("한 번에 거래하는 개수는 1~64입니다: " + offer.amount());
        offers.add(offer);
        return this;
    }

    /**
     * 살 수만 있는 물건을 추가합니다.
     *
     * @param item 바닐라 이름이나 커스텀 ID
     * @param amount 한 번에 사는 개수
     * @param price 사는 값
     * @return 이 상점
     */
    public Shop buy(String item, int amount, Price price) { return add(item, amount, price, null); }

    /**
     * 팔 수만 있는 물건을 추가합니다.
     *
     * @param item 바닐라 이름이나 커스텀 ID
     * @param amount 한 번에 파는 개수
     * @param price 받는 값
     * @return 이 상점
     */
    public Shop sell(String item, int amount, Price price) { return add(item, amount, null, price); }

    /**
     * 살 때마다 실행합니다.
     *
     * @param action 플레이어와 물건을 받을 작업. 한 묶음을 사면 산 횟수만큼 실행
     * @return 이 상점
     */
    public Shop onBuy(BiConsumer<Player, Offer> action) {
        bought = action;
        return this;
    }

    /**
     * 팔 때마다 실행합니다.
     *
     * @param action 플레이어와 물건을 받을 작업
     * @return 이 상점
     */
    public Shop onSell(BiConsumer<Player, Offer> action) {
        sold = action;
        return this;
    }

    /**
     * 한 사람이 정해진 시간 동안 살 수 있는 횟수를 정합니다. 하루 한정 상품에 씁니다.
     *
     * @param item {@link Offer#item()}과 같은 이름
     * @param count 횟수
     * @param per 처음 산 때부터 다시 찰 때까지의 시간; {@code null}이면 평생
     * @return 이 상점
     */
    public Shop limit(String item, int count, Duration per) {
        limits.put(item, new Limit(count, per));
        return this;
    }

    /**
     * 모두가 함께 쓰는 재고를 정합니다.
     *
     * @param item {@link Offer#item()}과 같은 이름
     * @param count 팔 수 있는 횟수
     * @param refill 처음 팔린 때부터 다시 찰 때까지의 시간; {@code null}이면 다시 차지 않음
     * @return 이 상점
     */
    public Shop stock(String item, int count, Duration refill) {
        stocks.put(item, new Limit(count, refill));
        return this;
    }

    /**
     * 구매 제한과 재고를 저장해 서버를 다시 켜도 이어지게 합니다.
     *
     * @param name 영문, 숫자, _로 적은 이름
     * @return 이 상점
     */
    public Shop saved(String name) {
        store = DataMap.of(plugin, "shop_" + name, Used.class);
        return this;
    }

    /**
     * 더 살 수 있는 횟수를 구합니다. 구매 제한과 재고 중 적은 쪽입니다.
     *
     * @param player 플레이어
     * @param item 물건의 이름
     * @return 남은 횟수; 제한이 없으면 {@link Integer#MAX_VALUE}
     */
    public int left(Player player, String item) { return Math.min(left(limits.get(item), player.getUniqueId() + " " + item), left(stocks.get(item), "* " + item)); }

    private Used used(String key) {
        Used found = store != null ? store.get(key).orElse(null) : used.get(key);
        return found == null || found.until() > 0 && found.until() <= SnowTime.now() ? null : found;
    }

    private int left(Limit limit, String key) {
        if (limit == null) return Integer.MAX_VALUE;
        Used now = used(key);
        return Math.max(0, limit.count() - (now == null ? 0 : now.count()));
    }

    private void use(Limit limit, String key) {
        if (limit == null) return;
        Used now = used(key);
        Used next = new Used(now == null ? 1 : now.count() + 1, now != null ? now.until() : limit.per() == null ? 0 : SnowTime.now() + limit.per().toMillis());
        if (store != null) store.put(key, next);
        else used.put(key, next);
    }

    /** 이벤트에서 막지 않았는지 */
    private boolean allowed(Player player, Offer offer, boolean buying) {
        ShopEvent event = new ShopEvent(player, this, offer, buying);
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    /**
     * 창을 엽니다.
     *
     * @param player 플레이어
     */
    public void open(Player player) {
        SnowGui.list(plugin, title, () -> offers.stream().filter(offer -> offer.visible().test(player)).toList(), this::icon, this::click)
                .clickCooldown(2)
                .open(player);
    }

    private SnowItem icon(Player player, Offer offer) {
        SnowItem icon = SnowItem.of(Items.of(offer.item(), offer.amount(), player)).addLore("");
        if (offer.buy() != null) icon.addLore((offer.buy().has(player) ? "<green>" : "<red>") + "사기 <gray>(왼쪽 클릭) <white>" + offer.buy().text());
        int left = left(player, offer.item());
        if (offer.buy() != null && left != Integer.MAX_VALUE) {
            Used now = used(player.getUniqueId() + " " + offer.item());
            icon.addLore((left > 0 ? "<gray>남은 수 <white>" + left : "<red>모두 팔렸습니다") + (now != null && now.until() > 0 && limits.containsKey(offer.item())
                    ? " <dark_gray>(" + Numbers.time(Duration.ofMillis(now.until() - SnowTime.now())) + " 뒤 다시)" : ""));
        }
        if (offer.sell() != null) icon.addLore("<gold>팔기 <gray>(오른쪽 클릭) <white>" + offer.sell().text());
        return icon.addLore("<dark_gray>웅크리고 클릭하면 한 묶음");
    }

    private void click(GuiClick click, Offer offer) { Ledger.group("shop " + SnowText.of(title).plain(), () -> trade(click, offer)); }

    private void trade(GuiClick click, Offer offer) {
        Player player = click.player();
        ItemStack one = Items.of(offer.item(), offer.amount(), player);
        int times = click.isShift() ? Math.max(1, one.getMaxStackSize() / offer.amount()) : 1;
        int done = 0;
        if (click.isLeft() && offer.buy() != null) {
            // 자리가 없는데 값만 치르는 일이 없도록 한 번씩 확인함
            while (done < times && left(player, offer.item()) > 0 && Items.space(player.getInventory(), one) >= offer.amount() && offer.buy().has(player) && allowed(player, offer, true) && offer.buy().pay(player)) {
                use(limits.get(offer.item()), player.getUniqueId() + " " + offer.item());
                use(stocks.get(offer.item()), "* " + offer.item());
                Items.give(player, one);
                Ledger.item(player, one, one.getAmount(), "shop");
                bought.accept(player, offer);
                done++;
            }
            if (done == 0) SnowText.of(left(player, offer.item()) <= 0 ? "<red>더 살 수 없습니다" : !offer.buy().has(player) ? "<red>부족합니다: " + offer.buy().text()
                    : Items.space(player.getInventory(), one) < offer.amount() ? "<red>인벤토리에 자리가 없습니다" : "<red>지금은 살 수 없습니다").send(player);
        } else if (click.isRight() && offer.sell() != null) {
            // 인챈트하거나 강화한 것을 헐값에 팔아 버리지 않게 손대지 않은 것만 받음
            while (done < times && Items.count(player.getInventory(), Items.plain(offer.item())) >= offer.amount() && allowed(player, offer, false) && Items.take(player.getInventory(), Items.plain(offer.item()), offer.amount())) {
                if (!offer.sell().refund(player)) { // 값을 받지 못했으면 물건을 돌려줌
                    Items.give(player, one);
                    break;
                }
                Ledger.item(player, one, -offer.amount(), "shop");
                sold.accept(player, offer);
                done++;
            }
            if (done == 0) SnowText.of("<red>팔 물건이 부족합니다. 인챈트하거나 이름을 지은 것은 팔 수 없습니다").send(player);
        }
        if (done > 0) click.refresh();
    }
}
