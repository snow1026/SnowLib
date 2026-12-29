package io.github.lumpq.snowexample;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.combat.Find;
import io.github.lumpq.snowlib.combat.Modifier;
import io.github.lumpq.snowlib.math.Growth;
import io.github.lumpq.snowlib.math.Pity;
import io.github.lumpq.snowlib.math.Weighted;
import io.github.lumpq.snowlib.network.Network;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.player.Snapshot;
import io.github.lumpq.snowlib.trade.Price;
import io.github.lumpq.snowlib.data.BlockData;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/** API를 하나씩 불러 봄. 플레이어의 값은 점검이 끝나면 되돌림 */
final class ExampleChecks {
    private final Player player;
    private final SnowExample plugin;
    private int passed;
    private final List<String> failed = new ArrayList<>();

    private ExampleChecks(SnowExample plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
    }

    static List<String> run(SnowExample plugin, Player player) {
        ExampleChecks checks = new ExampleChecks(plugin, player);
        checks.all();
        SnowText.of("<aqua>자동 점검: 성공 <green>" + checks.passed + "</green>, 실패 <red>" + checks.failed.size()).send(player);
        checks.failed.forEach(line -> SnowText.of("<red>✘ " + SnowText.escape(line)).send(player));
        plugin.getLogger().info("자동 점검: 성공 " + checks.passed + ", 실패 " + checks.failed);
        return checks.failed;
    }

    private void check(String name, Callable<Boolean> test) {
        try {
            if (test.call()) passed++;
            else failed.add(name);
        } catch (Exception e) {
            failed.add(name + ": " + e);
            plugin.getLogger().log(java.util.logging.Level.WARNING, name, e);
        }
    }

    private boolean released() {
        Combat.release(player, Control.SILENCE);
        return !Combat.controlled(player, Control.SILENCE);
    }

    private void all() {
        Stat power = Stat.fromId("power");
        Gauge mana = Gauge.fromId("mana");
        Currency gold = Currency.fromId("gold");
        check("수식 연산", () -> Formula.of("2 + 3 * 4 ^ 2 / 2 - 1").eval(player) == 25);
        check("수식 변수", () -> Formula.of("level * 2 + (health > 0 ? 1 : 0)").eval(player, Map.of("level", 3.0)) == 7);
        check("추가한 함수", () -> Math.abs(Formula.of("soft(100, 100)").eval(player) - 50) < 0.001);
        check("틀린 수식은 알려 줌", () -> {
            try {
                Formula.of("2 + * 3");
                return false;
            } catch (IllegalArgumentException e) {
                return true;
            }
        });
        check("능력치 증감", () -> {
            double before = power.value(player);
            power.add(player, StatModifier.add("check", 10));
            double added = power.value(player);
            power.add(player, StatModifier.percent("check", 100));
            double doubled = power.value(player);
            power.remove(player, "check");
            return added > before && doubled > before && Math.abs(power.value(player) - before) < 0.001;
        });
        check("게이지", () -> {
            double before = mana.value(player);
            mana.set(player, 50);
            boolean took = mana.take(player, 20) && !mana.take(player, 1000) && Math.abs(mana.value(player) - 30) < 1;
            mana.set(player, before);
            return took;
        });
        check("상태", () -> {
            Status bless = Status.fromId("blessed");
            boolean applied = bless.apply(player, null) && bless.stacks(player) == 1 && !bless.remaining(player).isZero();
            return applied && bless.remove(player) && bless.stacks(player) == 0;
        });
        check("재화", () -> {
            double before = gold.balance(player);
            gold.give(player, 100, "check");
            return gold.take(player, 100, "check") && !gold.take(player, 1e14, "check") && gold.balance(player) == before;
        });
        check("기술 배우기", () -> {
            Ability slash = Ability.fromId("arrows");
            int before = slash.level(player);
            slash.learn(player, 1);
            boolean learned = slash.level(player) >= 1;
            slash.learn(player, before);
            return learned;
        });
        check("피해 단계", () -> {
            LivingEntity target = player.getWorld().spawn(ExampleMenu.ahead(player, 3), org.bukkit.entity.Cow.class);
            target.setSilent(true);
            double full = target.getHealth();
            double dealt = Damage.of(3).type("lightning").attacker(player).deal(target);
            boolean hurt = target.getHealth() < full;
            target.remove();
            return dealt >= 3 && hurt;
        });
        check("아이템 옵션과 저장", () -> {
            ItemStack sword = Snow.get().content().item("snowexample:flame_sword", 1, player).orElseThrow();
            ItemData data = ItemData.of(sword);
            ItemStack upgraded = data.level(3).value("owner", player.getName()).gem(0, "snowexample:red_gem").apply(sword);
            ItemData again = ItemData.of(SnowItem.load(SnowItem.save(upgraded)));
            return !data.affixes().isEmpty() && again.level() == 3 && again.gems().getFirst().equals("snowexample:red_gem") && again.values().get("owner").equals(player.getName());
        });
        check("장비 칸", () -> {
            EquipSlot ring = EquipSlot.fromId("ring");
            ItemStack old = ring.items(player).getFirst();
            ItemStack item = Snow.get().content().item("snowexample:ruby_ring", 1, player).orElseThrow();
            double before = power.value(player);
            ring.set(player, 0, item);
            Snow.get().systems().refresh(player);
            boolean worn = item.equals(ring.items(player).getFirst()) && (old != null || power.value(player) > before);
            ring.set(player, 0, old);
            return worn && ring.accepts(item) && !EquipSlot.fromId("necklace").accepts(item);
        });
        check("목표", () -> {
            Objective wave = Objective.fromId("wave");
            if (wave.state(player) == Objective.State.ACTIVE) return true;
            int before = wave.completed(player);
            if (before > 0) return wave.state(player) == Objective.State.DONE;
            double money = gold.balance(player);
            boolean started = wave.start(player);
            Activity.report(player, "wave", "hand", 1);
            boolean done = wave.completed(player) == 1 && gold.balance(player) == money + 5;
            wave.reset(player);
            gold.set(player, money, "check");
            return started && done;
        });
        check("블록 데이터", () -> {
            Block block = player.getLocation().getBlock();
            BlockData.set(plugin, block, "check", "눈\n사람");
            boolean saved = "눈\n사람".equals(BlockData.get(plugin, block, "check"));
            BlockData.set(plugin, block, "check", null);
            return saved && BlockData.get(plugin, block, "check") == null;
        });
        check("DataMap", () -> {
            plugin.warps().put("__check", new SnowExample.Warp("world", 1, 2, 3));
            return plugin.warps().get("__check").orElseThrow().y() == 2 && plugin.warps().remove("__check").isPresent();
        });
        check("치환자", () -> SnowText.of("<stat:power> <gauge_max:mana> <formula:1 + 1>").plain(player).endsWith(" 2"));
        check("이미지 HUD", () -> Hud.all().contains(Hud.fromId("snowexample:energy")));
        check("전투 상태", () -> {
            Combat.modify(player, Modifier.TAKEN, "check", 25, Duration.ofSeconds(5));
            Combat.shield(player, "check", 3, Duration.ofSeconds(5));
            boolean applied = Combat.modifier(player, Modifier.TAKEN) >= 25 && Combat.shield(player) >= 3;
            Combat.modify(player, Modifier.TAKEN, "check", 0, Duration.ZERO);
            Combat.shield(player, "check", 0, Duration.ZERO);
            return applied && Combat.control(player, Control.SILENCE, Duration.ofSeconds(1), null) && Ability.fromId("shockwave").cast(player) == Ability.Result.PREVENTED && released();
        });
        check("주변 찾기", () -> {
            LivingEntity cow = player.getWorld().spawn(ExampleMenu.ahead(player, 3), org.bukkit.entity.Cow.class);
            boolean found = Find.from(player).cone(6, 60).enemies().list().contains(cow) && !Find.from(player).ring(20, 30).list().contains(cow);
            cow.remove();
            return found;
        });
        check("경험치 곡선과 추첨", () -> Growth.linear(100, 50).levelOf(250, 10) == 3 && Pity.of(0).guaranteed(1).roll(player.getUniqueId()) && Weighted.<String>of().add("a", 1).pick().equals("a"));
        check("인벤토리 저장", () -> {
            Snapshot saved = Snapshot.load(Snapshot.of(player).save());
            return saved.items().size() == java.util.Arrays.stream(player.getInventory().getContents()).filter(item -> !Items.isEmpty(item)).count() && saved.location() != null;
        });
        check("값", () -> Price.parse("currency:gold 0, level 0").has(player) && Price.FREE.pay(player));
        check("여러 서버", () -> {
            var channel = io.github.lumpq.snowlib.network.NetChannel.of(plugin, "check", String.class).answer(Integer.class, text -> java.util.concurrent.CompletableFuture.completedFuture(text.length()));
            var map = io.github.lumpq.snowlib.network.SharedMap.of(plugin, "check", Integer.class);
            map.put("a", 3);
            channel.ask(Network.server().name(), "눈사람", Integer.class).thenAccept(size -> SnowText.of("<gray>자신에게 물어본 답: " + size).send(player));
            return Network.servers().contains(Network.server()) && Network.player(player.getUniqueId()).isPresent() && map.get("a").orElse(0) == 3;
        });
        check("거래 기록", () -> {
            io.github.lumpq.snowlib.ledger.Ledger.write(player, "check", "check", 1, "자동 점검");
            return io.github.lumpq.snowlib.ledger.Ledger.enabled();
        });
        check("성능과 땅", () -> io.github.lumpq.snowlib.perf.Perf.time(plugin, "check", () -> 1) == 1 && io.github.lumpq.snowlib.hook.Protection.canBuild(player, player.getLocation()) && !io.github.lumpq.snowlib.hook.Bedrock.is(player));
        check("항목 이름", () -> SnowText.of(gold.displayName()).plain().equals("골드") && Ability.fromId("shockwave").exists() && !Ability.fromId("없는기술").exists());
    }
}
