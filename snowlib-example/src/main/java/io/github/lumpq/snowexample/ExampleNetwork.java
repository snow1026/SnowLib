package io.github.lumpq.snowexample;

import io.github.lumpq.snowlib.SnowKit;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.hook.Bedrock;
import io.github.lumpq.snowlib.hook.Protection;
import io.github.lumpq.snowlib.input.SnowForm;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.ledger.Ledger;
import io.github.lumpq.snowlib.ledger.LedgerEntry;
import io.github.lumpq.snowlib.network.NetChannel;
import io.github.lumpq.snowlib.network.Network;
import io.github.lumpq.snowlib.network.NetworkLocation;
import io.github.lumpq.snowlib.network.NetworkPlayerEvent;
import io.github.lumpq.snowlib.network.NetworkServer;
import io.github.lumpq.snowlib.network.SharedMap;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.perf.PerfReport;
import io.github.lumpq.snowlib.player.Items;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.text.Numbers;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** 여러 서버 연동, 거래 기록, 성능 측정, 땅 보호와 Bedrock의 예. 서버가 하나뿐이어도 모두 동작함. 메뉴의 '큰 서버'에서 눌러 볼 수 있음 */
final class ExampleNetwork {
    private record Tool(Material icon, String name, String hint, Consumer<Player> run) {}

    /** 다른 서버에 물어본 상태의 답 */
    record State(String version, double tps, int players) {}

    private final SnowExample plugin;
    private final SnowKit kit;
    private final List<Tool> tools = new ArrayList<>();
    private final NetChannel<String> state;
    private final SharedMap<Integer> counts;
    private final SharedMap<NetworkLocation> homes;
    private final Map<UUID, Location> claims = new ConcurrentHashMap<>();

    ExampleNetwork(SnowExample plugin) {
        this.plugin = plugin;
        kit = SnowKit.of(plugin);
        state = NetChannel.of(plugin, "state", String.class)
                .answer(State.class, question -> CompletableFuture.completedFuture(new State(Bukkit.getBukkitVersion(), Perf.tps(), Bukkit.getOnlinePlayers().size())));
        counts = SharedMap.of(plugin, "counts", Integer.class);
        homes = SharedMap.of(plugin, "homes", NetworkLocation.class);
        kit.on(NetworkPlayerEvent.class, event -> { // 다른 서버의 접속 알림
            if (event.getType() == NetworkPlayerEvent.Type.JOIN && !event.getPlayer().server().equals(Network.server().name()))
                Bukkit.getOnlinePlayers().forEach(player -> SnowText.of("<gray>[" + event.getPlayer().server() + "] " + event.getPlayer().name() + " 접속").send(player));
        });
        // 땅 플러그인을 연결하는 예: 주인이 아니면 8칸 안에서 짓거나 싸우거나 기술을 쓸 수 없음
        Protection.register(plugin, (player, at, action) -> claims.entrySet().stream().allMatch(claim -> claim.getKey().equals(player.getUniqueId()) || !near(claim.getValue(), at)));
        servers();
        ledger();
        others();
    }

    private static boolean near(Location first, Location second) { return first.getWorld() == second.getWorld() && first.distanceSquared(second) < 64; }

    private void tool(Material icon, String name, String hint, Consumer<Player> run) { tools.add(new Tool(icon, name, hint, run)); }

    private void tell(Player player, String mini) { SnowText.of(mini).send(player); }

    void open(Player player) {
        SnowGui.list(plugin, "<dark_aqua>큰 서버", () -> tools, (viewer, tool) -> SnowItem.of(tool.icon()).name("<yellow>" + tool.name()).lore("<gray>" + tool.hint()).hideAll(), (click, tool) -> {
            click.close();
            kit.entity(click.player()).after(Duration.ofMillis(200), () -> tool.run().accept(click.player()));
        }).open(player);
    }

    // ---- 여러 서버 ----
    private void servers() {
        tool(Material.COMPASS, "서버 목록", "누르면 그 서버로 이동합니다", player -> SnowGui.<NetworkServer>list(plugin, "<dark_aqua>서버 " + Network.servers().size() + "개", Network::servers,
                (viewer, server) -> SnowItem.of(server.name().equals(Network.server().name()) ? Material.LIME_CONCRETE : server.joinable() ? Material.LIGHT_BLUE_CONCRETE : Material.RED_CONCRETE)
                        .name("<white>" + server.name()).lore("<gray>" + server.group(), "<gray>접속자 <white>" + server.players() + "/" + server.maxPlayers(), "<gray>TPS <white>" + server.tps()),
                (click, server) -> {
                    click.close();
                    Network.send(click.player(), server.name()).thenAccept(moved -> {
                        if (!moved) tell(click.player(), "<red>옮기지 못했습니다. 프록시를 거쳐 접속했는지 확인하세요");
                    });
                }).open(player));
        tool(Material.BELL, "모든 서버에 인사", "Network.broadcast", player -> Network.broadcast("<gold>" + player.getName() + "</gold> <gray>님이 " + Network.server().name() + " 서버에서 인사합니다"));
        tool(Material.SLIME_BALL, "함께 세기", "모든 서버가 같은 숫자를 올립니다. 동시에 눌러도 잃지 않습니다", player ->
                counts.update("clicks", old -> old == null ? 1 : old + 1).thenAccept(now -> tell(player, "<green>모두 합쳐 " + now.orElse(0) + "번 눌렀습니다")));
        tool(Material.ENDER_EYE, "다른 서버에 물어보기", "서버마다 버전과 TPS를 물어보고 답을 기다립니다", player -> {
            for (NetworkServer server : Network.servers()) {
                state.ask(server.name(), "how are you", State.class).whenComplete((answer, error) -> tell(player, error != null ? "<red>" + server.name() + ": 답이 없습니다"
                        : "<white>" + server.name() + " <gray>" + answer.version() + ", TPS " + String.format(Locale.ROOT, "%.1f", answer.tps()) + ", " + answer.players() + "명"));
            }
        });
        tool(Material.RED_BED, "어디서든 돌아올 자리 정하기", "서버 이름까지 담은 위치를 모든 서버가 함께 봅니다", player -> homes.put(player.getUniqueId().toString(), NetworkLocation.of(player.getLocation())).whenComplete((done, error) ->
                tell(player, error == null ? "<green>정했습니다: " + Network.server().name() : "<red>" + error.getMessage())));
        tool(Material.ENDER_PEARL, "정한 자리로 가기", "다른 서버에 있어도 그 자리로 이동합니다", player -> homes.get(player.getUniqueId().toString()).ifPresentOrElse(
                home -> Network.teleport(player, home).thenAccept(moved -> tell(player, moved ? "<green>도착했습니다" : "<red>갈 수 없습니다")), () -> tell(player, "<gray>먼저 자리를 정하세요")));
        tool(Material.CLOCK, "한 서버에서만 실행", "모든 서버가 불러도 10초에 한 번, 한 곳에서만 실행됩니다", player -> {
            for (int i = 0; i < 3; i++) Network.once("snowexample:once", Duration.ofSeconds(10), () -> Network.broadcast("<aqua>" + Network.server().name() + " 서버가 실행했습니다"));
        });
    }

    // ---- 거래 기록 ----
    private void ledger() {
        tool(Material.GOLD_INGOT, "골드 100으로 다이아 3개 사기", "재화와 아이템을 한 묶음으로 기록합니다", player -> {
            Currency gold = Currency.fromId("snowexample:gold");
            boolean bought = Ledger.group("예시 구매", player, null, () -> {
                if (!gold.take(player, 100, "buy")) return false;
                ItemStack diamonds = new ItemStack(Material.DIAMOND, 3);
                Items.give(player, diamonds.clone());
                Ledger.item(player, diamonds, 3, "buy");
                return true;
            });
            tell(player, bought ? "<green>샀습니다. '내 기록'에서 되돌려 보세요" : "<red>골드가 부족합니다");
        });
        tool(Material.WRITABLE_BOOK, "내 기록 보고 되돌리기", "최근 하루의 기록. 누르면 함께 일어난 일을 모두 되돌립니다", player ->
                Ledger.find().player(player.getUniqueId()).last(Duration.ofDays(1)).limit(200).list().whenComplete((entries, error) -> kit.entity(player).run(() -> {
                    if (error != null) tell(player, "<red>" + error.getMessage());
                    else show(player, new ArrayList<>(entries));
                })));
        tool(Material.EMERALD, "하루 동안 골드를 많이 번 사람", "Ledger.find().key(\"gold\").gains().top(5)", player -> Ledger.find().key("snowexample:gold").last(Duration.ofDays(1)).gains().top(5).thenAccept(all ->
                all.forEach(total -> tell(player, "<white>" + total.name() + " <green>+" + Numbers.commas(total.amount())))));
    }

    private void show(Player player, List<LedgerEntry> entries) {
        SnowGui.list(plugin, "<dark_aqua>내 기록", () -> entries, (viewer, entry) -> SnowItem.of(entry.kind().equals("item") ? Material.CHEST : Material.GOLD_NUGGET)
                .name((entry.amount() > 0 ? "<green>" : "<red>") + Numbers.signed(entry.amount()) + " <white>" + SnowText.escape(entry.key()))
                .lore("<gray>" + SnowText.escape(entry.reason()), "<dark_gray>" + Numbers.time(entry.age()) + " 전", "<yellow>클릭해서 되돌리기"), (click, entry) -> {
            click.close();
            (entry.group() == null ? Ledger.undo(entry.id()) : Ledger.undoGroup(entry.group())).thenAccept(result ->
                    tell(click.player(), "<green>되돌림 " + result.done().size() + "개" + (result.failed().isEmpty() ? "" : " <red>실패: " + String.join(", ", result.failed().values()))));
        }).open(player);
    }

    // ---- 성능, 보호, Bedrock ----
    private void others() {
        tool(Material.SPYGLASS, "5초 동안 성능 재기", "일부러 넣은 느린 작업이 위에 보입니다", player -> {
            tell(player, "<gray>재는 중...");
            io.github.lumpq.snowlib.scheduler.SnowScheduler.of(plugin).global().runTimer(1, 2, task -> { // 한 번에 3ms를 쓰는 작업
                if (!Perf.running()) task.cancel();
                else Perf.time(plugin, "일부러 느린 작업", () -> {
                    long until = System.nanoTime() + 3_000_000;
                    while (System.nanoTime() < until) Thread.onSpinWait();
                });
            });
            Perf.measure(Duration.ofSeconds(5)).thenAccept(report -> {
                tell(player, String.format(Locale.ROOT, "<aqua>TPS %.1f, 라이브러리로 실행한 작업 %.2fms/틱", report.tps(), report.perTick()));
                for (PerfReport.Section section : report.sections().stream().limit(5).toList()) tell(player, String.format(Locale.ROOT, "<yellow>%.3fms <white>%s %s", report.perTick(section), section.kind(), SnowText.escape(section.name())));
            });
        });
        tool(Material.SHIELD, "여기를 내 땅으로", "8칸 안에서 다른 사람이 기술을 쓰거나 싸울 수 없습니다. 다시 누르면 없앱니다", player -> {
            boolean made = claims.remove(player.getUniqueId()) == null;
            if (made) claims.put(player.getUniqueId(), player.getLocation());
            tell(player, made ? "<green>8칸을 지킵니다" : "<gray>땅을 없앴습니다");
        });
        tool(Material.FILLED_MAP, "이 자리에서 할 수 있는 일", "예시의 땅, 구역, WorldGuard를 함께 확인합니다", player -> {
            for (Protection.Action action : Protection.Action.values()) tell(player, (Protection.allows(player, player.getLocation(), action) ? "<green>✔ " : "<red>✘ ") + action);
            tell(player, "<gray>구역: " + Protection.regions(player.getLocation()));
        });
        tool(Material.TRIPWIRE_HOOK, "내 클라이언트", "Bedrock이면 입력 창이 Bedrock의 화면으로 열립니다", player -> {
            tell(player, Bedrock.is(player) ? "<aqua>Bedrock Edition " + Bedrock.device(player) : "<aqua>Java Edition");
            SnowForm.of(plugin, "<gold>입력 창").body("같은 코드가 클라이언트에 맞게 보입니다").text("name", "이름", "", 20).number("count", "수", 1, 10, 1, 3).toggle("open", "공개", true).open(player)
                    .thenAccept(result -> tell(player, result.map(form -> "<green>" + SnowText.escape(form.text("name")) + ", " + (int) form.number("count") + ", " + form.enabled("open")).orElse("<gray>닫았습니다")));
        });
    }
}
