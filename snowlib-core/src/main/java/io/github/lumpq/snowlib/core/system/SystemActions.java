package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.logging.Level;

/** 구성 요소를 yml의 액션, 조건, 치환자에서 쓰게 함 */
final class SystemActions {
    private SystemActions() {}

    static void register(Systems systems) {
        actions(systems);
        conditions(systems);
        placeholders(systems);
    }

    private static double number(Systems systems, ActionContext context, String text) {
        return systems.formula(text).eval(context.player(), context.self() instanceof LivingEntity target ? target : null, Map.of());
    }

    private static String rest(String[] part, int from, String def) { return part.length > from ? String.join(" ", List.of(part).subList(from, part.length)) : def; }

    // ---- 액션 ----
    private static void actions(Systems systems) {
        Plugin plugin = systems.plugin();
        var actions = SnowRegistry.actions();
        // cast 기술 [레벨]
        actions.register(plugin, "cast", (ctx, args) -> {
            String[] part = args.split("\\s+");
            Ability ability = systems.entry(Ability.class, part[0]);
            LivingEntity target = ctx.self() instanceof LivingEntity living ? living : null;
            Abilities.notify(ctx.player(), ability, ability.cast(ctx.player(), target, part.length > 1 ? (int) number(systems, ctx, part[1]) : 0));
        });
        // learn 기술 [레벨], forget 기술
        actions.register(plugin, "learn", (ctx, args) -> {
            String[] part = args.split("\\s+");
            systems.entry(Ability.class, part[0]).learn(ctx.player(), part.length > 1 ? (int) number(systems, ctx, rest(part, 1, "1")) : 1);
        });
        actions.register(plugin, "forget", (ctx, args) -> systems.entry(Ability.class, args).learn(ctx.player(), 0));
        // bind 칸 기술, bar on|off|toggle
        actions.register(plugin, "bind", (ctx, args) -> {
            String[] part = args.split("\\s+");
            systems.abilityBar().bind(ctx.player(), Integer.parseInt(part[0]), part.length > 1 && !part[1].equals("none") ? systems.entry(Ability.class, part[1]) : null);
        });
        actions.register(plugin, "ability-bar", (ctx, args) -> systems.abilityBar().toggle(ctx.player(), switch (args) {
            case "on" -> true;
            case "off" -> false;
            default -> !systems.abilityBar().active(ctx.player());
        }));
        // gauge 이름 +10 | -10 | =10 (수식 가능)
        actions.register(plugin, "gauge", (ctx, args) -> {
            String[] part = args.split("\\s+");
            Gauge gauge = systems.entry(Gauge.class, part[0]);
            String amount = rest(part, 1, "0");
            if (amount.startsWith("=")) gauge.set(ctx.player(), number(systems, ctx, amount.substring(1)));
            else gauge.add(ctx.player(), number(systems, ctx, amount.startsWith("+") ? amount.substring(1) : amount));
        });
        // stat 이름 값 [초] [출처]: 값이 0이면 지움
        actions.register(plugin, "stat", (ctx, args) -> {
            String[] part = args.split("\\s+");
            Stat stat = systems.entry(Stat.class, part[0]);
            Grants.Value value = Grants.value(systems, part[1]);
            double amount = value.formula().eval(ctx.player());
            String source = part.length > 3 ? part[3] : "action";
            boolean forever = part.length < 3 || part[2].equals("forever");
            if (amount == 0) stat.remove(ctx.player(), source);
            else stat.add(ctx.player(), new StatModifier(source, value.operation(), amount, forever ? null : Duration.ofMillis((long) (Double.parseDouble(part[2]) * 1000)), forever));
        });
        // status 이름 [초] [중첩], cure 이름|태그|all
        actions.register(plugin, "status", (ctx, args) -> {
            String[] part = args.split("\\s+");
            systems.entry(Status.class, part[0]).apply(ctx.player(), ctx.self() instanceof LivingEntity source ? source : null,
                    part.length > 1 && !part[1].equals("-") ? Duration.ofMillis((long) (Double.parseDouble(part[1]) * 1000)) : null, part.length > 2 ? Integer.parseInt(part[2]) : 1);
        });
        actions.register(plugin, "cure", (ctx, args) -> systems.effects().create("cure", Systems.section(Map.of("status", args))).apply(Cast.of(ctx.player(), ctx.player(), ctx.owner(), Map.of())));
        // xp 트랙 양, track-level 트랙 레벨
        actions.register(plugin, "xp", (ctx, args) -> {
            String[] part = args.split("\\s+");
            systems.entry(Track.class, part[0]).addXp(ctx.player(), number(systems, ctx, rest(part, 1, "1")));
        });
        actions.register(plugin, "track-level", (ctx, args) -> {
            String[] part = args.split("\\s+");
            systems.entry(Track.class, part[0]).setLevel(ctx.player(), (int) number(systems, ctx, rest(part, 1, "1")));
        });
        // currency 이름 +10 | -10 | =10
        actions.register(plugin, "currency", (ctx, args) -> {
            String[] part = args.split("\\s+");
            Currency currency = systems.entry(Currency.class, part[0]);
            String amount = rest(part, 1, "0");
            double now = currency.balance(ctx.player());
            currency.set(ctx.player(), amount.startsWith("=") ? number(systems, ctx, amount.substring(1)) : Math.max(0, now + number(systems, ctx, amount.startsWith("+") ? amount.substring(1) : amount)),
                    "action");
        });
        // unlock 묶음 노드, unlocks 묶음(화면), unlock-reset 묶음
        actions.register(plugin, "unlock", (ctx, args) -> {
            String[] part = args.split("\\s+");
            systems.entry(UnlockTree.class, part[0]).unlock(ctx.player(), part[1]);
        });
        actions.register(plugin, "unlocks", (ctx, args) -> systems.entry(UnlockTree.class, args).open(ctx.player()));
        actions.register(plugin, "unlock-reset", (ctx, args) -> systems.entry(UnlockTree.class, args).reset(ctx.player()));
        // profile 이름
        actions.register(plugin, "profile", (ctx, args) -> {
            if (!systems.entry(Profile.class, args).select(ctx.player())) SnowText.of("<red>고를 수 없습니다").actionBar(ctx.player());
        });
        // objective start|complete|abandon|reset 이름, objective progress 이름 세부목표 [양]
        actions.register(plugin, "objective", (ctx, args) -> {
            String[] part = args.split("\\s+");
            Objective objective = systems.entry(Objective.class, part[1]);
            switch (part[0]) {
                case "start" -> objective.start(ctx.player());
                case "complete" -> objective.complete(ctx.player());
                case "abandon" -> objective.abandon(ctx.player());
                case "reset" -> objective.reset(ctx.player());
                case "progress" -> objective.progress(ctx.player(), part[2], part.length > 3 ? number(systems, ctx, part[3]) : 1);
                default -> throw new IllegalArgumentException("objective 액션은 start, complete, abandon, reset, progress로 시작합니다: " + args);
            }
        });
        actions.register(plugin, "objectives", (ctx, args) -> systems.openObjectives(ctx.player()));
        // activity 종류 [대상] [양]
        actions.register(plugin, "activity", (ctx, args) -> {
            String[] part = args.split("\\s+");
            systems.report(ctx.player(), part[0], part.length > 1 ? part[1] : "", part.length > 2 ? number(systems, ctx, part[2]) : 1);
        });
        actions.register(plugin, "equipment", (ctx, args) -> systems.openEquipment(ctx.player()));
        // item-upgrade, item-reroll, item-socket: 손에 든 아이템
        // item-upgrade [protect], item-upgrade menu: 강화 창
        actions.register(plugin, "item-upgrade", (ctx, args) -> {
            if (args.trim().equals("menu")) {
                ItemData.openUpgrade(ctx.player());
                return;
            }
            SnowText.of(switch (ItemData.upgrade(ctx.player(), args.trim().equals("protect"))) {
            case SUCCESS -> "<green>강화에 성공했습니다";
            case FAILED -> "<gray>강화에 실패했습니다";
            case DOWNGRADED -> "<red>강화에 실패해 단계가 내려갔습니다";
            case DESTROYED -> "<dark_red>강화에 실패해 아이템이 부서졌습니다";
            case PROTECTED -> "<aqua>강화에 실패했지만 보호되었습니다";
            case COST -> "<red>재화나 재료가 부족합니다";
            case CANCELLED -> "<red>지금은 강화할 수 없습니다";
            case MAXED -> "<gray>이미 최대 단계입니다";
            case UNSUPPORTED -> "<red>강화할 수 있는 아이템을 하나만 드세요";
            }).actionBar(ctx.player());
        });
        // pet menu, pet give|take|summon|dismiss|ride 펫, pet xp 펫 양
        actions.register(plugin, "pet", (ctx, args) -> {
            String[] part = args.trim().split("\\s+");
            if (part[0].equals("menu") || part[0].isEmpty()) {
                systems.openPets(ctx.player());
                return;
            }
            if (part.length < 2) throw new IllegalArgumentException("pet " + part[0] + " 뒤에 펫의 이름을 적으세요.");
            Pet pet = Pet.fromId(part[1]);
            if (!pet.exists()) throw new IllegalArgumentException("없는 펫: " + part[1]);
            switch (part[0]) {
                case "give" -> pet.give(ctx.player());
                case "take" -> pet.take(ctx.player());
                case "summon" -> pet.summon(ctx.player());
                case "dismiss" -> pet.dismiss(ctx.player());
                case "ride" -> pet.ride(ctx.player());
                case "xp" -> pet.addXp(ctx.player(), number(systems, ctx, part[2]));
                default -> throw new IllegalArgumentException("pet에는 menu, give, take, summon, dismiss, ride, xp만 쓸 수 있습니다: " + part[0]);
            }
        });
        // item-unsocket [번호]: 손에 든 아이템에서 보석 빼기
        actions.register(plugin, "item-unsocket", (ctx, args) -> SnowText.of(ItemData.unsocket(ctx.player(), args.isBlank() ? 0 : Integer.parseInt(args.trim()) - 1)
                ? "<aqua>보석을 뺐습니다" : "<red>그 구멍에 보석이 없습니다").actionBar(ctx.player()));
        // item-enchant 인챈트 [레벨]: 손에 든 아이템에 커스텀 인챈트. 0이면 지움
        actions.register(plugin, "item-enchant", (ctx, args) -> {
            String[] part = args.trim().split("\\s+");
            CustomEnchant enchant = CustomEnchant.fromId(part[0]);
            if (!enchant.exists()) throw new IllegalArgumentException("없는 인챈트: " + part[0]);
            var item = ctx.player().getInventory().getItemInMainHand();
            int level = part.length > 1 ? (int) number(systems, ctx, part[1]) : 1;
            if (level > 0 && !enchant.fits(item)) SnowText.of("<red>이 아이템에는 붙일 수 없습니다").actionBar(ctx.player());
            else ctx.player().getInventory().setItemInMainHand(enchant.apply(item, level));
        });
        // enchant-book 인챈트 [레벨]
        actions.register(plugin, "enchant-book", (ctx, args) -> {
            String[] part = args.trim().split("\\s+");
            CustomEnchant enchant = CustomEnchant.fromId(part[0]);
            if (!enchant.exists()) throw new IllegalArgumentException("없는 인챈트: " + part[0]);
            io.github.lumpq.snowlib.player.Items.give(ctx.player(), enchant.book(part.length > 1 ? (int) number(systems, ctx, part[1]) : 1));
        });
        actions.register(plugin, "item-reroll", (ctx, args) -> {
            var item = ctx.player().getInventory().getItemInMainHand();
            ItemData data = ItemData.of(item);
            if (data == null || data.affixes().isEmpty()) SnowText.of("<red>무작위 옵션이 있는 아이템을 드세요").actionBar(ctx.player());
            else ctx.player().getInventory().setItemInMainHand(data.reroll().apply(item));
        });
        actions.register(plugin, "item-socket", (ctx, args) ->
                SnowText.of(systems.items().socket(ctx.player()) ? "<aqua>보석을 끼웠습니다" : "<red>빈 구멍이 있는 아이템을 오른손에, 맞는 보석을 왼손에 드세요").actionBar(ctx.player()));
        // instance open 종류 [그룹], instance stage 이름, instance finish success|fail, instance leave
        actions.register(plugin, "instance", (ctx, args) -> instance(systems, ctx, args.split("\\s+")));
        // teleport [월드] x y z [yaw] [pitch]
        actions.register(plugin, "teleport", (ctx, args) -> {
            String[] part = args.split("\\s+");
            int from = part.length > 3 && Bukkit.getWorld(part[0]) != null ? 1 : 0;
            World world = from == 1 ? Bukkit.getWorld(part[0]) : ctx.player().getWorld();
            if (part.length < from + 3) throw new IllegalArgumentException("teleport 액션은 'teleport 월드 x y z' 형식입니다: " + args);
            Location to = new Location(world, number(systems, ctx, part[from]), number(systems, ctx, part[from + 1]), number(systems, ctx, part[from + 2]),
                    part.length > from + 3 ? Float.parseFloat(part[from + 3]) : ctx.player().getLocation().getYaw(), part.length > from + 4 ? Float.parseFloat(part[from + 4]) : 0);
            io.github.lumpq.snowlib.scheduler.SnowScheduler.of(plugin).teleport(ctx.player(), to);
        });
    }

    private static void instance(Systems systems, ActionContext ctx, String[] part) {
        Player player = ctx.player();
        if (part[0].equals("open")) {
            List<Player> members = part.length > 2 ? systems.groups().company(part[2], player) : List.of(player);
            systems.entry(InstanceType.class, part[1]).open(members).exceptionally(error -> {
                Throwable cause = error.getCause() != null && error instanceof java.util.concurrent.CompletionException ? error.getCause() : error;
                SnowText.of("<red><reason>").with("reason", cause.getMessage()).send(player);
                if (!(cause instanceof IllegalStateException) || cause.getCause() != null) systems.plugin().getLogger().log(Level.WARNING, "인스턴스를 열지 못했습니다.", cause);
                return null;
            });
            return;
        }
        Instance instance = systems.rooms().of(player);
        if (instance == null) return;
        switch (part[0]) {
            case "stage" -> instance.stage(part[1]);
            case "finish" -> instance.finish(part.length < 2 || part[1].equals("success"));
            case "leave" -> instance.leave(player);
            default -> throw new IllegalArgumentException("instance 액션은 open, stage, finish, leave로 시작합니다: " + part[0]);
        }
    }

    // ---- 조건 ----
    private static LivingEntity subject(ActionContext context) { return context.player() != null ? context.player() : context.self() instanceof LivingEntity living ? living : null; }

    private static double at(List<String> args, int index, double def) { return args.size() > index ? Double.parseDouble(args.get(index)) : def; }

    private static void conditions(Systems systems) {
        systems.condition(null, "gauge", (ctx, args) -> subject(ctx) != null && systems.entry(Gauge.class, args.getFirst()).value(subject(ctx)) >= at(args, 1, 1));
        systems.condition(null, "stat", (ctx, args) -> subject(ctx) != null && systems.entry(Stat.class, args.getFirst()).value(subject(ctx)) >= at(args, 1, 1));
        systems.condition(null, "status", (ctx, args) -> subject(ctx) != null && systems.entry(Status.class, args.getFirst()).stacks(subject(ctx)) >= at(args, 1, 1));
        systems.condition(null, "ability", (ctx, args) -> subject(ctx) != null && systems.entry(Ability.class, args.getFirst()).level(subject(ctx)) >= at(args, 1, 1));
        systems.condition(null, "track", (ctx, args) -> ctx.player() != null && systems.entry(Track.class, args.getFirst()).level(ctx.player()) >= at(args, 1, 1));
        systems.condition(null, "balance", (ctx, args) -> ctx.player() != null && systems.entry(Currency.class, args.getFirst()).balance(ctx.player()) >= at(args, 1, 1));
        // pet 이름: 데리고 있음, owns-pet 이름: 가졌음, enchanted 이름 [레벨]: 손에 든 아이템
        systems.condition(null, "pet", (ctx, args) -> ctx.player() != null && systems.entry(Pet.class, args.getFirst()).entity(ctx.player()) != null);
        systems.condition(null, "owns-pet", (ctx, args) -> ctx.player() != null && systems.entry(Pet.class, args.getFirst()).has(ctx.player()));
        systems.condition(null, "enchanted", (ctx, args) -> ctx.player() != null && systems.entry(CustomEnchant.class, args.getFirst()).level(ctx.player().getInventory().getItemInMainHand())
                >= (args.size() > 1 ? Integer.parseInt(args.get(1)) : 1));
        systems.condition(null, "profile", (ctx, args) -> ctx.player() != null && systems.entry(Profile.class, args.getFirst()).selected(ctx.player()));
        systems.condition(null, "unlocked", (ctx, args) -> ctx.player() != null && systems.entry(UnlockTree.class, args.getFirst()).level(ctx.player(), args.get(1)) >= at(args, 2, 1));
        // objective 이름 [available|active|ready|done|completed]
        systems.condition(null, "objective", (ctx, args) -> {
            if (ctx.player() == null) return false;
            Objective objective = systems.entry(Objective.class, args.getFirst());
            String state = args.size() > 1 ? args.get(1) : "completed";
            return state.equals("completed") ? objective.completed(ctx.player()) > 0 : objective.state(ctx.player()).name().equalsIgnoreCase(state);
        });
        // group 종류 [역할]
        systems.condition(null, "group", (ctx, args) -> {
            Group group = ctx.player() == null ? null : systems.groups().of(args.getFirst(), ctx.player());
            return group != null && (args.size() < 2 || args.get(1).equals(group.role(ctx.player())));
        });
        systems.condition(null, "instance", (ctx, args) -> {
            Instance instance = ctx.player() == null ? null : systems.rooms().of(ctx.player());
            return instance != null && (args.isEmpty() || instance.type().id().equals(systems.entry(InstanceType.class, args.getFirst()).id()));
        });
        // worn 세트 [개수]
        systems.condition(null, "worn", (ctx, args) -> ctx.player() != null && systems.entry(ItemSet.class, args.getFirst()).worn(ctx.player()) >= at(args, 1, 1));
        systems.condition(null, "formula", (ctx, args) -> number(systems, ctx, String.join(" ", args)) != 0);
    }

    // ---- 치환자 ----
    private static void value(Systems systems, String key, BiFunction<Player, List<String>, String> resolver) {
        SnowRegistry.registerPlaceholder(systems.plugin(), key, (sender, args) -> sender instanceof Player player && !args.isEmpty() ? resolver.apply(player, args) : "");
    }

    /** 이름이나 색이 들어 있어 MiniMessage로 읽어야 하는 값 */
    private static void mini(Systems systems, String key, BiFunction<CommandSender, List<String>, String> resolver) { SnowRegistry.placeholders().registerRaw(systems.plugin(), key, resolver); }

    private static void placeholders(Systems systems) {
        value(systems, "stat", (player, args) -> {
            Stat stat = systems.entry(Stat.class, String.join(":", args));
            return stat.exists() ? stat.format(stat.value(player)) : "0";
        });
        value(systems, "gauge", (player, args) -> Stats.number(systems.entry(Gauge.class, String.join(":", args)).value(player), 0));
        value(systems, "gauge_max", (player, args) -> Stats.number(systems.entry(Gauge.class, String.join(":", args)).max(player), 0));
        value(systems, "track", (player, args) -> String.valueOf(systems.entry(Track.class, String.join(":", args)).level(player)));
        value(systems, "track_xp", (player, args) -> Stats.number(systems.entry(Track.class, String.join(":", args)).xp(player), 0));
        value(systems, "track_need", (player, args) -> Stats.number(systems.entry(Track.class, String.join(":", args)).required(player), 0));
        value(systems, "ability", (player, args) -> String.valueOf(systems.entry(Ability.class, String.join(":", args)).level(player)));
        value(systems, "cooldown", (player, args) -> String.valueOf((systems.entry(Ability.class, String.join(":", args)).cooldown(player).toMillis() + 999) / 1000));
        // <pet>: 데리고 있는 펫의 이름, <pet_level>
        mini(systems, "pet", (sender, args) -> sender instanceof Player player ? Pet.all().stream().filter(pet -> pet.entity(player) != null).findFirst().map(pet -> pet.nickname(player)).orElse("") : "");
        SnowRegistry.registerPlaceholder(systems.plugin(), "pet_level", (sender, args) -> sender instanceof Player player ? Pet.all().stream().filter(pet -> pet.entity(player) != null).findFirst().map(pet -> String.valueOf(pet.level(player))).orElse("0") : "");
        value(systems, "status", (player, args) -> String.valueOf(systems.entry(Status.class, String.join(":", args)).stacks(player)));
        value(systems, "balance", (player, args) -> Stats.number(systems.entry(Currency.class, String.join(":", args)).balance(player), 0));
        value(systems, "unlocked", (player, args) -> String.valueOf(systems.entry(UnlockTree.class, args.getFirst()).level(player, args.get(1))));
        // <formula:stat.strength * 2>: 소수점 한 자리까지
        value(systems, "formula", (player, args) -> {
            double result = systems.formula(String.join(":", args)).eval(player);
            return Stats.number(result, result == Math.rint(result) ? 0 : 1);
        });
        // <money:gold>: 정의한 format대로
        mini(systems, "money", (sender, args) -> {
            Currency currency = systems.entry(Currency.class, String.join(":", args));
            return sender instanceof Player player && currency.exists() ? currency.format(currency.balance(player)) : "";
        });
        mini(systems, "profile", (sender, args) -> sender instanceof Player player && !args.isEmpty() ? systems.profiles().name(player, args.getFirst()) : "");
        mini(systems, "statuses", (sender, args) -> sender instanceof Player player ? systems.statuses().icons(player) : "");
        // <objectives:1>: 진행 중인 첫 목표
        mini(systems, "objectives", (sender, args) -> {
            List<String> lines = sender instanceof Player player ? systems.objectives().tracked(player) : List.of();
            int index = args.isEmpty() ? 0 : Integer.parseInt(args.getFirst()) - 1;
            return index < lines.size() ? lines.get(index) : "";
        });
        // <gauge_bar:mana:10:<blue>■:<gray>□> 대신 색은 글자 앞에 두고 글자만 적음
        mini(systems, "gauge_bar", (sender, args) -> {
            if (!(sender instanceof Player player) || args.size() < 4) return "";
            int end = args.size() - 3;
            Gauge gauge = systems.entry(Gauge.class, String.join(":", args.subList(0, end)));
            return SnowText.bar(gauge.value(player) / gauge.max(player), Integer.parseInt(args.get(end)), SnowText.escape(args.get(end + 1)), SnowText.escape(args.get(end + 2)));
        });
        // <group:party:name>, size, max, role, leader, 또는 저장한 값의 이름
        value(systems, "group", (player, args) -> {
            Group group = systems.groups().of(args.getFirst(), player);
            if (group == null) return "";
            String what = args.size() > 1 ? args.get(1) : "name";
            return switch (what) {
                case "name" -> group.name();
                case "size" -> String.valueOf(group.members().size());
                case "max" -> String.valueOf(group.maxMembers());
                case "role" -> group.role(player);
                case "leader" -> String.valueOf(Bukkit.getOfflinePlayer(group.leader()).getName());
                default -> group.get(what, "");
            };
        });
        // <instance:stage>, goal, time, lives, mobs
        value(systems, "instance", (player, args) -> {
            Instances.Room room = systems.rooms().of(player);
            if (room == null) return "";
            return switch (args.getFirst()) {
                case "stage" -> room.stage() == null ? "" : room.stage();
                case "goal" -> room.goal();
                case "time" -> String.format("%d:%02d", room.elapsed().toMinutes(), room.elapsed().toSecondsPart());
                case "lives" -> room.lives() < 0 ? "∞" : String.valueOf(room.lives());
                case "mobs" -> String.valueOf(room.mobs().size());
                default -> "";
            };
        });
        // <top:순위표:1:name>, <top:순위표:1:value>
        SnowRegistry.registerPlaceholder(systems.plugin(), "top", (sender, args) -> {
            if (args.size() < 3) return "";
            String id = systems.id(Leaderboard.class, String.join(":", args.subList(0, args.size() - 2)));
            List<Leaderboard.Entry> top = systems.leaderboards().top(id);
            int index = Integer.parseInt(args.get(args.size() - 2)) - 1;
            if (index < 0 || index >= top.size()) return "-";
            return args.getLast().equals("name") ? top.get(index).name() : systems.leaderboards().format(id, top.get(index).value());
        });
    }
}
