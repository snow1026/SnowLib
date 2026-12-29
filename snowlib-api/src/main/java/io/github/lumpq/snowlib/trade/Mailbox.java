package io.github.lumpq.snowlib.trade;

import io.github.lumpq.snowlib.data.SnowDatabase;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.ledger.Ledger;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.Numbers;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * 접속하지 않은 플레이어에게도 아이템을 보낼 수 있는 우편함입니다. 데이터베이스에 저장합니다.
 *
 * <pre>{@code
 * Mailbox mail = Mailbox.of(plugin, SnowDatabase.sqlite(plugin, "data.db"), "main");
 * mail.send(uuid, "<gold>이벤트 보상", "참여해 주셔서 감사합니다", Duration.ofDays(30), new ItemStack(Material.DIAMOND, 5));
 * mail.open(player);
 * }</pre>
 *
 * <p>받을 때 먼저 데이터베이스에서 지우고 성공했을 때만 아이템을 주므로, 여러 서버나 빠른 클릭으로 두 번 받을 수 없습니다.
 */
public final class Mailbox {
    /**
     * 우편 하나입니다.
     *
     * @param id 번호
     * @param title MiniMessage 제목
     * @param text MiniMessage 내용
     * @param items 들어 있는 아이템
     * @param expires 사라지는 때(밀리초)
     */
    public record Mail(String id, String title, String text, List<ItemStack> items, long expires) {
        /** {@return 사라질 때까지 남은 시간} */
        public Duration left() { return Duration.ofMillis(Math.max(0, expires - SnowTime.now())); }
    }

    private final Plugin plugin;
    private final SnowDatabase database;
    private final String table;
    private final CompletableFuture<?> ready;

    private Mailbox(Plugin plugin, SnowDatabase database, String name) {
        if (!name.matches("[a-z0-9_]{1,40}")) throw new IllegalArgumentException("우편함 이름은 영어 소문자, 숫자, _로 적으세요: " + name);
        this.plugin = plugin;
        this.database = database;
        this.table = "mail_" + name;
        this.ready = database.update("CREATE TABLE IF NOT EXISTS " + table + " (id VARCHAR(36) PRIMARY KEY, uuid VARCHAR(36) NOT NULL, data " + (database.isMysql() ? "MEDIUMTEXT" : "TEXT")
                + " NOT NULL, created BIGINT NOT NULL, expires BIGINT NOT NULL)").thenCompose(ignored -> database.update("DELETE FROM " + table + " WHERE expires < ?", SnowTime.now()));
        ready.exceptionally(error -> {
            plugin.getLogger().log(Level.SEVERE, "우편함을 준비하지 못했습니다.", error);
            return null;
        });
    }

    /**
     * 우편함을 엽니다. 플러그인이 켜질 때 한 번 만들어 두고 쓰세요.
     *
     * @param plugin 소유 플러그인
     * @param database 저장할 곳
     * @param name 테이블을 구분하는 이름
     * @return 우편함
     */
    public static Mailbox of(Plugin plugin, SnowDatabase database, String name) { return new Mailbox(plugin, database, name); }

    /**
     * 우편을 보냅니다.
     *
     * @param player 받을 플레이어
     * @param title MiniMessage 제목
     * @param text MiniMessage 내용
     * @param life 보관할 시간
     * @param items 넣을 아이템
     * @return 저장하면 완료되는 작업
     */
    public CompletableFuture<Void> send(UUID player, String title, String text, Duration life, ItemStack... items) {
        YamlConfiguration data = new YamlConfiguration();
        data.set("title", title);
        data.set("text", text);
        List<ItemStack> copies = new ArrayList<>();
        for (ItemStack item : items) if (!Items.isEmpty(item)) copies.add(item.clone());
        data.set("items", copies);
        String saved = data.saveToString();
        long now = SnowTime.now();
        return ready.thenCompose(ignored -> database.update("INSERT INTO " + table + " (id, uuid, data, created, expires) VALUES (?, ?, ?, ?, ?)", UUID.randomUUID().toString(), player.toString(), saved,
                now, now + life.toMillis())).thenApply(count -> null);
    }

    /**
     * 받지 않은 우편을 읽습니다.
     *
     * @param player 플레이어
     * @return 최근 것부터의 우편
     */
    public CompletableFuture<List<Mail>> list(UUID player) {
        return ready.thenCompose(ignored -> database.query("SELECT id, data, expires FROM " + table + " WHERE uuid = ? AND expires > ? ORDER BY created DESC",
                row -> read(row.getString(1), row.getString(2), row.getLong(3)), player.toString(), SnowTime.now())).thenApply(mails -> mails.stream().filter(java.util.Objects::nonNull).toList());
    }

    private Mail read(String id, String text, long expires) {
        YamlConfiguration data = new YamlConfiguration();
        try {
            data.loadFromString(text);
        } catch (InvalidConfigurationException | IllegalArgumentException e) {
            plugin.getLogger().log(Level.WARNING, "우편 " + id + "을(를) 읽을 수 없어 건너뜁니다.", e);
            return null;
        }
        List<ItemStack> items = new ArrayList<>();
        for (Object item : data.getList("items", List.of())) if (item instanceof ItemStack stack) items.add(stack);
        return new Mail(id, data.getString("title", ""), data.getString("text", ""), List.copyOf(items), expires);
    }

    /**
     * 우편을 받습니다. 아이템은 플레이어에게 바로 들어가고, 자리가 없으면 발밑에 떨어집니다.
     *
     * @param player 플레이어
     * @param mail 받을 우편
     * @return 받았으면 {@code true}; 이미 받았거나 지난 우편이면 {@code false}
     */
    public CompletableFuture<Boolean> claim(Player player, Mail mail) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        database.update("DELETE FROM " + table + " WHERE id = ? AND uuid = ? AND expires > ?", mail.id(), player.getUniqueId().toString(), SnowTime.now()).whenComplete((count, error) -> {
            if (error != null || count == 0) {
                if (error != null) result.completeExceptionally(error);
                else result.complete(false);
                return;
            }
            Runnable back = () -> send(player.getUniqueId(), mail.title(), mail.text(), mail.left(), mail.items().toArray(ItemStack[]::new)).whenComplete((sent, failed) -> result.complete(false));
            // 받는 사이에 나갔으면 우편을 되돌려 놓음
            SnowScheduler.of(plugin).entity(player, back).run(() -> {
                if (!player.isOnline()) {
                    back.run();
                    return;
                }
                Items.give(player, mail.items().toArray(ItemStack[]::new));
                Ledger.group("mail " + SnowText.of(mail.title()).plain(), () -> mail.items().forEach(item -> Ledger.item(player, item, item.getAmount(), "mail")));
                result.complete(true);
            });
        });
        return result;
    }

    /**
     * 우편함 창을 엽니다. 클릭하면 받습니다.
     *
     * @param player 플레이어
     */
    public void open(Player player) {
        list(player.getUniqueId()).whenComplete((mails, error) -> SnowScheduler.of(plugin).entity(player).run(() -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "우편함을 읽지 못했습니다.", error);
                SnowText.of("<red>우편함을 열지 못했습니다").send(player);
                return;
            }
            List<Mail> left = new ArrayList<>(mails);
            SnowGui.list(plugin, "<dark_gray>우편함", () -> List.copyOf(left), (viewer, mail) -> {
                SnowItem icon = SnowItem.of(mail.items().isEmpty() ? new ItemStack(Material.PAPER) : mail.items().getFirst()).name(mail.title()).clearLore();
                for (String line : mail.text().split("\n")) icon.addLore("<gray>" + line);
                icon.addLore("");
                if (mail.items().size() > 1) icon.addLore("<white>아이템 " + mail.items().size() + "종류");
                return icon.addLore("<yellow>클릭해서 받기 <dark_gray>" + Numbers.time(mail.left()) + " 남음");
            }, (click, mail) -> {
                if (!left.remove(mail)) return;
                click.refresh();
                claim(click.player(), mail).exceptionally(failed -> {
                    plugin.getLogger().log(Level.SEVERE, "우편을 받지 못했습니다.", failed);
                    return false;
                });
            }).open(player);
        }));
    }

    /**
     * 받지 않은 우편을 셉니다.
     *
     * @param player 플레이어
     * @return 우편 수
     */
    public CompletableFuture<Integer> count(UUID player) {
        return ready.thenCompose(ignored -> database.query("SELECT COUNT(*) FROM " + table + " WHERE uuid = ? AND expires > ?", row -> row.getInt(1), player.toString(), SnowTime.now()))
                .thenApply(List::getFirst);
    }
}
