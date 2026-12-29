package io.github.lumpq.snowlib.core.action;

import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.ai.Mind;
import io.github.lumpq.snowlib.content.Region;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.util.CooldownsImpl;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.system.Gauge;
import org.bukkit.GameMode;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** if와 require 뒤에 적는 조건. ||와 &&로 잇고 앞에 !를 붙여 뒤집음 */
public final class Conditions {
    /** 치환자에도 &lt;와 &gt;가 있으므로 앞뒤에 공백이 있는 것만 비교로 봄 */
    private static final Pattern COMPARE = Pattern.compile("^(.*?)\\s(>=|<=|==|!=|>|<)\\s(.*)$");
    private static final Map<String, CooldownsImpl> COOLDOWNS = new ConcurrentHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private Conditions() {}

    public static boolean test(String text, ActionContext context) {
        for (String any : text.split("\\s*\\|\\|\\s*")) {
            boolean all = true;
            for (String term : any.split("\\s*&&\\s*")) {
                if (!term(term.trim(), context)) {
                    all = false;
                    break; // 뒤에 있는 cost가 빠져나가지 않게 함
                }
            }
            if (all) return true;
        }
        return false;
    }

    private static boolean term(String text, ActionContext context) {
        if (text.startsWith("!")) return !term(text.substring(1).trim(), context);
        try {
            if (text.startsWith("formula ")) return keyword(text.split("\\s+"), context); // 수식 안의 비교는 수식이 처리함
            Matcher compare = COMPARE.matcher(text);
            if (compare.matches()) return compare(value(compare.group(1), context), compare.group(2), value(compare.group(3), context));
            String[] part = resolve(text, context).split("\\s+");
            return keyword(part, context);
        } catch (RuntimeException e) {
            // HUD처럼 계속 확인하는 곳에서 콘솔이 넘치지 않게 같은 조건은 한 번만 알림
            if (WARNED.size() < 1000 && WARNED.add(text)) context.owner().getLogger().warning("조건을 읽을 수 없습니다: " + text + " (" + e.getMessage() + ")");
            return false;
        }
    }

    private static String resolve(String text, ActionContext context) {
        return SnowImpl.get().placeholders().resolvePlain(text.trim(), context.player()).trim();
    }

    /** stat.strength * 2처럼 변수를 쓰는 수식은 계산한 값 */
    private static String value(String text, ActionContext context) {
        String resolved = resolve(text, context);
        OptionalDouble number = SnowImpl.get().systems().numeric(resolved, context);
        return number.isPresent() ? String.valueOf(number.getAsDouble()) : resolved;
    }

    /** 둘 다 숫자면 크기로, 아니면 글로 비교 */
    static boolean compare(String left, String operator, String right) {
        int order;
        try {
            order = Double.compare(Double.parseDouble(left), Double.parseDouble(right));
        } catch (NumberFormatException e) {
            if (!operator.equals("==") && !operator.equals("!=")) return false;
            order = left.equalsIgnoreCase(right) ? 0 : 1;
        }
        return switch (operator) {
            case ">=" -> order >= 0;
            case "<=" -> order <= 0;
            case ">" -> order > 0;
            case "<" -> order < 0;
            case "!=" -> order != 0;
            default -> order == 0;
        };
    }

    private static boolean keyword(String[] part, ActionContext context) {
        String word = part[0].toLowerCase(Locale.ROOT);
        if (word.equals("chance")) return ThreadLocalRandom.current().nextDouble(100) < Double.parseDouble(part[1].replace("%", ""));
        if (word.equals("true") || word.equals("false")) return word.equals("true"); // 치환자가 참이나 거짓을 돌려준 경우
        BiPredicate<ActionContext, List<String>> custom = SnowImpl.get().systems().condition(word);
        if (custom != null) return custom.test(context, List.of(part).subList(1, part.length));
        if (word.equals("mob-state")) { // 몹의 기술에서만
            Mind mind = context.self() instanceof Mob mob ? Mind.of(mob) : null;
            return mind != null && List.of(part).subList(1, part.length).contains(mind.state());
        }
        Player player = context.player();
        if (player == null) return false;
        return switch (word) {
            case "permission" -> player.hasPermission(part[1]);
            case "op" -> player.isOp();
            case "sneaking" -> player.isSneaking();
            case "sprinting" -> player.isSprinting();
            case "flying" -> player.isFlying() || player.isGliding();
            case "gamemode" -> player.getGameMode() == GameMode.valueOf(part[1].toUpperCase(Locale.ROOT));
            case "world" -> player.getWorld().getName().equalsIgnoreCase(part[1]);
            case "region" -> Region.fromId(part[1]).contains(player.getLocation()) || io.github.lumpq.snowlib.hook.Protection.regions(player.getLocation()).contains(part[1]); // WorldGuard의 구역도
            case "bedrock" -> io.github.lumpq.snowlib.hook.Bedrock.is(player);
            case "server" -> List.of(part).subList(1, part.length).contains(io.github.lumpq.snowlib.network.Network.server().name());
            case "fighting" -> Combat.inFight(player, Duration.ofMillis(part.length > 1 ? ActionScript.ticks(part[1], context) * 50 : 10_000));
            case "shielded" -> Combat.shield(player) >= (part.length > 1 ? Double.parseDouble(part[1]) : 0.01);
            case "controlled" -> java.util.Arrays.stream(Control.values()).anyMatch(control -> (part.length < 2 || control.name().equalsIgnoreCase(part[1])) && Combat.controlled(player, control));
            case "day" -> player.getWorld().getTime() < 13000;
            case "night" -> player.getWorld().getTime() >= 13000;
            case "item" -> count(player, id(part[1])) >= (part.length > 2 ? Integer.parseInt(part[2]) : 1);
            case "holding" -> id(part[1]).equals(idOf(player.getInventory().getItemInMainHand()));
            case "cooldown" -> COOLDOWNS.computeIfAbsent(part[1], key -> new CooldownsImpl())
                    .tryUse(player.getUniqueId(), Duration.ofMillis(ActionScript.ticks(part[2], context) * 50));
            case "cost" -> pay(player, part);
            default -> throw new IllegalArgumentException("알 수 없는 조건: " + part[0]);
        };
    }

    // ---- 대가 ----
    /** 모자라면 아무것도 빼지 않고 false */
    private static boolean pay(Player player, String[] part) {
        switch (part[1].toLowerCase(Locale.ROOT)) {
            case "item" -> { return take(player, id(part[2]), part.length > 3 ? Integer.parseInt(part[3]) : 1); }
            case "level" -> {
                int amount = Integer.parseInt(part[2]);
                if (player.getLevel() < amount) return false;
                player.setLevel(player.getLevel() - amount);
                return true;
            }
            case "food" -> {
                int amount = Integer.parseInt(part[2]);
                if (player.getFoodLevel() < amount) return false;
                player.setFoodLevel(player.getFoodLevel() - amount);
                return true;
            }
            case "health" -> {
                double amount = Double.parseDouble(part[2]);
                if (player.getHealth() <= amount) return false; // 이걸로 죽지는 않게 함
                player.setHealth(player.getHealth() - amount);
                return true;
            }
            case "var" -> {
                double amount = Double.parseDouble(part[3]);
                double now = Variables.number(player, part[2]);
                if (now < amount) return false;
                Variables.set(player, part[2], Variables.format(now - amount));
                return true;
            }
            case "gauge" -> { return Gauge.fromId(part[2]).take(player, Double.parseDouble(part[3])); }
            case "currency" -> { return Currency.fromId(part[2]).take(player, Double.parseDouble(part[3]), "cost"); }
            default -> throw new IllegalArgumentException("cost에는 item, level, food, health, var, gauge, currency만 쓸 수 있습니다: " + part[1]);
        }
    }

    /** 바닐라 아이템은 minecraft:를 뗀 이름, 커스텀 아이템은 namespace까지 */
    private static String id(String text) {
        String id = text.toLowerCase(Locale.ROOT);
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    private static String idOf(ItemStack item) {
        if (item == null || item.getType().isAir()) return "";
        String custom = SnowImpl.get().content().idOf(item);
        return custom != null ? custom : item.getType().getKey().getKey();
    }

    static int count(Player player, String id) {
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) if (id.equals(idOf(item))) total += item.getAmount();
        return total;
    }

    static boolean take(Player player, String id, int amount) {
        if (count(player, id) < amount) return false;
        PlayerInventory inventory = player.getInventory();
        int left = amount;
        for (int slot = 0; slot < inventory.getStorageContents().length && left > 0; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (!id.equals(idOf(item))) continue;
            int used = Math.min(left, item.getAmount());
            left -= used;
            item.setAmount(item.getAmount() - used);
            inventory.setItem(slot, item.getAmount() > 0 ? item : null);
        }
        return true;
    }
}
