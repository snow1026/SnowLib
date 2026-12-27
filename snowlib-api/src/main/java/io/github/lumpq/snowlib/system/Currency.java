package io.github.lumpq.snowlib.system;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * 플레이어가 가진 숫자입니다. 돈, 기술 점수, 명성, 시즌 포인트에 씁니다. yml에서는 {@code content/currencies}에 정의합니다.
 *
 * <p>설정: {@code name}, {@code format}({@code <amount>}가 숫자로 바뀜), {@code decimals}, {@code start}, {@code max}, {@code vault}(Vault의 돈으로 제공), {@code log}(기록을 남길지)
 */
public interface Currency extends SnowEntry {
    /**
     * ID로 재화를 가리킵니다.
     *
     * @param id ID 또는 짧은 이름
     * @return 항목
     */
    static Currency fromId(String id) { return SnowProvider.get().systems().entry(Currency.class, id); }

    /** {@return 정의된 모든 항목} */
    static List<Currency> all() { return SnowProvider.get().systems().entries(Currency.class); }

    /**
     * 코드로 재화를 만듭니다.
     *
     * @param plugin 소유 플러그인
     * @param name 이름
     * @return 새 builder
     */
    static EntryBuilder<Currency> builder(Plugin plugin, String name) { return new EntryBuilder<>(plugin, Currency.class, name); }

    /**
     * 접속 중인 플레이어의 잔액을 구합니다.
     *
     * @param player 플레이어
     * @return 잔액
     */
    double balance(Player player);

    /**
     * 잔액을 더합니다.
     *
     * @param player 플레이어
     * @param amount 양
     * @param reason 기록에 남길 이유
     */
    void give(Player player, double amount, String reason);

    /**
     * 충분할 때만 뺍니다.
     *
     * @param player 플레이어
     * @param amount 양
     * @param reason 기록에 남길 이유
     * @return 모자라서 빼지 않았으면 {@code false}
     */
    boolean take(Player player, double amount, String reason);

    /**
     * 잔액을 정합니다.
     *
     * @param player 플레이어
     * @param amount 새 잔액
     * @param reason 기록에 남길 이유
     */
    void set(Player player, double amount, String reason);

    /**
     * 다른 플레이어에게 보냅니다. 받는 쪽이 한도를 넘으면 보내지 않습니다.
     *
     * @param from 보내는 플레이어
     * @param to 받는 플레이어
     * @param amount 양; 0보다 커야 함
     * @return 보냈으면 {@code true}
     */
    boolean transfer(Player from, Player to, double amount);

    /**
     * 접속하지 않은 플레이어의 잔액을 읽습니다.
     *
     * @param player 플레이어의 UUID
     * @return 잔액
     */
    CompletableFuture<Double> balance(UUID player);

    /**
     * 접속하지 않은 플레이어의 잔액을 바꿉니다. 0보다 작아지면 바꾸지 않습니다.
     *
     * @param player 플레이어의 UUID
     * @param amount 더할 양; 음수면 뺌
     * @param reason 기록에 남길 이유
     * @return 바꿨으면 {@code true}
     */
    CompletableFuture<Boolean> add(UUID player, double amount, String reason);

    /**
     * 표시할 글로 바꿉니다.
     *
     * @param amount 양
     * @return MiniMessage 글
     */
    String format(double amount);
}
