package io.github.lumpq.snowexample;

import io.github.lumpq.snowlib.SnowKit;
import io.github.lumpq.snowlib.combat.BossFight;
import io.github.lumpq.snowlib.combat.Combat;
import io.github.lumpq.snowlib.combat.Control;
import io.github.lumpq.snowlib.combat.Find;
import io.github.lumpq.snowlib.combat.KeyCombo;
import io.github.lumpq.snowlib.combat.Modifier;
import io.github.lumpq.snowlib.combat.Shot;
import io.github.lumpq.snowlib.combat.Telegraph;
import io.github.lumpq.snowlib.combat.Zone;
import io.github.lumpq.snowlib.fx.Brush;
import io.github.lumpq.snowlib.fx.Curve;
import io.github.lumpq.snowlib.fx.Easing;
import io.github.lumpq.snowlib.fx.Motion;
import io.github.lumpq.snowlib.fx.Prop;
import io.github.lumpq.snowlib.fx.Screen;
import io.github.lumpq.snowlib.fx.Shape;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.math.Growth;
import io.github.lumpq.snowlib.math.Pity;
import io.github.lumpq.snowlib.math.Weighted;
import io.github.lumpq.snowlib.player.SnowPlayer;
import io.github.lumpq.snowlib.player.Snapshot;
import io.github.lumpq.snowlib.system.Damage;
import io.github.lumpq.snowlib.text.Numbers;
import io.github.lumpq.snowlib.trade.Mailbox;
import io.github.lumpq.snowlib.trade.Price;
import io.github.lumpq.snowlib.trade.Shop;
import io.github.lumpq.snowlib.trade.Trade;
import io.github.lumpq.snowlib.world.Box;
import io.github.lumpq.snowlib.world.PathFinder;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.boss.BarColor;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** 항목을 정의하지 않고 메서드만으로 만드는 예. 메뉴의 '전투 도구'에서 하나씩 눌러 볼 수 있음 */
final class ExampleTools {
    private record Tool(Material icon, String name, String hint, Consumer<Player> run) {}

    private static final Duration SECOND = Duration.ofSeconds(1);

    private final SnowKit kit;
    private final Mailbox mail;
    private final Shop shop;
    private final Pity legendary = Pity.of(2).rising(10, 10).guaranteed(20);
    private final Weighted<String> box = Weighted.<String>of().add("iron_ingot", 70).add("gold_ingot", 25).add("diamond", 5);
    private final List<Tool> tools = new ArrayList<>();

    ExampleTools(SnowExample plugin) {
        kit = SnowKit.of(plugin);
        mail = kit.mailbox("example");
        shop = kit.shop("<dark_aqua>예시 상점")
                .add("bread", 4, Price.currency("gold", 8), Price.currency("gold", 2))
                .add("arrow", 16, Price.currency("gold", 5), null)
                .buy("golden_apple", 1, Price.all(Price.currency("gold", 50), Price.item("diamond", 1)))
                .sell("rotten_flesh", 8, Price.currency("gold", 3));
        combat();
        moves();
        others();
        combo();
    }

    void open(Player player) {
        SnowGui.list(kit.plugin(), "<dark_aqua>전투 도구", () -> tools, (viewer, tool) -> SnowItem.of(tool.icon()).name("<yellow>" + tool.name()).lore("<gray>" + tool.hint()).hideAll(), (click, tool) -> {
            click.close();
            // 창이 닫힌 뒤 바라보는 방향으로 실행
            kit.entity(click.player()).after(Duration.ofMillis(300), () -> tool.run().accept(click.player()));
        }).open(player);
    }

    private void tool(Material icon, String name, String hint, Consumer<Player> run) { tools.add(new Tool(icon, name, hint, run)); }

    // ---- 전투 ----
    private void combat() {
        tool(Material.IRON_SWORD, "베기", "앞 120도. 뒤에서 맞히면 1.5배", player -> {
            Combat.slash(player, 4, 120, Brush.of(Particle.CRIT).count(2), enemy ->
                    Damage.of(6).attacker(player).vary(10).critical(25, 1.5).bonus(Combat.behind(player, enemy), 1.5).deal(enemy));
            SnowPlayer.of(player).sound("entity.player.attack.sweep");
        });
        tool(Material.BLAZE_ROD, "유도탄 3발", "가까운 적을 따라감", player -> Shot.from(player).speed(18).range(30).homing(4).spread(3, 25)
                .trail(Brush.of(Particle.FLAME).count(2).spread(0.05))
                .onHit((shot, enemy) -> Combat.damage(player, enemy, 4))
                .onEnd(shot -> Brush.of(Particle.LAVA).count(6).point(shot.at()))
                .launch(kit.plugin()));
        tool(Material.SLIME_BALL, "튕기는 구슬", "벽과 바닥에 다섯 번 튕김", player -> Shot.from(player).speed(16).range(50).gravity(16).bounce(5).size(0.4)
                .item(new ItemStack(Material.SLIME_BALL))
                .onBlock((shot, block) -> shot.at().getWorld().playSound(shot.at(), Sound.ENTITY_SLIME_JUMP, 1, 1.4f))
                .onHit((shot, enemy) -> Combat.damage(player, enemy, 5))
                .launch(kit.plugin()));
        tool(Material.END_ROD, "광선", "벽까지 뻗어 모두 맞힘", player -> {
            Combat.beam(player, 20, 0.8, Brush.dust("#66ccff", 1.3), enemy -> Combat.damage(player, enemy, 7));
            SnowPlayer.of(player).sound("block.beacon.deactivate", 1, 2);
        });
        tool(Material.LIGHTNING_ROD, "연쇄 번개", "바라본 적에서 네 번 옮겨 감", player -> {
            LivingEntity first = Find.from(player).looking(20).enemies().first();
            if (first == null) {
                SnowPlayer.of(player).actionBar("<red>적을 바라보세요");
                return;
            }
            Location from = player.getEyeLocation().subtract(0, 0.4, 0);
            for (LivingEntity enemy : Find.chain(first, 4, 6, each -> Combat.enemies(player, each))) {
                Location to = enemy.getEyeLocation();
                Brush.of(Particle.ELECTRIC_SPARK).line(from, to, 0.2);
                Combat.damage(player, enemy, 4);
                from = to;
            }
        });
        tool(Material.SLIME_BLOCK, "독 늪", "안에 있으면 느려지고 받는 피해가 늘어남", player -> Zone.at(player, Find.ground(player, 16)).radius(4).time(Duration.ofSeconds(6)).every(SECOND)
                .brush(Brush.dust("#66ff66", 1.2))
                .onEnter(enemy -> Combat.modify(enemy, Modifier.TAKEN, 30, Duration.ofSeconds(6)))
                .onTick(enemy -> Combat.damage(player, enemy, 1.5))
                .start(kit.plugin()));
        tool(Material.MAGMA_BLOCK, "운석", "붉은 원이 차오른 뒤 떨어짐", player -> meteor(player, Find.ground(player, 20), enemy -> Combat.enemies(player, enemy)));
        tool(Material.SHIELD, "보호막과 반사", "10초 동안 10을 막고 30%를 돌려줌", player -> {
            SnowPlayer.of(player).shield(10, Duration.ofSeconds(10)).modify(Modifier.REFLECT, 30, Duration.ofSeconds(10));
            Brush.dust("#ffe066", 1).follow(kit.plugin(), Shape.circle(1, 16).plus(Shape.circle(1, 16).move(0, 1.8, 0)), player, Duration.ofSeconds(10), 12);
        });
        tool(Material.COBWEB, "속박과 기절", "주변 6칸의 적을 2초 묶고 가장 가까운 적은 기절", player -> {
            Find.from(player).radius(6).enemies().forEach(enemy -> Combat.control(enemy, Control.ROOT, Duration.ofSeconds(2), player));
            LivingEntity nearest = Find.from(player).radius(6).enemies().nearest().first();
            if (nearest != null) Combat.control(nearest, Control.STUN, Duration.ofSeconds(2), player);
        });
        tool(Material.WITHER_SKELETON_SKULL, "보스전", "체력 50%에서 단계가 바뀌고 60초 뒤 광폭화", this::boss);
        tool(Material.ZOMBIE_HEAD, "웨이브 3개", "모두 잡으면 다음이 나옴", this::waves);
    }

    private void meteor(LivingEntity caster, Location at, java.util.function.Predicate<LivingEntity> targets) {
        Prop rock = Prop.block(kit.plugin(), at.clone().add(6, 18, 0), Material.MAGMA_BLOCK.createBlockData()).scale(2.5);
        rock.along(Curve.line(at.clone().add(6, 18, 0), at), Duration.ofMillis(1500), Easing.IN);
        Telegraph.circle(at, 4).delay(Duration.ofMillis(1500)).targets(targets)
                .onEnd(place -> {
                    rock.remove();
                    Brush.of(Particle.EXPLOSION).draw(Shape.disc(3, 12), place);
                    place.getWorld().playSound(place, Sound.ENTITY_GENERIC_EXPLODE, 1, 0.8f);
                    for (LivingEntity near : Find.around(place, 14).players().list()) Screen.shake(kit.plugin(), (Player) near, Duration.ofMillis(400));
                })
                .onHit(enemy -> {
                    Combat.damage(caster, enemy, 10);
                    Motion.push(enemy, at, 0.8, 0.6);
                }).start(kit.plugin());
    }

    private void boss(Player player) {
        Zombie boss = player.getWorld().spawn(ExampleMenu.ahead(player, 8), Zombie.class);
        boss.setAdult();
        boss.setCustomName("화염 군주");
        io.github.lumpq.snowlib.Snow.get().lookup().attribute("max_health").map(boss::getAttribute).ifPresent(health -> health.setBaseValue(120));
        boss.setHealth(120);
        Combat.threat(boss).manage(true);
        kit.boss(boss).bar("<red>화염 군주", BarColor.RED).arena(30).rest(Duration.ofSeconds(2))
                .pattern("휩쓸기", 3, Duration.ofSeconds(4), fight -> {
                    fight.pause(Duration.ofSeconds(3));
                    Combat.control(boss, Control.ROOT, Duration.ofMillis(1200), null);
                    Telegraph.cone(boss.getLocation(), 7, 100).delay(Duration.ofMillis(1200)).onHit(enemy -> Combat.damage(boss, enemy, 6)).start(kit.plugin());
                })
                .pattern("돌진", 2, Duration.ofSeconds(6), fight -> charge(fight))
                .phase(50, phase -> phase
                        .enter(fight -> {
                            fight.say("<red>화염 군주가 분노합니다!");
                            Combat.protect(boss, Duration.ofSeconds(2));
                            fight.players().forEach(each -> Screen.vignette(kit.plugin(), each, 0.9, Duration.ofSeconds(2)));
                        })
                        .pattern("운석", 5, Duration.ofSeconds(5), fight -> fight.players().forEach(each -> meteor(boss, each.getLocation(), target -> target instanceof Player))))
                .enrage(Duration.ofSeconds(60), fight -> {
                    fight.say("<dark_red>광폭화! 피해가 두 배가 됩니다");
                    Combat.modify(boss, Modifier.DEALT, 100, Duration.ofHours(1));
                })
                .onDefeat((fight, damage) -> reward(damage))
                .onReset(fight -> boss.remove())
                .start();
    }

    private void charge(BossFight fight) {
        Player target = fight.randomPlayer();
        LivingEntity boss = fight.boss();
        if (target == null) return;
        Location from = boss.getLocation();
        from.setDirection(target.getLocation().toVector().subtract(from.toVector()));
        from.setPitch(0);
        Combat.control(boss, Control.ROOT, SECOND, null);
        Telegraph.line(from, 12, 2.5).delay(SECOND).onHit(enemy -> {
            Combat.damage(boss, enemy, 8);
            Motion.push(enemy, from, 1, 0.5);
        }).onEnd(at -> Motion.leap(boss, from.clone().add(from.getDirection().multiply(10)), 0.5)).start(kit.plugin());
    }

    /** 준 피해에 비례해 골드를 나눔 */
    private void reward(Map<UUID, Double> damage) {
        double total = damage.values().stream().mapToDouble(Double::doubleValue).sum();
        damage.forEach((id, dealt) -> {
            Player player = org.bukkit.Bukkit.getPlayer(id);
            if (player != null) kit.entity(player).run(() -> SnowPlayer.of(player).money("gold", Math.round(300 * dealt / total)).message("<gold>보스를 쓰러뜨렸습니다! 기여도 <percent>%",
                    Map.of("percent", Numbers.commas(Math.round(dealt / total * 100)))));
        });
    }

    private void waves(Player player) {
        Location center = player.getLocation();
        Growth health = Growth.compound(10, 40);
        kit.waves(3).rest(Duration.ofSeconds(3))
                .spawn(wave -> {
                    List<Zombie> mobs = new ArrayList<>();
                    for (Location at : Shape.circle(7, 1 + wave).flat(center)) {
                        Zombie zombie = center.getWorld().spawn(at, Zombie.class);
                        zombie.setHealth(Math.min(health.at(wave), 20));
                        zombie.setTarget(player);
                        mobs.add(zombie);
                    }
                    return mobs;
                })
                .onStart(wave -> SnowPlayer.of(player).title("<red>웨이브 " + wave, "").sound("entity.wither.spawn", 0.5, 1.5))
                .onDone(() -> SnowPlayer.of(player).title("<green>막아냈습니다", "<gray>골드 +100").money("gold", 100))
                .start();
    }

    // ---- 움직임과 연출 ----
    private void moves() {
        tool(Material.RABBIT_FOOT, "바라보는 곳으로 도약", "포물선을 그리며 정확히 떨어짐", player -> Motion.leap(player, Find.ground(player, 14), 2));
        tool(Material.FISHING_ROD, "끌어오기", "주변 10칸의 적을 앞으로", player -> Find.from(player).radius(10).enemies().visible().forEach(enemy -> Motion.pull(enemy, player.getLocation(), 1.4)));
        tool(Material.FEATHER, "구르기", "앞으로 짧게 뛰고 0.5초 무적", player -> {
            player.setVelocity(player.getLocation().getDirection().setY(0).normalize().multiply(0.9).setY(0.25));
            Combat.protect(player, Duration.ofMillis(500));
        });
        tool(Material.ELYTRA, "날개", "10초 동안 등 뒤에", player -> Brush.dust("#c0e8ff", "#4060ff", 0.8).follow(kit.plugin(), Shape.wings(1.3, 40), player, Duration.ofSeconds(10), 0));
        tool(Material.ENCHANTING_TABLE, "마법진", "차례로 그려짐", player -> {
            Location at = Find.ground(player, 12).add(0, 0.1, 0);
            Shape seal = Shape.circle(3, 60).plus(Shape.star(5, 3, 1.2, 12)).plus(Shape.circle(1.2, 24));
            Brush.dust("#b070ff", 1).animate(kit.plugin(), seal, at, SECOND);
        });
        tool(Material.DIAMOND_SWORD, "떠다니는 검", "주위를 8초 동안 돎", player -> {
            for (int i = 0; i < 3; i++) {
                Prop sword = Prop.item(kit.plugin(), player.getLocation(), new ItemStack(Material.DIAMOND_SWORD)).scale(0.9).glow("#66ccff").bright();
                sword.turn(0, 0, 135, Duration.ZERO).orbit(player, 1.8, 1, Duration.ofSeconds(2), i * 120);
                sword.expire(Duration.ofSeconds(8));
            }
        });
        tool(Material.SPYGLASS, "화면 연출", "흔들림, 붉은 가장자리, 타자기 글", player -> {
            Screen.shake(kit.plugin(), player, Duration.ofMillis(500));
            Screen.vignette(kit.plugin(), player, 0.9, Duration.ofSeconds(2));
            Screen.type(kit.plugin(), player, "<gold>", "어둠이 깨어났다...", Duration.ofMillis(100), Sound.UI_BUTTON_CLICK);
        });
    }

    // ---- 그 밖의 도구 ----
    private void others() {
        tool(Material.EMERALD, "상점", "왼쪽: 사기, 오른쪽: 팔기, 웅크리면 한 묶음", shop::open);
        tool(Material.CHEST_MINECART, "거래", "가장 가까운 플레이어와 바꾸기", player -> {
            LivingEntity other = Find.from(player).radius(10).players().nearest().first();
            if (other == null || Trade.trading(player) || Trade.trading((Player) other)) SnowPlayer.of(player).message("<red>10칸 안에 거래할 사람이 없습니다");
            else Trade.open(kit.plugin(), player, (Player) other);
        });
        tool(Material.WRITABLE_BOOK, "우편 보내고 열기", "나에게 다이아몬드 3개", player -> mail.send(player.getUniqueId(), "<gold>시험 우편", "클릭하면 받습니다\n하루 뒤에 사라집니다", Duration.ofDays(1),
                new ItemStack(Material.DIAMOND, 3)).thenRun(() -> mail.open(player)));
        tool(Material.ENDER_CHEST, "뽑기", "전설은 10번째부터 확률이 오르고 20번째는 확정", player -> {
            boolean won = legendary.roll(player.getUniqueId());
            String prize = won ? "netherite_ingot" : box.pick();
            SnowPlayer.of(player).give(prize, 1).actionBar(won ? "<gold>전설 당첨!" : "<gray>전설까지 연속 실패 " + legendary.count(player.getUniqueId()) + "번, 다음 확률 " + Numbers.commas(legendary.chance(legendary.count(player.getUniqueId()))) + "%");
        });
        tool(Material.COMPASS, "귀환", "3초 동안 움직이거나 맞으면 취소", player -> {
            if (Combat.inFight(player, Duration.ofSeconds(5))) {
                SnowPlayer.of(player).message("<red>전투 중에는 쓸 수 없습니다");
                return;
            }
            kit.channel(player, Duration.ofSeconds(3)).title("<aqua>귀환 중").breakOnMove(0.5).breakOnDamage()
                    .onDone(() -> SnowPlayer.of(player).teleport(kit.plugin(), player.getWorld().getSpawnLocation()))
                    .onBreak(() -> SnowPlayer.of(player).actionBar("<red>취소되었습니다")).start();
        });
        tool(Material.BRICKS, "집 짓고 되돌리기", "5초 뒤 원래대로", player -> {
            Location at = ExampleMenu.ahead(player, 6);
            Box house = Box.of(at.clone().subtract(3, 0, 3), at.clone().add(3, 4, 3));
            kit.edit().walls(house, Material.OAK_PLANKS, true).where(block -> block.getType().isAir()).perTick(20).run().thenAccept(undo -> kit.later(Duration.ofSeconds(5), undo::run));
        });
        tool(Material.FILLED_MAP, "길 안내", "월드 스폰까지 바닥에 표시", player -> {
            List<Location> path = PathFinder.find(player.getLocation(), player.getWorld().getSpawnLocation(), 6000);
            if (path.isEmpty()) SnowPlayer.of(player).message("<red>걸어서 갈 수 있는 길이 없습니다");
            else kit.entity(player).repeat(10, Duration.ofMillis(500), i -> Brush.dust("#ffe066", 1.2).to(player).points(path.stream().map(at -> at.clone().add(0, 0.3, 0)).toList()));
        });
        tool(Material.ARMOR_STAND, "상태 저장", "인벤토리를 비우고 5초 뒤 되돌림", player -> {
            Snapshot before = Snapshot.of(player);
            Snapshot.clear(player);
            kit.entity(player).after(Duration.ofSeconds(5), () -> before.restore(player));
        });
    }

    /** 막대기를 들고 우-좌-우, 우-우-좌 */
    private void combo() {
        KeyCombo combo = kit.combo().when(item -> item != null && item.getType() == Material.STICK).show(true)
                .add("RLR", player -> run("유도탄 3발", player))
                .add("RRL", player -> run("광선", player));
        combo.enable();
    }

    private void run(String name, Player player) { tools.stream().filter(tool -> tool.name().equals(name)).findFirst().ifPresent(tool -> tool.run().accept(player)); }
}
