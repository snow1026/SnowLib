package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.system.Currency;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Vault의 Economy를 프록시로 구현함. Vault를 빌드에 넣지 않아도 됨 */
final class VaultBridge implements InvocationHandler {
    private final Class<?> type;
    private final Constructor<?> response;
    private final Object success;
    private final Object failure;
    private final Object unsupported;
    private final Currency currency;
    private final int decimals;
    private Object service;

    private VaultBridge(ClassLoader loader, Currency currency, int decimals) throws ReflectiveOperationException {
        this.currency = currency;
        this.decimals = decimals;
        type = Class.forName("net.milkbowl.vault.economy.Economy", true, loader);
        Class<?> kind = Class.forName("net.milkbowl.vault.economy.EconomyResponse$ResponseType", true, loader);
        response = Class.forName("net.milkbowl.vault.economy.EconomyResponse", true, loader).getConstructor(double.class, double.class, kind, String.class);
        success = kind.getField("SUCCESS").get(null);
        failure = kind.getField("FAILURE").get(null);
        unsupported = kind.getField("NOT_IMPLEMENTED").get(null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static VaultBridge register(Plugin plugin, Currency currency, int decimals) throws ReflectiveOperationException {
        Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
        if (vault == null) throw new ClassNotFoundException("Vault");
        VaultBridge bridge = new VaultBridge(vault.getClass().getClassLoader(), currency, decimals);
        bridge.service = Proxy.newProxyInstance(bridge.type.getClassLoader(), new Class<?>[] {bridge.type}, bridge);
        Bukkit.getServicesManager().register((Class) bridge.type, bridge.service, plugin, ServicePriority.High);
        return bridge;
    }

    void unregister() { Bukkit.getServicesManager().unregister(type, service); }

    /** 이름으로 받는 예전 메서드도 있으므로 첫 인자의 타입으로 구분함 */
    private static OfflinePlayer player(Object value) { return value instanceof OfflinePlayer player ? player : Bukkit.getOfflinePlayer(String.valueOf(value)); }

    private double balance(OfflinePlayer player) {
        if (player instanceof Player online) return currency.balance(online);
        Player online = player.getPlayer();
        // Vault는 결과를 바로 돌려줘야 하므로 접속하지 않은 플레이어는 저장소를 기다림
        return online != null ? currency.balance(online) : currency.balance(player.getUniqueId()).orTimeout(5, TimeUnit.SECONDS).join();
    }

    private Object change(OfflinePlayer player, double amount, boolean withdraw) throws ReflectiveOperationException {
        if (amount < 0 || !Double.isFinite(amount)) return response.newInstance(0.0, balance(player), failure, "잘못된 금액");
        Player online = player.getPlayer();
        boolean done;
        if (online == null) {
            done = currency.add(player.getUniqueId(), withdraw ? -amount : amount, "vault").orTimeout(5, TimeUnit.SECONDS).join();
        } else if (withdraw) {
            done = currency.take(online, amount, "vault");
        } else {
            currency.give(online, amount, "vault");
            done = true;
        }
        return response.newInstance(done ? amount : 0.0, balance(player), done ? success : failure, done ? "" : "잔액이 부족합니다");
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        return switch (method.getName()) {
            case "isEnabled", "hasAccount", "createPlayerAccount" -> true;
            case "getName", "toString" -> "SnowLibrary";
            case "hasBankSupport" -> false;
            case "fractionalDigits" -> decimals;
            case "format" -> io.github.lumpq.snowlib.text.SnowText.of(currency.format((double) args[0])).plain();
            case "currencyNamePlural", "currencyNameSingular" -> io.github.lumpq.snowlib.text.SnowText.of(currency.displayName()).plain();
            case "getBalance" -> balance(player(args[0]));
            case "has" -> balance(player(args[0])) >= (double) args[args.length - 1];
            case "withdrawPlayer" -> change(player(args[0]), (double) args[args.length - 1], true);
            case "depositPlayer" -> change(player(args[0]), (double) args[args.length - 1], false);
            case "getBanks" -> List.of();
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> response.newInstance(0.0, 0.0, unsupported, "은행은 지원하지 않습니다");
        };
    }
}
