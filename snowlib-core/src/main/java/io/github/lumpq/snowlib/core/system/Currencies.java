package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.core.content.Store;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.system.CurrencyChangeEvent;
import io.github.lumpq.snowlib.util.SnowTime;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/** 재화의 잔액과 기록 */
final class Currencies {
    record Definition(String name, String format, int decimals, double start, double max, boolean vault, boolean log) {}

    private final Systems systems;
    final Store<Definition> store = new Store<>((name, section) -> parse(section), (id, currency) -> vault(id, currency), id -> {});
    private VaultBridge vault;

    Currencies(Systems systems) {
        this.systems = systems;
        systems.bind(Currency.class, "currencies", store, Handle::new);
    }

    private static Definition parse(ConfigurationSection s) {
        String format = s.getString("format", "<amount>");
        if (!format.contains("<amount>")) throw new IllegalArgumentException("format에 <amount>를 넣으세요: " + format);
        return new Definition(s.getString("name"), format, s.getInt("decimals"), s.getDouble("start"), s.getDouble("max", 1e15), s.getBoolean("vault"), s.getBoolean("log"));
    }

    void start() {
        if (systems.database() == null) return;
        systems.database().update("CREATE TABLE IF NOT EXISTS currency_log (time BIGINT NOT NULL, uuid VARCHAR(36) NOT NULL, currency VARCHAR(100) NOT NULL, amount DOUBLE NOT NULL, balance DOUBLE NOT NULL, reason VARCHAR(200))");
    }

    void stop() {
        if (vault != null) vault.unregister();
        vault = null;
    }

    /** Vault가 있으면 이 재화를 서버의 돈으로 제공함 */
    private void vault(String id, Definition currency) {
        if (!currency.vault() || !systems.enabled() || vault != null || !Bukkit.getPluginManager().isPluginEnabled("Vault")) return;
        try {
            vault = VaultBridge.register(systems.plugin(), new Handle(id), currency.decimals());
            systems.plugin().getLogger().info("Vault의 돈으로 재화 '" + id + "'을(를) 제공합니다.");
        } catch (ReflectiveOperationException | LinkageError e) {
            systems.plugin().getLogger().log(Level.WARNING, "Vault에 연결할 수 없습니다.", e);
        }
    }

    double balance(Player player, String id) {
        Definition currency = Systems.need(store, id);
        return systems.state(player).balances.getOrDefault(id, currency.start());
    }

    private double round(Definition currency, double value) {
        double unit = Math.pow(10, Math.max(0, currency.decimals()));
        double scaled = value * unit;
        return Math.abs(scaled) < 9e15 ? Math.round(scaled) / unit : value; // 더 크면 소수까지 정확히 담을 수 없음
    }

    /** 숫자가 아니거나 끝없는 값이 잔액을 망가뜨리지 않게 함 */
    private static void check(double amount) {
        if (!(amount >= 0) || Double.isInfinite(amount)) throw new IllegalArgumentException("재화의 양은 0 이상의 숫자여야 합니다: " + amount);
    }

    /** @return 이벤트가 취소되면 false */
    private boolean change(Player player, String id, double next, String reason) {
        Definition currency = Systems.need(store, id);
        double from = balance(player, id);
        double to = Math.clamp(round(currency, next), 0, currency.max());
        if (from == to) return true;
        CurrencyChangeEvent event = Systems.call(new CurrencyChangeEvent(player, new Handle(id), from, to, reason));
        if (event.isCancelled()) return false;
        to = Math.clamp(round(currency, event.getTo()), 0, currency.max());
        systems.state(player).balances.put(id, to);
        log(player.getUniqueId(), id, currency, to - from, to, reason);
        systems.objectives().report(player, to > from ? "currency" : "spend", List.of(id), Math.abs(to - from));
        return true;
    }

    private void log(UUID player, String id, Definition currency, double amount, double balance, String reason) {
        if (currency.log()) systems.database().update("INSERT INTO currency_log (time, uuid, currency, amount, balance, reason) VALUES (?, ?, ?, ?, ?, ?)",
                SnowTime.now(), player.toString(), id, amount, balance, reason == null ? "" : reason.substring(0, Math.min(200, reason.length())));
    }

    private final class Handle extends BaseEntry implements Currency {
        Handle(String id) { super(id); }

        @Override
        public boolean exists() { return store.get(id()) != null; }

        @Override
        String name() { return exists() ? store.get(id()).name() : null; }

        @Override
        public double balance(Player player) { return Currencies.this.balance(player, id()); }

        @Override
        public boolean give(Player player, double amount, String reason) {
            check(amount);
            return change(player, id(), balance(player) + amount, reason);
        }

        @Override
        public boolean take(Player player, double amount, String reason) {
            check(amount);
            return balance(player) >= amount && change(player, id(), balance(player) - amount, reason);
        }

        @Override
        public void set(Player player, double amount, String reason) {
            check(amount);
            change(player, id(), amount, reason);
        }

        @Override
        public boolean transfer(Player from, Player to, double amount) {
            Definition currency = Systems.need(store, id());
            if (!(round(currency, amount) > 0) || from.equals(to) || balance(to) + amount > currency.max()) return false;
            if (!take(from, amount, "transfer to " + to.getName())) return false;
            if (change(to, id(), balance(to) + amount, "transfer from " + from.getName())) return true;
            give(from, amount, "transfer cancelled");
            return false;
        }

        @Override
        public CompletableFuture<Double> balance(UUID player) {
            Definition currency = Systems.need(store, id());
            return systems.data().load(player).thenApply(state -> state.balances.getOrDefault(id(), currency.start()));
        }

        @Override
        public CompletableFuture<Boolean> add(UUID player, double amount, String reason) {
            if (!Double.isFinite(amount)) throw new IllegalArgumentException("재화의 양이 숫자가 아닙니다: " + amount);
            Definition currency = Systems.need(store, id());
            boolean[] done = {false};
            double[] after = {0};
            return systems.data().edit(player, state -> {
                double to = round(currency, state.balances.getOrDefault(id(), currency.start()) + amount);
                if (to >= 0 && to <= currency.max()) {
                    state.balances.put(id(), to);
                    done[0] = true;
                    after[0] = to;
                }
                return state;
            }).thenApply(ignored -> {
                if (done[0]) log(player, id(), currency, amount, after[0], reason);
                return done[0];
            });
        }

        @Override
        public String format(double amount) {
            Definition currency = Systems.need(store, id());
            return currency.format().replace("<amount>", String.format(Locale.ROOT, "%,." + Math.max(0, currency.decimals()) + "f", amount));
        }
    }
}
