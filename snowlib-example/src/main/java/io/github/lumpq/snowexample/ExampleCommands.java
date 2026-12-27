package io.github.lumpq.snowexample;

import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowSequence;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/** 라이브러리에는 그룹 명령어가 없으므로 GroupType과 Group으로 직접 만드는 예 */
final class ExampleCommands {
    private ExampleCommands() {}

    static void register(SnowExample plugin) {
        var amount = Arguments.decimal("금액", 1, 1_000_000);
        var receiver = Arguments.player("받는 사람");
        var warp = Arguments.string("이름").suggests(ctx -> List.copyOf(plugin.warps().all().keySet()));
        SnowRegistry.registerCommand(plugin, Commands.of("example")
                .description("SnowLibrary 시험 메뉴")
                .playerOnly()
                .executes(ctx -> ExampleMenu.open(plugin, ctx.player()))
                .sub("check", sub -> sub.description("API가 동작하는지 자동으로 점검").executes(ctx -> ExampleChecks.run(plugin, ctx.player())))
                .sub("wave", sub -> sub.description("손 흔들기 (직접 만든 활동)").executes(ctx -> {
                    Activity.report(ctx.player(), "wave", "hand", 1);
                    ctx.player().swingMainHand();
                    SnowText.of("<yellow>손을 흔들었습니다").send(ctx.player());
                }))
                .sub("leave", sub -> sub.description("인스턴스에서 나가기").executes(ctx -> {
                    Instance instance = Instance.of(ctx.player());
                    if (instance == null) SnowText.of("<red>인스턴스 안에 있지 않습니다").send(ctx.player());
                    else instance.leave(ctx.player());
                }))
                .sub("pay", sub -> sub.description("골드 보내기").argument(receiver).argument(amount).executes(ctx -> {
                    boolean sent = Currency.fromId("gold").transfer(ctx.player(), ctx.get(receiver), ctx.get(amount));
                    SnowText.of(sent ? "<green>보냈습니다" : "<red>보낼 수 없습니다").send(ctx.player());
                }))
                .sub("top", sub -> sub.description("골드 순위 보기").executes(ctx -> {
                    Leaderboard board = Leaderboard.fromId("gold");
                    board.refresh();
                    SnowText.of("<gold>골드 순위").send(ctx.player());
                    for (Leaderboard.Entry entry : board.top()) SnowText.of("<yellow>" + entry.rank() + ". <white>" + entry.name() + " " + Currency.fromId("gold").format(entry.value())).send(ctx.player());
                }))
                .sub("setwarp", sub -> sub.description("워프 저장 (DataMap)").argument(warp).executes(ctx -> {
                    Location at = ctx.player().getLocation();
                    plugin.warps().put(ctx.get(warp), new SnowExample.Warp(Objects.requireNonNull(at.getWorld()).getName(), at.getX(), at.getY(), at.getZ()));
                    SnowText.of("<green>저장했습니다").send(ctx.player());
                }))
                .sub("warp", sub -> sub.description("3초 뒤 워프로 이동 (SnowSequence)").argument(warp).executes(ctx -> plugin.warps().get(ctx.get(warp)).ifPresentOrElse(to -> {
                    Player player = ctx.player();
                    Location from = player.getLocation();
                    SnowSequence.of(plugin)
                            .stopIf(() -> !Objects.equals(from.getWorld(), player.getWorld()) || from.distanceSquared(player.getLocation()) > 1)
                            .repeat(3, Duration.ofSeconds(1), i -> SnowText.of("<yellow>" + (3 - i) + "초 뒤 이동합니다. 움직이면 취소됩니다").actionBar(player))
                            .run(() -> io.github.lumpq.snowlib.scheduler.SnowScheduler.of(plugin).teleport(player, new Location(Bukkit.getWorld(to.world()), to.x(), to.y(), to.z())))
                            .start(player);
                }, () -> SnowText.of("<red>없는 워프입니다").send(ctx.player())))));
        SnowRegistry.registerCommand(plugin, group("party", "파티"));
        SnowRegistry.registerCommand(plugin, group("guild", "길드")
                .sub("upgrade", sub -> sub.description("골드 100으로 길드 레벨 올리기 (최대 인원과 방어력 증가)").executes(ctx -> {
                    Group guild = GroupType.fromId("guild").of(ctx.player());
                    if (guild == null || !guild.leader().equals(ctx.player().getUniqueId())) SnowText.of("<red>길드 마스터만 할 수 있습니다").send(ctx.player());
                    else if (!Currency.fromId("gold").take(ctx.player(), 100, "guild upgrade")) SnowText.of("<red>골드가 부족합니다").send(ctx.player());
                    else {
                        guild.set("level", String.valueOf(Integer.parseInt(guild.get("level", "0")) + 1));
                        guild.broadcast("<gold>길드 레벨이 " + guild.get("level", "0") + "이 되었습니다. 최대 인원 " + guild.maxMembers() + "명");
                    }
                })));
    }

    private static Commands group(String id, String name) {
        var title = Arguments.string("이름").optional(sender -> sender.getName());
        var target = Arguments.player("대상");
        GroupType type = GroupType.fromId(id);
        return Commands.of(id)
                .description(name + " 관리")
                .playerOnly()
                .executes(ctx -> {
                    Group group = type.of(ctx.player());
                    if (group == null) {
                        SnowText.of("<gray>들어간 " + name + "이(가) 없습니다. /" + id + " create").send(ctx.player());
                        return;
                    }
                    SnowText.of("<yellow>" + SnowText.escape(group.name()) + " <gray>" + group.members().size() + "/" + group.maxMembers()).send(ctx.player());
                    group.members().forEach((member, role) -> SnowText.of("<gray>- <white>" + Bukkit.getOfflinePlayer(member).getName() + " <gray>" + role).send(ctx.player()));
                })
                .sub("create", sub -> sub.argument(title).executes(ctx ->
                        SnowText.of(type.create(ctx.player(), ctx.get(title)) != null ? "<green>만들었습니다" : "<red>이미 들어가 있습니다").send(ctx.player())))
                .sub("invite", sub -> sub.argument(target).executes(ctx -> {
                    Group group = type.of(ctx.player());
                    if (group == null || !group.can(ctx.player(), "invite")) SnowText.of("<red>초대할 수 없습니다").send(ctx.player());
                    else {
                        group.invite(ctx.get(target));
                        SnowText.of("<yellow>" + ctx.player().getName() + "님이 " + name + "에 초대했습니다. <green><click:run_command:'/" + id + " accept'>[받기]</click>").send(ctx.get(target));
                        SnowText.of("<green>초대했습니다").send(ctx.player());
                    }
                }))
                .sub("accept", sub -> sub.executes(ctx -> {
                    GroupAccess groups = io.github.lumpq.snowlib.Snow.get().systems().groups();
                    boolean joined = groups.invites(ctx.player()).stream().filter(group -> group.type().equals(type)).findFirst().map(group -> groups.accept(ctx.player(), group)).orElse(false);
                    SnowText.of(joined ? "<green>들어갔습니다" : "<red>받은 초대가 없거나 들어갈 수 없습니다").send(ctx.player());
                }))
                .sub("kick", sub -> sub.argument(target).executes(ctx -> {
                    Group group = type.of(ctx.player());
                    if (group != null && group.can(ctx.player(), "kick") && group.role(ctx.get(target)) != null) group.remove(ctx.get(target));
                    else SnowText.of("<red>내보낼 수 없습니다").send(ctx.player());
                }))
                .sub("leave", sub -> sub.executes(ctx -> {
                    Group group = type.of(ctx.player());
                    if (group != null) group.remove(ctx.player());
                    SnowText.of("<gray>나왔습니다").send(ctx.player());
                }));
    }
}
