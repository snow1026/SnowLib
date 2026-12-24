package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandContext;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.pack.SnowPackImpl;
import io.github.lumpq.snowlib.pack.CustomBlock;
import io.github.lumpq.snowlib.pack.PackResult;
import io.github.lumpq.snowlib.registry.CustomRegistry;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import java.util.ArrayList;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.Plugin;

@SuppressWarnings("unused")
final class AdminCommand {
    private AdminCommand() {}

    static void register(Plugin plugin) {
        var pluginName = Arguments.string("플러그인")
                .suggests(ctx -> SnowRegistry.configs().values().stream()
                        .map(config -> config.plugin().getName()).distinct().toList())
                .optional();
        var guiKey = Arguments.string("gui")
                .suggests(ctx -> new ArrayList<>(SnowRegistry.guis().keys()));
        var viewer = Arguments.player("대상").optional();

        SnowRegistry.registerCommand(plugin, Commands.of("snowlib")
                .description("SnowLibrary 관리")
                .permission("snowlib.admin", PermissionDefault.OP)
                .sub("info", sub -> sub
                        .description("등록 현황 보기")
                        .executes(ctx -> {
                            ctx.reply("&bPlatform: &f" + Snow.get().platform() + " &7| &bMinecraft: &f" + Snow.get().version()
                                    + " &7| &b어댑터: &f" + SnowImpl.get().bridge().id());
                            ctx.reply("&b커맨드 &f" + SnowRegistry.commands().values().size()
                                    + " &7| &bconfig &f" + SnowRegistry.configs().values().size()
                                    + " &7| &bGUI &f" + SnowRegistry.guis().values().size());
                            ctx.reply("&b치환자 &f" + SnowRegistry.placeholders().values().size()
                                    + " &7| &b액션 &f" + SnowRegistry.actions().values().size()
                                    + " &7| &bcustom &f" + Snow.get().customRegistries().size());
                        }))
                .sub("reload", sub -> sub
                        .description("등록된 config 다시 불러오기")
                        .argument(pluginName)
                        .executes(ctx -> {
                            String name = ctx.get(pluginName);
                            var configs = SnowRegistry.configs().values().stream()
                                    .filter(config -> name == null || config.plugin().getName().equalsIgnoreCase(name))
                                    .toList();
                            configs.forEach(SnowConfig::reload);
                            ctx.reply("&a" + configs.size() + "개 설정을 다시 불러왔습니다.");
                        }))
                .sub("save", sub -> sub
                        .description("저장 설정된 registry를 파일에 저장")
                        .executes(ctx -> {
                            Snow.get().customRegistries().forEach(CustomRegistry::saveAll);
                            ctx.reply("&a저장했습니다.");
                        }))
                .sub("pack", AdminCommand::pack)
                .sub("gui", sub -> sub
                        .description("등록된 GUI 열기")
                        .argument(guiKey)
                        .argument(viewer)
                        .executes(ctx -> {
                            Player target = ctx.get(viewer) != null ? ctx.get(viewer) : ctx.player();
                            if (target == null) {
                                ctx.reply("&c대상을 지정하세요.");
                                return;
                            }
                            String key = ctx.get(guiKey);
                            if (!SnowRegistry.guis().contains(key)) {
                                ctx.reply("&c없는 GUI: " + key);
                                return;
                            }
                            SnowScheduler.of(plugin).entity(target).run(() -> SnowRegistry.guis().open(target, key));
                        })));
    }

    private static void pack(Commands command) {
        var viewer = Arguments.player("대상").optional();
        var block = Arguments.string("블록").suggests(ctx -> Snow.get().pack().customBlocks().stream().map(CustomBlock::id).toList());
        var amount = Arguments.integer("개수", 1, 64).optional(sender -> 1);
        command.description("서버 리소스팩 관리")
                .sub("block", sub -> sub
                        .description("새 블록 아이템 받기")
                        .playerOnly()
                        .argument(block)
                        .argument(amount)
                        .executes(ctx -> {
                            CustomBlock found = Snow.get().pack().customBlocks().stream()
                                    .filter(value -> value.id().equals(ctx.get(block)) || value.id().endsWith(":" + ctx.get(block))).findFirst().orElse(null);
                            if (found == null) {
                                ctx.reply("&c없는 블록: " + ctx.get(block));
                                return;
                            }
                            ctx.player().getInventory().addItem(found.item(ctx.get(amount)));
                            ctx.reply("&a" + found.id() + " " + ctx.get(amount) + "개를 받았습니다.");
                        }))
                .sub("build", sub -> sub
                        .description("리소스팩 다시 만들기")
                        .executes(ctx -> {
                            ctx.reply("&7리소스팩을 만드는 중입니다...");
                            Snow.get().pack().build().whenComplete((result, error) -> {
                                if (error != null) {
                                    ctx.reply("&c빌드 실패: " + error.getMessage() + " &7(기존 파일은 유지됩니다)");
                                    return;
                                }
                                report(ctx, result);
                            });
                        }))
                .sub("info", sub -> sub
                        .description("마지막 빌드 결과 보기")
                        .executes(ctx -> Snow.get().pack().last().ifPresentOrElse(
                                result -> {
                                    report(ctx, result);
                                    String problem = SnowImpl.get().pack().problem(ctx.player());
                                    ctx.reply(problem == null ? "&b배포 &f준비됨" : "&b배포 &c" + problem);
                                },
                                () -> ctx.reply("&7아직 빌드한 리소스팩이 없습니다."))))
                .sub("send", sub -> sub
                        .description("플레이어에게 리소스팩 적용 요청")
                        .argument(viewer)
                        .executes(ctx -> {
                            Player target = ctx.get(viewer) != null ? ctx.get(viewer) : ctx.player();
                            if (target == null) {
                                ctx.reply("&c대상을 지정하세요.");
                            } else if (Snow.get().pack().send(target)) {
                                ctx.reply("&a" + target.getName() + "에게 리소스팩을 보냈습니다.");
                            } else {
                                ctx.reply("&c" + SnowImpl.get().pack().problem(target));
                            }
                        }));
    }

    private static void report(CommandContext ctx, PackResult result) {
        if (result.files().isEmpty()) ctx.reply("&7팩에 넣을 파일이 없습니다. plugins/SnowLibrary/pack 폴더에 파일을 넣으세요.");
        else ctx.reply("&f" + SnowPackImpl.summary(result) + " &7| &b경고 &f" + result.warnings().size() + " &7| &b겹침 &f" + result.conflicts().size());
        result.files().forEach(file -> ctx.reply("&f" + file.version() + " &7" + file.path().getFileName()
                + " (" + (file.size() + 1023) / 1024 + "KB, SHA-1 " + file.sha1() + ")"));
        result.warnings().stream().limit(5).forEach(warning -> ctx.reply("&e- " + warning));
        result.conflicts().stream().limit(5).forEach(conflict -> ctx.reply("&6- " + conflict));
        if (result.warnings().size() > 5 || result.conflicts().size() > 5) ctx.reply("&7전체 내용은 pack/output/report.txt에 있습니다.");
    }
}
