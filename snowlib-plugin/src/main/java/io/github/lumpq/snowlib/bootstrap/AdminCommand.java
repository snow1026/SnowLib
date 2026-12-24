package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.core.SnowImpl;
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
}
