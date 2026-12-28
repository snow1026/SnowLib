package io.github.lumpq.snowlib.trade;

import io.github.lumpq.snowlib.gui.GuiClick;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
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

    private final Plugin plugin;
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
     * 창을 엽니다.
     *
     * @param player 플레이어
     */
    public void open(Player player) {
        SnowGui.list(plugin, title, () -> offers.stream().filter(offer -> offer.visible().test(player)).toList(), Shop::icon, this::click)
                .clickCooldown(2)
                .open(player);
    }

    private static SnowItem icon(Player player, Offer offer) {
        SnowItem icon = SnowItem.of(Items.of(offer.item(), offer.amount(), player)).addLore("");
        if (offer.buy() != null) icon.addLore((offer.buy().has(player) ? "<green>" : "<red>") + "사기 <gray>(왼쪽 클릭) <white>" + offer.buy().text());
        if (offer.sell() != null) icon.addLore("<gold>팔기 <gray>(오른쪽 클릭) <white>" + offer.sell().text());
        return icon.addLore("<dark_gray>웅크리고 클릭하면 한 묶음");
    }

    private void click(GuiClick click, Offer offer) {
        Player player = click.player();
        ItemStack one = Items.of(offer.item(), offer.amount(), player);
        int times = click.isShift() ? Math.max(1, one.getMaxStackSize() / offer.amount()) : 1;
        int done = 0;
        if (click.isLeft() && offer.buy() != null) {
            // 자리가 없는데 값만 치르는 일이 없도록 한 번씩 확인함
            while (done < times && Items.space(player.getInventory(), one) >= offer.amount() && offer.buy().pay(player)) {
                Items.give(player, one);
                bought.accept(player, offer);
                done++;
            }
            if (done == 0) SnowText.of(offer.buy().has(player) ? "<red>인벤토리에 자리가 없습니다" : "<red>부족합니다: " + offer.buy().text()).send(player);
        } else if (click.isRight() && offer.sell() != null) {
            while (done < times && Items.take(player.getInventory(), Items.is(offer.item()), offer.amount())) {
                offer.sell().refund(player);
                sold.accept(player, offer);
                done++;
            }
            if (done == 0) SnowText.of("<red>팔 물건이 부족합니다").send(player);
        }
        if (done > 0) click.refresh();
    }
}
