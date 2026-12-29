package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandContext;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.content.CustomMob;
import io.github.lumpq.snowlib.content.Npc;
import io.github.lumpq.snowlib.content.Region;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.content.ContentImpl;
import io.github.lumpq.snowlib.core.ledger.LedgerImpl;
import io.github.lumpq.snowlib.core.pack.SnowPackImpl;
import io.github.lumpq.snowlib.cutscene.Cutscene;
import io.github.lumpq.snowlib.display.Hologram;
import io.github.lumpq.snowlib.display.Hud;
import io.github.lumpq.snowlib.ledger.Ledger;
import io.github.lumpq.snowlib.ledger.LedgerEntry;
import io.github.lumpq.snowlib.ledger.LedgerQuery;
import io.github.lumpq.snowlib.ledger.LedgerTotal;
import io.github.lumpq.snowlib.network.Network;
import io.github.lumpq.snowlib.network.NetworkPlayer;
import io.github.lumpq.snowlib.network.NetworkServer;
import io.github.lumpq.snowlib.pack.CustomBlock;
import io.github.lumpq.snowlib.pack.MobTexture;
import io.github.lumpq.snowlib.pack.PackResult;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.perf.PerfReport;
import io.github.lumpq.snowlib.registry.CustomRegistry;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.system.Ability;
import io.github.lumpq.snowlib.system.Currency;
import io.github.lumpq.snowlib.system.CustomEnchant;
import io.github.lumpq.snowlib.system.Pet;
import io.github.lumpq.snowlib.system.Gauge;
import io.github.lumpq.snowlib.system.Objective;
import io.github.lumpq.snowlib.system.Profile;
import io.github.lumpq.snowlib.system.Stat;
import io.github.lumpq.snowlib.system.Status;
import io.github.lumpq.snowlib.system.Track;
import io.github.lumpq.snowlib.text.Numbers;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.world.Blueprint;
import io.github.lumpq.snowlib.world.Box;
import io.github.lumpq.snowlib.world.RoomLayout;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.logging.Level;

@SuppressWarnings("unused")
final class AdminCommand {
    private AdminCommand() {}

    static void register(Plugin plugin, UpdateChecker updates) {
        var pluginName = Arguments.string("플러그인")
                .suggests(ctx -> SnowRegistry.configs().values().stream()
                        .map(config -> config.plugin().getName()).distinct().toList())
                .optional();
        var guiKey = Arguments.string("gui")
                .suggests(ctx -> new ArrayList<>(SnowRegistry.guis().keys()));
        var viewer = Arguments.player("대상").optional();
        var content = Arguments.string("아이템").suggests(ctx -> Snow.get().content().ids());
        var amount = Arguments.integer("개수", 1, 2304).optional(sender -> 1);
        var structure = Arguments.string("이름");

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
                .sub("lang", sub -> sub
                        .description("읽은 번역과 빠진 글 보기")
                        .executes(ctx -> {
                            var bundles = SnowImpl.get().languages().bundles();
                            if (ctx.player() != null) ctx.reply("&b내 언어 &f" + SnowLang.localeOf(ctx.player()));
                            for (var bundle : bundles) {
                                for (String locale : bundle.locales()) {
                                    List<String> missing = bundle.missing(locale);
                                    ctx.reply("&f" + bundle.plugin().getName() + " " + locale + (locale.equals(bundle.main()) ? " &7(기본)" : "")
                                            + (missing.isEmpty() ? " &a모두 번역됨" : " &e빠진 글 " + missing.size() + "개: &7" + String.join(", ", missing.stream().limit(8).toList())));
                                }
                            }
                            if (bundles.stream().allMatch(bundle -> bundle.locales().isEmpty())) ctx.reply("&7번역이 없습니다. plugins/SnowLibrary/lang/ko_kr.yml을 만드세요.");
                        }))
                .sub("save", sub -> sub
                        .description("저장 설정된 registry를 파일에 저장")
                        .executes(ctx -> {
                            Snow.get().customRegistries().forEach(CustomRegistry::saveAll);
                            ctx.reply("&a저장했습니다.");
                        }))
                .sub("debug", sub -> sub
                        .description("모든 기능이 이 서버에서 동작하는지 점검")
                        .executes(ctx -> Diagnostics.run(plugin, updates, results -> {
                            results.forEach(result -> ctx.reply(switch (result.status()) {
                                case OK -> "&a✔ ";
                                case SKIP -> "&7- ";
                                case FAIL -> "&c✘ ";
                            } + "&f" + result.name() + " &7" + result.detail()));
                            ctx.reply("&b" + Diagnostics.summary(results));
                            results.stream().filter(result -> result.error() != null).forEach(result ->
                                    plugin.getLogger().log(Level.WARNING, "[실패] " + result.name(), result.error()));
                        })))
                .sub("give", sub -> sub
                        .description("커스텀 아이템, 새 블록, 가구 주기")
                        .argument(content)
                        .argument(amount)
                        .argument(viewer)
                        .executes(ctx -> {
                            Player target = ctx.get(viewer) != null ? ctx.get(viewer) : ctx.player();
                            if (target == null) {
                                ctx.reply("&c대상을 지정하세요.");
                                return;
                            }
                            String id = Snow.get().pack().resolveId(ctx.get(content));
                            SnowScheduler.of(plugin).runOwned(target, () -> Snow.get().content().item(id, ctx.get(amount), target).ifPresentOrElse(item -> {
                                give(target, item);
                                Ledger.item(target, item, item.getAmount(), "command give");
                                ctx.reply("&a" + target.getName() + "에게 " + id + " " + ctx.get(amount) + "개를 주었습니다.");
                            }, () -> ctx.reply("&c없는 아이템: " + id)));
                        }))
                .sub("editor", sub -> sub
                        .description("브라우저에서 콘텐츠를 고치는 편집기 열기")
                        .executes(ctx -> {
                            try {
                                String url = SnowImpl.get().editor().open();
                                if (ctx.sender() instanceof Player player) SnowText.of("<green>편집기를 열었습니다: <click:open_url:'<url>'><underlined><url></underlined></click>").raw("url", url).send(player);
                                else ctx.reply("&a편집기를 열었습니다: &f" + url);
                                ctx.reply("&7주소를 아는 사람은 콘솔 명령도 실행시킬 수 있으니 공유하지 마세요. 30분 동안 쓰지 않으면 닫힙니다.");
                            } catch (IOException e) {
                                ctx.reply("&c편집기를 열 수 없습니다: " + e.getMessage());
                            }
                        })
                        .sub("stop", stop -> stop
                                .description("편집기 닫기")
                                .executes(ctx -> ctx.reply(SnowImpl.get().editor().stop() ? "&a편집기를 닫았습니다." : "&7열려 있지 않습니다."))))
                .sub("action", sub -> action(plugin, sub))
                .sub("inspect", sub -> sub
                        .description("플레이어의 능력치, 게이지, 트랙, 재화, 상태 보기")
                        .argument(viewer)
                        .executes(ctx -> {
                            Player target = ctx.get(viewer) != null ? ctx.get(viewer) : ctx.player();
                            if (target == null) ctx.reply("&c대상을 지정하세요.");
                            else if (!Snow.get().systems().enabled()) ctx.reply("&cconfig.yml에서 systems.enabled가 꺼져 있습니다.");
                            else SnowScheduler.of(plugin).runOwned(target, () -> inspect(target).forEach(line -> SnowText.of(line).send(ctx.sender())));
                        }))
                .sub("structure", sub -> sub
                        .description("region pos1과 pos2 사이를 인스턴스용 구조물로 저장")
                        .playerOnly()
                        .argument(structure)
                        .executes(ctx -> {
                            Location[] corner = CORNERS.getOrDefault(ctx.player().getUniqueId(), new Location[2]);
                            if (corner[0] == null || corner[1] == null || !Objects.equals(corner[0].getWorld(), corner[1].getWorld())) {
                                ctx.reply("&c같은 월드에서 /snowlib region pos1과 pos2를 먼저 실행하세요.");
                                return;
                            }
                            if (!ctx.get(structure).matches(NAME) || ctx.get(structure).contains("..")) {
                                ctx.reply("&c이름에는 영문, 숫자, _ . - / 만 쓸 수 있습니다.");
                                return;
                            }
                            try {
                                SnowImpl.get().systems().saveStructure(ctx.get(structure), corner[0], corner[1]);
                                ctx.reply("&astructures/" + ctx.get(structure) + ".nbt로 저장했습니다. 인스턴스의 structure에 이 이름을 적으세요.");
                            } catch (IOException | RuntimeException e) {
                                ctx.reply("&c저장할 수 없습니다: " + e.getMessage());
                            }
                        }))
                .sub("ledger", sub -> ledger(plugin, sub))
                .sub("network", sub -> network(plugin, sub))
                .sub("perf", sub -> perf(plugin, sub))
                .sub("blueprint", sub -> blueprint(plugin, sub))
                .sub("enchant", sub -> enchant(plugin, sub))
                .sub("pet", sub -> pet(plugin, sub))
                .sub("mob", sub -> mob(plugin, sub))
                .sub("npc", sub -> npc(plugin, sub))
                .sub("region", sub -> region(plugin, sub))
                .sub("hologram", sub -> hologram(plugin, sub))
                .sub("cutscene", sub -> cutscene(plugin, sub))
                .sub("pack", sub -> pack(plugin, sub))
                .sub("hud", sub -> hud(plugin, sub))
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

    /** yml의 액션을 그대로 실행함. 재화 주기, 기술 배우기, 목표 시작 등을 명령어 하나로 할 수 있음 */
    private static void action(Plugin plugin, Commands command) {
        var target = Arguments.player("대상");
        var line = Arguments.greedy("액션").suggests(ctx -> SnowRegistry.actions().keys().stream().sorted().toList());
        command.description("플레이어에게 액션 실행. 예: currency gold +100")
                .argument(target)
                .argument(line)
                .executes(ctx -> SnowScheduler.of(plugin).runOwned(ctx.get(target), () -> {
                    String name = ctx.get(line).split(" ", 2)[0].toLowerCase(Locale.ROOT);
                    if (!SnowRegistry.actions().contains(name)) {
                        ctx.reply("&c없는 액션: " + name);
                        return;
                    }
                    SnowRegistry.actions().run(ctx.get(line), new ActionContext(ctx.get(target), plugin, null));
                    ctx.reply("&a실행했습니다. &7잘못된 값은 콘솔에 표시됩니다.");
                }));
    }

    // ---- 성능 ----
    private static void perf(Plugin plugin, Commands command) {
        var seconds = Arguments.integer("초", 1, 600).optional(sender -> 10);
        command.description("어떤 기능이 서버의 시간을 쓰는지 재기")
                .argument(seconds)
                .executes(ctx -> {
                    ctx.reply("&b" + ctx.get(seconds) + "초 동안 잽니다...");
                    Perf.measure(Duration.ofSeconds(ctx.get(seconds))).whenComplete((report, error) -> {
                        List<PerfReport.Section> ticking = report.sections().stream().filter(section -> !section.async()).toList();
                        ctx.reply(String.format(Locale.ROOT, "&bTPS &f%.1f %s&7| &b라이브러리로 실행한 작업 &f%.2fms&7/틱 (한 틱은 50ms)", report.tps(), report.mspt() < 0 ? "" : String.format(Locale.ROOT, "&7| &bMSPT &f%.1f ", report.mspt()), report.perTick()));
                        for (PerfReport.Section section : ticking.subList(0, Math.min(12, ticking.size()))) {
                            double each = report.perTick(section);
                            ctx.reply(String.format(Locale.ROOT, "%s%.3fms &f%s &7%s &8%d번, 최대 %.2fms", each >= 2 ? "&c" : each >= 0.5 ? "&e" : "&a", each, section.kind(), section.name(), section.calls(), section.max()));
                        }
                        if (ticking.isEmpty()) ctx.reply("&7잰 작업이 없습니다.");
                        SnowScheduler.of(plugin).async().run(() -> {
                            try {
                                java.nio.file.Path file = plugin.getDataFolder().toPath().resolve("perf").resolve(java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".txt");
                                java.nio.file.Files.createDirectories(file.getParent());
                                java.nio.file.Files.writeString(file, table(report));
                                ctx.reply("&7전체 결과: plugins/SnowLibrary/perf/" + file.getFileName());
                            } catch (IOException e) {
                                ctx.reply("&c결과를 저장하지 못했습니다: " + e.getMessage());
                            }
                        });
                    });
                });
    }

    private static String table(PerfReport report) {
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT, "Minecraft %s %s, %.1f초, TPS %.2f, MSPT %.2f, 접속자 %d%n%n%-10s %-7s %12s %12s %10s %10s  %s%n", Snow.get().version(), Snow.get().platform(), report.length().toMillis() / 1000.0, report.tps(),
                report.mspt(), Bukkit.getOnlinePlayers().size(), "kind", "thread", "self ms/tick", "total ms", "calls", "max ms", "name"));
        for (PerfReport.Section section : report.sections()) text.append(String.format(Locale.ROOT, "%-10s %-7s %12.4f %12.2f %10d %10.2f  %s%n", section.kind(), section.async() ? "async" : "tick", report.perTick(section), section.total(), section.calls(), section.max(), section.name()));
        return text.toString();
    }

    // ---- 거래 기록 ----
    private static final int PAGE = 10;

    /** 되돌리기 전에 한 번 더 확인할 조건 */
    private record Rollback(String line, LedgerQuery query, long until) {}

    private static final Map<String, Rollback> ROLLBACKS = new ConcurrentHashMap<>();

    private static void ledger(Plugin plugin, Commands command) {
        var name = Arguments.string("플레이어").suggests(ctx -> Network.players().stream().map(NetworkPlayer::name).sorted().toList());
        var time = Arguments.duration("기간").optional(sender -> Duration.ofDays(1));
        var need = Arguments.duration("기간");
        var page = Arguments.integer("쪽", 1, 100_000).optional(sender -> 1);
        var word = Arguments.string("찾을 글").optional(sender -> "*");
        var id = Arguments.custom("번호", (sender, text) -> {
            try {
                return Long.parseLong(text.startsWith("#") ? text.substring(1) : text);
            } catch (NumberFormatException e) {
                throw new CommandException("기록의 번호를 적으세요: " + text);
            }
        });
        var key = Arguments.string("재화나 아이템").suggests(ctx -> Currency.all().stream().map(Currency::id).toList());
        command.description("재화와 아이템이 오간 기록을 보고 되돌리기")
                .sub("log", sub -> sub
                        .description("플레이어의 기록 보기. 찾을 글은 재화, 아이템, 이유의 일부. 모두 보려면 *")
                        .argument(name).argument(time).argument(word).argument(page)
                        .executes(ctx -> player(ctx, ctx.get(name), player -> {
                            LedgerQuery query = filter(Ledger.find().player(player).last(ctx.get(time)).withUndone(), ctx.get(word)).limit(PAGE).skip((ctx.get(page) - 1) * PAGE);
                            show(ctx, query.list().thenCombine(query.total(), (entries, total) -> {
                                List<String> lines = new ArrayList<>(List.of("<aqua><bold>" + ctx.get(name) + "</bold> <gray>최근 " + Numbers.time(ctx.get(time)) + ", 기록 " + total.count() + "개 (" + ctx.get(page) + "/" + Math.max(1, Math.ceilDiv(total.count(), PAGE)) + "쪽)"));
                                entries.forEach(entry -> lines.add(line(entry)));
                                if (total.count() > (long) ctx.get(page) * PAGE) lines.add("<click:run_command:'/snowlib ledger log " + ctx.get(name) + " " + ctx.get(time).toSeconds() + "s " + ctx.get(word) + " " + (ctx.get(page) + 1) + "'><yellow>[다음 쪽]</click>");
                                return lines;
                            }));
                        })))
                .sub("undo", sub -> sub
                        .description("기록 하나와 함께 일어난 일을 되돌리기")
                        .argument(id)
                        .executes(ctx -> show(ctx, Ledger.find().id(ctx.get(id)).withUndone().list().thenCompose(found -> {
                            if (found.isEmpty()) return CompletableFuture.completedFuture(List.of("<red>없는 번호입니다: " + ctx.get(id)));
                            String group = found.getFirst().group();
                            plugin.getLogger().info(ctx.sender().getName() + "이(가) 거래 기록 #" + ctx.get(id) + "을(를) 되돌립니다.");
                            return (group == null ? Ledger.undo(ctx.get(id)) : Ledger.undoGroup(group)).thenApply(result -> List.of("<green>" + LedgerImpl.describe(result)));
                        }))))
                .sub("rollback", sub -> sub
                        .description("플레이어의 기간 안의 기록을 모두 되돌리기. 같은 명령을 한 번 더 치면 실행")
                        .argument(name).argument(need).argument(word)
                        .executes(ctx -> player(ctx, ctx.get(name), player -> {
                            String line = player + " " + ctx.get(need) + " " + ctx.get(word);
                            Rollback ready = ROLLBACKS.remove(ctx.sender().getName());
                            if (ready != null && ready.line().equals(line) && System.currentTimeMillis() < ready.until()) {
                                plugin.getLogger().info(ctx.sender().getName() + "이(가) " + ctx.get(name) + "의 최근 " + ctx.get(need) + " 기록을 되돌립니다.");
                                show(ctx, ready.query().undo().thenApply(result -> List.of("<green>" + LedgerImpl.describe(result))));
                                return;
                            }
                            long now = System.currentTimeMillis(); // 확인하는 동안 새로 생긴 기록은 되돌리지 않음
                            LedgerQuery query = filter(Ledger.find().player(player).between(now - ctx.get(need).toMillis(), now), ctx.get(word)).limit(5000);
                            show(ctx, query.total().thenApply(total -> {
                                if (total.count() == 0) return List.of("<gray>되돌릴 기록이 없습니다.");
                                ROLLBACKS.put(ctx.sender().getName(), new Rollback(line, query, now + 30_000));
                                return List.of("<yellow>기록 " + total.count() + "개를 되돌립니다. 30초 안에 같은 명령을 한 번 더 실행하세요.");
                            }));
                        })))
                .sub("top", sub -> sub
                        .description("기간 동안 재화나 아이템을 가장 많이 얻은 사람")
                        .argument(key).argument(time)
                        .executes(ctx -> show(ctx, Ledger.find().key(ctx.get(key)).last(ctx.get(time)).gains().top(10).thenApply(all -> {
                            List<String> lines = new ArrayList<>(List.of("<aqua>최근 " + Numbers.time(ctx.get(time)) + " 동안 " + ctx.get(key) + "을(를) 얻은 순서"));
                            for (LedgerTotal total : all) lines.add("<gray>" + lines.size() + ". <white>" + (total.name().isEmpty() ? total.player() : total.name()) + " <green>+" + Numbers.commas(total.amount()) + " <dark_gray>(" + total.count() + "번)");
                            return lines;
                        }))));
    }

    private static LedgerQuery filter(LedgerQuery query, String word) { return word.equals("*") ? query : query.about(word); }

    /** 기록에 남은 이름까지 찾음 */
    private static void player(CommandContext ctx, String name, java.util.function.Consumer<UUID> action) {
        SnowImpl.get().ledger().find(name).whenComplete((found, error) -> {
            if (error != null) ctx.reply("&c" + reason(error));
            else if (found == null) ctx.reply("&c기록에 없는 플레이어: " + name);
            else action.accept(found);
        });
    }

    private static String reason(Throwable error) { return error instanceof java.util.concurrent.CompletionException && error.getCause() != null ? error.getCause().getMessage() : error.getMessage(); }

    private static void show(CommandContext ctx, CompletableFuture<List<String>> lines) {
        lines.whenComplete((all, error) -> {
            if (error != null) ctx.reply("&c" + reason(error));
            else all.forEach(line -> SnowText.of(line).send(ctx.sender()));
        });
    }

    private static String line(LedgerEntry entry) {
        String amount = (entry.amount() > 0 ? "<green>+" : "<red>") + Numbers.commas(entry.amount());
        String text = "<dark_gray>#" + entry.id() + " " + Numbers.time(entry.age()) + " 전 </dark_gray>" + amount + " <white>" + SnowText.escape(entry.key().substring(entry.key().indexOf(':') + 1)) + "</white> <gray>"
                + SnowText.escape(entry.reason()) + (entry.other() == null ? "" : " ↔ " + SnowText.escape(Objects.requireNonNullElse(Bukkit.getOfflinePlayer(entry.other()).getName(), entry.other().toString())));
        if (entry.undone()) return "<strikethrough>" + text + "</strikethrough> <yellow>되돌림";
        return "<hover:show_text:'<yellow>클릭해서 되돌리기<br><gray>서버 " + entry.server() + (Double.isNaN(entry.balance()) ? "" : "<br>잔액 " + Numbers.commas(entry.balance())) + "'><click:suggest_command:'/snowlib ledger undo " + entry.id() + "'>" + text + "</click></hover>";
    }

    // ---- 네트워크 ----
    private static void network(Plugin plugin, Commands command) {
        var server = Arguments.string("서버").suggests(ctx -> Network.servers().stream().map(NetworkServer::name).toList());
        var name = Arguments.string("플레이어").suggests(ctx -> Network.players().stream().map(NetworkPlayer::name).sorted().toList());
        var viewer = Arguments.player("대상").optional();
        command.description("연결된 서버 보기")
                .executes(ctx -> {
                    if (!Network.enabled()) {
                        ctx.reply("&7config.yml의 network.enabled가 꺼져 있습니다.");
                        return;
                    }
                    ctx.reply(Network.connected() ? "&a연결됨 &7(서버 " + Network.servers().size() + "개, 접속자 " + Network.online() + "명)" : "&cRedis에 연결되어 있지 않습니다.");
                    for (NetworkServer each : Network.servers()) {
                        ctx.reply("&f" + each.name() + " &7" + each.group() + " &b" + each.players() + "/" + each.maxPlayers() + " &7TPS " + each.tps() + (each.open() ? "" : " &e닫힘")
                                + (each.name().equals(Network.server().name()) ? " &a(이 서버)" : "") + (each.properties().isEmpty() ? "" : " &8" + each.properties()));
                    }
                })
                .sub("find", sub -> sub.description("플레이어가 있는 서버 찾기").argument(name).executes(ctx -> ctx.reply(Network.player(ctx.get(name)).map(found -> "&a" + found.name() + " &7→ &f" + found.server()).orElse("&c접속해 있지 않습니다."))))
                .sub("send", sub -> sub.description("플레이어를 다른 서버로 보내기").argument(server).argument(viewer).executes(ctx -> {
                    Player target = ctx.get(viewer) != null ? ctx.get(viewer) : ctx.player();
                    if (target == null) ctx.reply("&c대상을 지정하세요.");
                    else Network.send(target, ctx.get(server)).whenComplete((moved, error) -> {
                        if (error != null || !moved) ctx.reply("&c" + target.getName() + "을(를) 보내지 못했습니다." + (error == null ? " 프록시에 등록한 서버 이름인지 확인하세요." : " " + reason(error)));
                    });
                }));
    }

    private static List<String> inspect(Player player) {
        List<String> lines = new ArrayList<>(List.of("<aqua><bold>" + SnowText.escape(player.getName())));
        List<String> values = new ArrayList<>();
        for (Stat stat : Stat.all()) values.add(stat.displayName() + " <white>" + stat.format(stat.value(player)) + "</white>");
        section(lines, "능력치", values);
        for (Gauge gauge : Gauge.all()) values.add(gauge.displayName() + " <white>" + Math.round(gauge.value(player)) + "/" + Math.round(gauge.max(player)) + "</white>");
        section(lines, "게이지", values);
        for (Track track : Track.all()) values.add(track.displayName() + " <white>" + track.level(player) + "레벨 (" + Math.round(track.xp(player)) + "/" + Math.round(track.required(player)) + ")</white>");
        section(lines, "트랙", values);
        for (Currency currency : Currency.all()) values.add(currency.displayName() + " <white>" + currency.format(currency.balance(player)) + "</white>");
        section(lines, "재화", values);
        for (Ability ability : Ability.all()) if (ability.level(player) > 0) values.add(ability.displayName() + " <white>" + ability.level(player) + "</white>");
        section(lines, "기술", values);
        for (Status status : Status.of(player)) values.add(status.displayName() + " <white>x" + status.stacks(player) + "</white>");
        section(lines, "상태", values);
        for (Profile profile : Profile.all()) if (profile.selected(player)) values.add(profile.slot() + ": " + profile.displayName());
        section(lines, "프로필", values);
        for (Objective objective : Objective.all()) if (objective.state(player) == Objective.State.ACTIVE || objective.state(player) == Objective.State.READY) values.add(objective.displayName());
        section(lines, "진행 중인 목표", values);
        return lines;
    }

    private static void section(List<String> lines, String title, List<String> values) {
        if (!values.isEmpty()) lines.add("<gray>" + title + ": <gray>" + String.join("<reset><gray>, ", values));
        values.clear();
    }

    private static final String NAME = "[A-Za-z0-9_./-]+";
    private static final Map<UUID, Location[]> CORNERS = new ConcurrentHashMap<>(); // region pos1, pos2

    private static final Map<UUID, Supplier<CompletableFuture<Void>>> UNDO = new ConcurrentHashMap<>(); // 마지막으로 붙인 것

    private static void blueprint(Plugin plugin, Commands command) {
        var name = Arguments.string("이름").suggests(ctx -> structures(plugin));
        var layout = Arguments.string("배치").suggests(ctx -> Snow.get().content().layouts());
        var angle = Arguments.choice("회전", "0", "90", "180", "270").optional(sender -> "0");
        command.description("건물 저장, 붙이기, 방 배치 시험")
                .sub("save", sub -> sub
                        .description("region pos1과 pos2 사이를 저장. @이름을 적은 표지판은 표식이 됨")
                        .playerOnly()
                        .argument(name)
                        .executes(ctx -> {
                            Location[] corner = CORNERS.getOrDefault(ctx.player().getUniqueId(), new Location[2]);
                            if (corner[0] == null || corner[1] == null || !Objects.equals(corner[0].getWorld(), corner[1].getWorld())) {
                                ctx.reply("&c같은 월드에서 /snowlib region pos1과 pos2를 먼저 실행하세요.");
                                return;
                            }
                            try {
                                Blueprint saved = Blueprint.capture(Box.of(corner[0], corner[1]), true);
                                saved.save(ctx.get(name));
                                ctx.reply("&a" + ctx.get(name) + " 저장 완료 &7(" + saved.width() + "x" + saved.height() + "x" + saved.length() + ", 표식 " + saved.markers().stream().map(Blueprint.Marker::name).toList() + ")");
                            } catch (IOException | RuntimeException e) {
                                ctx.reply("&c저장할 수 없습니다: " + e.getMessage());
                            }
                        }))
                .sub("paste", sub -> sub
                        .description("서 있는 칸을 북서쪽 아래 모서리로 붙이기")
                        .playerOnly()
                        .argument(name)
                        .argument(angle)
                        .executes(ctx -> {
                            try {
                                Blueprint.named(ctx.get(name)).paste(plugin).rotate(Integer.parseInt(ctx.get(angle))).at(ctx.player().getLocation()).whenComplete((placed, error) -> {
                                    if (error == null) UNDO.put(ctx.player().getUniqueId(), placed::undo);
                                    ctx.reply(error == null ? "&a붙였습니다. &7/snowlib blueprint undo로 되돌릴 수 있습니다." : "&c붙일 수 없습니다: " + error.getMessage());
                                });
                            } catch (RuntimeException e) {
                                ctx.reply("&c" + e.getMessage());
                            }
                        }))
                .sub("layout", sub -> sub
                        .description("content/layouts의 방 배치를 서 있는 곳에 만들기")
                        .playerOnly()
                        .argument(layout)
                        .executes(ctx -> {
                            try {
                                RoomLayout.fromId(ctx.get(layout)).build(ctx.player().getLocation()).whenComplete((built, error) -> {
                                    if (error == null) UNDO.put(ctx.player().getUniqueId(), built::undo);
                                    ctx.reply(error == null ? "&a방 " + built.rooms().size() + "개를 이었습니다. &7/snowlib blueprint undo로 되돌릴 수 있습니다." : "&c만들 수 없습니다: " + error.getMessage());
                                });
                            } catch (RuntimeException e) {
                                ctx.reply("&c" + e.getMessage());
                            }
                        }))
                .sub("undo", sub -> sub
                        .description("마지막으로 붙인 것 되돌리기")
                        .playerOnly()
                        .executes(ctx -> {
                            Supplier<CompletableFuture<Void>> undo = UNDO.remove(ctx.player().getUniqueId());
                            if (undo == null) ctx.reply("&7되돌릴 것이 없습니다.");
                            else undo.get().whenComplete((done, error) -> ctx.reply(error == null ? "&a되돌렸습니다." : "&c되돌리지 못했습니다: " + error.getMessage()));
                        }))
                .sub("list", sub -> sub
                        .description("저장한 건물 보기")
                        .executes(ctx -> {
                            List<String> all = structures(plugin);
                            ctx.reply(all.isEmpty() ? "&7저장한 건물이 없습니다." : "&b건물 &f" + String.join("&7, &f", all));
                        }));
    }

    private static List<String> structures(Plugin plugin) {
        Path root = plugin.getDataFolder().toPath().resolve("structures");
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(file -> file.toString().endsWith(".nbt")).map(file -> root.relativize(file).toString().replace('\\', '/').replaceFirst("\\.nbt$", "")).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static void enchant(Plugin plugin, Commands command) {
        var enchant = Arguments.entry("인챈트", CustomEnchant.class);
        var level = Arguments.integer("레벨", 0, 255).optional(sender -> 1);
        command.description("커스텀 인챈트")
                .sub("item", sub -> sub
                        .description("손에 든 아이템에 붙이기. 0이면 지우기")
                        .playerOnly()
                        .argument(enchant)
                        .argument(level)
                        .executes(ctx -> {
                            ItemStack item = ctx.player().getInventory().getItemInMainHand();
                            if (item.getType().isAir()) ctx.reply("&c아이템을 손에 드세요.");
                            else {
                                ctx.player().getInventory().setItemInMainHand(ctx.get(enchant).apply(item, ctx.get(level)));
                                ctx.reply(ctx.get(level) == 0 ? "&a지웠습니다." : ctx.get(enchant).fits(item) ? "&a붙였습니다." : "&e붙였지만 원래는 이 아이템에 붙일 수 없는 인챈트입니다.");
                            }
                        }))
                .sub("book", sub -> sub
                        .description("인챈트 책 받기")
                        .playerOnly()
                        .argument(enchant)
                        .argument(level)
                        .executes(ctx -> give(ctx.player(), ctx.get(enchant).book(Math.max(1, ctx.get(level))))));
    }

    private static void pet(Plugin plugin, Commands command) {
        var pet = Arguments.entry("펫", Pet.class);
        var target = Arguments.player("대상").optional();
        command.description("펫 주기와 뺏기");
        for (boolean give : new boolean[] {true, false}) {
            command.sub(give ? "give" : "take", sub -> sub
                    .description(give ? "플레이어에게 펫 주기" : "플레이어의 펫 뺏기")
                    .argument(pet)
                    .argument(target)
                    .executes(ctx -> {
                        Player who = ctx.get(target) != null ? ctx.get(target) : ctx.player();
                        if (who == null) {
                            ctx.reply("&c대상을 지정하세요.");
                            return;
                        }
                        SnowScheduler.of(plugin).runOwned(who, () -> {
                            boolean done = give ? ctx.get(pet).give(who) : ctx.get(pet).has(who);
                            if (!give) ctx.get(pet).take(who);
                            ctx.reply(done ? "&a" + who.getName() + ": " + ctx.get(pet).id() + (give ? " 주기 완료" : " 뺏기 완료") : give ? "&7이미 가지고 있습니다." : "&7가지고 있지 않습니다.");
                        });
                    }));
        }
        command.sub("menu", sub -> sub
                .description("펫 창 열기")
                .playerOnly()
                .executes(ctx -> Pet.openMenu(ctx.player())));
    }

    private static void mob(Plugin plugin, Commands command) {
        var id = Arguments.string("몹").suggests(ctx -> CustomMob.all().stream().map(CustomMob::id).toList());
        var amount = Arguments.integer("개수", 1, 50).optional(sender -> 1);
        var level = Arguments.integer("레벨", 0, 100000).optional(sender -> 0);
        command.description("커스텀 몹 소환")
                .sub("spawn", sub -> sub
                        .description("서 있는 곳에 소환")
                        .playerOnly()
                        .argument(id)
                        .argument(amount)
                        .argument(level)
                        .executes(ctx -> {
                            CustomMob mob = CustomMob.fromId(ctx.get(id));
                            if (!known(ctx, CustomMob.all().contains(mob), ctx.get(id))) return;
                            for (int i = 0; i < ctx.get(amount); i++) mob.spawn(ctx.player().getLocation(), ctx.get(level));
                            ctx.reply("&a" + mob.id() + " " + ctx.get(amount) + "마리를 소환했습니다.");
                        }))
                .sub("remove", sub -> sub
                        .description("주변 64블록의 커스텀 몹 지우기")
                        .playerOnly()
                        .executes(ctx -> {
                            int count = 0;
                            for (Entity entity : ctx.player().getNearbyEntities(64, 64, 64)) {
                                if (CustomMob.of(entity) == null) continue;
                                MobTexture.clear(entity);
                                entity.remove();
                                count++;
                            }
                            ctx.reply("&a" + count + "마리를 지웠습니다.");
                        }));
    }

    private static void npc(Plugin plugin, Commands command) {
        var name = Arguments.string("이름").suggests(ctx -> ownNames(Npc.all().stream().map(Npc::id).toList()));
        var type = Arguments.string("종류").suggests(ctx -> List.of("player", "villager", "wandering_trader", "iron_golem", "zombie")).optional(sender -> "villager");
        command.description("NPC 관리")
                .sub("create", sub -> sub
                        .description("서 있는 곳에 만들기. 대화와 모습은 yml이나 편집기에서 정함")
                        .playerOnly()
                        .argument(name)
                        .argument(type)
                        .executes(ctx -> edit(ctx, plugin, ContentImpl.Kind.NPCS, ctx.get(name), "저장", section -> {
                            stand(section, ctx.player());
                            section.set("type", ctx.get(type));
                            if (!section.contains("name")) section.set("name", "<yellow>" + ctx.get(name));
                            return true;
                        })))
                .sub("move", sub -> sub
                        .description("지금 서 있는 곳으로 옮기기")
                        .playerOnly()
                        .argument(name)
                        .executes(ctx -> {
                            if (known(ctx, Npc.all().contains(Npc.fromId(ctx.get(name))), ctx.get(name))) edit(ctx, plugin, ContentImpl.Kind.NPCS, ctx.get(name), "이동", section -> {
                                stand(section, ctx.player());
                                return true;
                            });
                        }))
                .sub("delete", sub -> sub
                        .description("NPC 지우기")
                        .argument(name)
                        .executes(ctx -> {
                            if (known(ctx, Npc.all().contains(Npc.fromId(ctx.get(name))), ctx.get(name))) edit(ctx, plugin, ContentImpl.Kind.NPCS, ctx.get(name), "삭제", section -> false);
                        }));
    }

    private static void stand(ConfigurationSection section, Player player) {
        Location at = player.getLocation();
        section.set("location.world", Objects.requireNonNull(at.getWorld()).getName());
        section.set("location.x", round(at.getX()));
        section.set("location.y", round(at.getY()));
        section.set("location.z", round(at.getZ()));
        section.set("location.yaw", Math.round(at.getYaw()));
    }

    private static void region(Plugin plugin, Commands command) {
        var name = Arguments.string("이름").suggests(ctx -> ownNames(Region.all().stream().map(Region::id).toList()));
        for (int i = 0; i < 2; i++) {
            int index = i;
            command.sub("pos" + (i + 1), sub -> sub
                    .description((index + 1) + "번째 모서리를 서 있는 칸으로 정하기")
                    .playerOnly()
                    .executes(ctx -> {
                        Location at = ctx.player().getLocation();
                        CORNERS.computeIfAbsent(ctx.player().getUniqueId(), key -> new Location[2])[index] = at;
                        ctx.reply("&a" + (index + 1) + "번째 모서리: " + at.getBlockX() + ", " + at.getBlockY() + ", " + at.getBlockZ());
                    }));
        }
        command.description("구역 관리")
                .sub("create", sub -> sub
                        .description("두 모서리 사이를 구역으로 저장")
                        .playerOnly()
                        .argument(name)
                        .executes(ctx -> {
                            Location[] corner = CORNERS.getOrDefault(ctx.player().getUniqueId(), new Location[2]);
                            if (corner[0] == null || corner[1] == null || !Objects.equals(corner[0].getWorld(), corner[1].getWorld())) {
                                ctx.reply("&c같은 월드에서 /snowlib region pos1과 pos2를 먼저 실행하세요.");
                                return;
                            }
                            edit(ctx, plugin, ContentImpl.Kind.REGIONS, ctx.get(name), "저장", section -> {
                                section.set("world", Objects.requireNonNull(corner[0].getWorld()).getName());
                                section.set("from", List.of(corner[0].getBlockX(), corner[0].getBlockY(), corner[0].getBlockZ()));
                                section.set("to", List.of(corner[1].getBlockX(), corner[1].getBlockY(), corner[1].getBlockZ()));
                                if (!section.contains("enter")) section.set("enter", List.of("actionbar <yellow>" + ctx.get(name)));
                                return true;
                            });
                        }))
                .sub("delete", sub -> sub
                        .description("구역 지우기")
                        .argument(name)
                        .executes(ctx -> {
                            if (known(ctx, Region.all().contains(Region.fromId(ctx.get(name))), ctx.get(name))) edit(ctx, plugin, ContentImpl.Kind.REGIONS, ctx.get(name), "삭제", section -> false);
                        }));
    }

    private static void hologram(Plugin plugin, Commands command) {
        var name = Arguments.string("이름").suggests(ctx -> ownNames(Hologram.all().stream().map(Hologram::id).toList()));
        var text = Arguments.greedy("글");
        command.description("홀로그램 관리")
                .sub("create", sub -> sub
                        .description("바라보는 곳 앞에 만들거나 글을 바꿈. 줄바꿈은 |")
                        .playerOnly()
                        .argument(name)
                        .argument(text)
                        .executes(ctx -> edit(ctx, plugin, ContentImpl.Kind.HOLOGRAMS, ctx.get(name), "저장", section -> {
                            if (!section.contains("location")) place(section, ctx.player());
                            section.set("lines", List.of(ctx.get(text).split("\\|")));
                            if (ctx.get(text).contains("<") && !section.contains("per-player")) section.set("per-player", true);
                            return true;
                        })))
                .sub("move", sub -> sub
                        .description("지금 서 있는 곳으로 옮기기")
                        .playerOnly()
                        .argument(name)
                        .executes(ctx -> {
                            if (known(ctx, Hologram.all().contains(Hologram.fromId(ctx.get(name))), ctx.get(name))) {
                                edit(ctx, plugin, ContentImpl.Kind.HOLOGRAMS, ctx.get(name), "이동", section -> {
                                    place(section, ctx.player());
                                    return true;
                                });
                            }
                        }))
                .sub("delete", sub -> sub
                        .description("홀로그램 지우기")
                        .argument(name)
                        .executes(ctx -> {
                            if (known(ctx, Hologram.all().contains(Hologram.fromId(ctx.get(name))), ctx.get(name))) {
                                edit(ctx, plugin, ContentImpl.Kind.HOLOGRAMS, ctx.get(name), "삭제", section -> false);
                            }
                        }));
    }

    private static void place(ConfigurationSection section, Player player) {
        Location at = player.getLocation();
        section.set("location.world", Objects.requireNonNull(at.getWorld()).getName());
        section.set("location.x", round(at.getX()));
        section.set("location.y", round(at.getY() + 1.5));
        section.set("location.z", round(at.getZ()));
        section.set("location.yaw", Math.round(Location.normalizeYaw(at.getYaw() + 180)));
    }

    private static void cutscene(Plugin plugin, Commands command) {
        var id = Arguments.string("장면").suggests(ctx -> Cutscene.all().stream().map(Cutscene::id).toList());
        var name = Arguments.string("이름").suggests(ctx -> ownNames(Cutscene.all().stream().map(Cutscene::id).toList()));
        var seconds = Arguments.decimal("초", 0.05, 600).optional(sender -> 2.0);
        var viewer = Arguments.player("대상").optional();
        command.description("장면 만들기와 재생")
                .sub("play", sub -> sub
                        .description("장면 재생")
                        .argument(id)
                        .argument(viewer)
                        .executes(ctx -> {
                            Player target = ctx.get(viewer) != null ? ctx.get(viewer) : ctx.player();
                            if (target == null) ctx.reply("&c대상을 지정하세요.");
                            else Cutscene.fromId(ctx.get(id)).play(target).exceptionally(error -> {
                                ctx.reply("&c" + error.getMessage());
                                return false;
                            });
                        }))
                .sub("stop", sub -> sub
                        .description("재생 중인 장면 멈추기")
                        .argument(viewer)
                        .executes(ctx -> {
                            Player target = ctx.get(viewer) != null ? ctx.get(viewer) : ctx.player();
                            ctx.reply(target != null && Cutscene.stop(target) ? "&a멈췄습니다." : "&7재생 중인 장면이 없습니다.");
                        }))
                .sub("point", sub -> sub
                        .description("지금 보는 위치를 장면 끝에 추가. 초는 앞 위치에서 여기까지 걸리는 시간")
                        .playerOnly()
                        .argument(name)
                        .argument(seconds)
                        .executes(ctx -> {
                            Location eye = ctx.player().getEyeLocation();
                            String world = Objects.requireNonNull(eye.getWorld()).getName();
                            int[] count = {0};
                            edit(ctx, plugin, ContentImpl.Kind.CUTSCENES, ctx.get(name), "저장", section -> {
                                if (!section.getString("world", world).equals(world)) throw new IllegalArgumentException("이 장면은 " + section.getString("world") + " 월드에 있습니다.");
                                section.set("world", world);
                                List<Map<?, ?>> points = new ArrayList<>(section.getMapList("points"));
                                double last = 0;
                                for (Map<?, ?> point : points) {
                                    if (!(point.get("at") instanceof Number at)) throw new IllegalArgumentException("at을 숫자(초)로 적은 장면에만 추가할 수 있습니다.");
                                    last = Math.max(last, at.doubleValue());
                                }
                                Map<String, Object> next = new LinkedHashMap<>();
                                next.put("at", points.isEmpty() ? 0 : round(last + ctx.get(seconds)));
                                next.put("pos", List.of(round(eye.getX()), round(eye.getY()), round(eye.getZ())));
                                next.put("yaw", round(eye.getYaw()));
                                next.put("pitch", round(eye.getPitch()));
                                points.add(next);
                                section.set("points", points);
                                count[0] = points.size();
                                return true;
                            });
                            ctx.reply("&7위치 " + count[0] + "개. /snowlib cutscene play " + ctx.get(name) + "로 확인하세요.");
                        }));
    }

    private static double round(double value) { return Math.round(value * 100) / 100.0; }

    /** SnowLibrary 폴더에서 만든 것만 명령어로 고칠 수 있음 */
    private static List<String> ownNames(List<String> ids) {
        String prefix = Snow.get().pack().resolveId("x").replaceFirst("x$", "");
        return ids.stream().filter(id -> id.startsWith(prefix)).map(id -> id.substring(prefix.length())).toList();
    }

    private static boolean known(CommandContext ctx, boolean exists, String name) {
        if (!exists) ctx.reply("&c없는 이름: " + name);
        return exists;
    }

    private static void edit(CommandContext ctx, Plugin plugin, ContentImpl.Kind kind, String name, String verb, Predicate<ConfigurationSection> change) {
        if (!name.matches(NAME)) {
            ctx.reply("&c이름에는 영문, 숫자, _ . - / 만 쓸 수 있습니다.");
            return;
        }
        try {
            List<String> problems = SnowImpl.get().content().edit(kind, name, change);
            ctx.reply("&a" + name + " " + verb + " 완료");
            problems.stream().filter(problem -> problem.contains("'" + name + "'")).forEach(problem -> ctx.reply("&e" + problem));
        } catch (IOException | IllegalArgumentException e) {
            ctx.reply("&c" + e.getMessage());
        }
    }

    /** 한 칸에 들어가는 만큼씩 나눠 주고 남으면 바닥에 떨어뜨림 */
    static void give(Player player, ItemStack item) {
        for (int left = item.getAmount(); left > 0; left -= item.getMaxStackSize()) {
            ItemStack part = item.clone();
            part.setAmount(Math.min(left, item.getMaxStackSize()));
            player.getInventory().addItem(part).values().forEach(rest -> player.getWorld().dropItemNaturally(player.getLocation(), rest));
        }
    }

    private static void hud(Plugin plugin, Commands command) {
        var name = Arguments.string("이름");
        var id = Arguments.string("HUD").suggests(ctx -> Hud.all().stream().map(Hud::id).toList());
        var viewer = Arguments.player("대상").optional();
        command.description("화면 HUD 관리")
                .sub("create", sub -> sub
                        .description("체력 바와 효과 목록이 있는 HUD를 만들어 바로 적용. pack/hud에서 고칠 수 있음")
                        .async()
                        .argument(name)
                        .executes(ctx -> {
                            String value = ctx.get(name).toLowerCase(Locale.ROOT);
                            if (!value.matches("[a-z0-9_-]+(/[a-z0-9_-]+)*")) {
                                ctx.reply("&c이름에는 영문, 숫자, _, -, /만 쓸 수 있습니다.");
                                return;
                            }
                            try {
                                if (ExamplePack.createHud(plugin, value) == null) {
                                    ctx.reply("&c같은 이름의 파일이 이미 있습니다: pack/hud/" + value);
                                    return;
                                }
                            } catch (IOException e) {
                                ctx.reply("&c만들지 못했습니다: " + e.getMessage());
                                return;
                            }
                            ctx.reply("&apack/hud/" + value + ".yml 과 이미지를 만들었습니다. &7고친 뒤 /snowlib pack build를 실행하세요.");
                            Snow.get().pack().build().whenComplete((result, error) -> {
                                if (error != null) ctx.reply("&c빌드 실패: " + error.getMessage());
                                else report(ctx, result);
                            });
                        }))
                .sub("list", sub -> sub
                        .description("등록된 HUD 보기")
                        .executes(ctx -> {
                            List<Hud> all = Hud.all();
                            ctx.reply(all.isEmpty() ? "&7등록된 HUD가 없습니다. /snowlib hud create 이름 으로 만들 수 있습니다." : "&bHUD &f" + String.join("&7, &f", all.stream().map(Hud::id).toList()));
                        }));
        for (boolean show : new boolean[] {true, false}) {
            command.sub(show ? "show" : "hide", sub -> sub
                    .description(show ? "플레이어에게 표시" : "플레이어에게 표시하지 않기")
                    .argument(id)
                    .argument(viewer)
                    .executes(ctx -> {
                        Player target = ctx.get(viewer) != null ? ctx.get(viewer) : ctx.player();
                        Hud found = Hud.fromId(ctx.get(id));
                        if (target == null) {
                            ctx.reply("&c대상을 지정하세요.");
                        } else if (!Hud.all().contains(found)) {
                            ctx.reply("&c없는 HUD: " + ctx.get(id));
                        } else {
                            if (show) found.show(target);
                            else found.hide(target);
                            ctx.reply("&a" + target.getName() + ": " + found.id() + (show ? " 표시" : " 숨김"));
                            if (show && SnowImpl.get().pack().huds().containsKey(SnowImpl.get().pack().parseId(found.id())) && !SnowImpl.get().pack().applied(target)) {
                                ctx.reply("&e아직 리소스팩을 적용하지 않아 보이지 않습니다. &7/snowlib pack send");
                            }
                        }
                    }));
        }
    }

    private static void pack(Plugin plugin, Commands command) {
        var viewer = Arguments.player("대상").optional();
        var block = Arguments.string("블록").suggests(ctx -> Snow.get().pack().customBlocks().stream().map(CustomBlock::id).toList());
        var amount = Arguments.integer("개수", 1, 64).optional(sender -> 1);
        command.description("서버 리소스팩 관리")
                .sub("example", sub -> sub
                        .description("예시 팩 설치. remove로 제거")
                        .async()
                        .executes(ctx -> example(ctx, () -> ExamplePack.install(plugin), "설치"))
                        .sub("remove", remove -> remove
                                .description("고치지 않은 예시 파일 제거")
                                .async()
                                .executes(ctx -> example(ctx, () -> ExamplePack.remove(plugin), "제거"))))
                .sub("demo", sub -> sub
                        .description("예시 팩의 기능을 시험하는 메뉴 열기")
                        .playerOnly()
                        .executes(ctx -> {
                            if (!ExampleDemo.open(plugin, ctx.player())) ctx.reply("&c예시 팩이 없습니다. 먼저 /snowlib pack example을 실행하세요.");
                        }))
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

    /** 파일을 바꾼 뒤 바로 다시 빌드함 */
    private static void example(CommandContext ctx, Callable<ExamplePack.Result> action, String verb) {
        try {
            ExamplePack.Result result = action.call();
            ctx.reply("&a예시 파일 " + result.changed() + "개를 " + verb + "했습니다.");
            if (!result.kept().isEmpty()) ctx.reply("&e내용이 달라 그대로 둔 파일: " + String.join(", ", result.kept()));
        } catch (Exception e) {
            ctx.reply("&c예시 팩을 " + verb + "하지 못했습니다: " + e.getMessage());
            return;
        }
        SnowImpl.get().content().reload();
        Snow.get().pack().build().whenComplete((result, error) -> {
            if (error != null) ctx.reply("&c빌드 실패: " + error.getMessage());
            else report(ctx, result);
        });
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
