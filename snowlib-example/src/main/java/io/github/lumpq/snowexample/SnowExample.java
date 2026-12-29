package io.github.lumpq.snowexample;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.content.CustomItem;
import io.github.lumpq.snowlib.content.ItemTrigger;
import io.github.lumpq.snowlib.data.DataMap;
import io.github.lumpq.snowlib.event.SnowEvents;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.HudLayout;
import io.github.lumpq.snowlib.pack.TextureSource;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.system.*;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** SnowLibrary의 기능을 yml과 Java 양쪽으로 써 보는 모의 플러그인 */
public class SnowExample extends JavaPlugin { // 단위 시험에서 하위 클래스를 만들 수 있게 final로 하지 않음
    /** 참조하는 순서와 관계없이 읽을 수 있음 */
    private static final List<String> KINDS = List.of("stats", "gauges", "damage_types", "damage_stages", "statuses", "abilities", "currencies", "tracks", "affixes", "slots", "sets", "items",
            "unlocks", "profiles", "objectives", "groups", "mobs", "instances", "leaderboards", "schedules", "huds", "dialogues");

    record Warp(String world, double x, double y, double z) {}

    private DataMap<Warp> warps;
    private ExampleTools tools;
    private ExampleSmart smart;
    private ExampleGrowth growth;
    private ExampleKotlin kotlin;
    private ExampleNetwork network;

    @Override
    public void onEnable() {
        extend(); // yml이 아래의 효과와 변수를 쓰므로 먼저 등록함
        for (String kind : KINDS) Snow.get().content().define(SnowConfig.of(this, "content/" + kind + ".yml").load(), kind);
        Snow.get().content().define(SnowConfig.of(this, "content/smart_mobs.yml").load(), "mobs");
        Snow.get().content().define(SnowConfig.of(this, "content/enchants.yml").load(), "enchants"); // 아이템보다 먼저
        Snow.get().content().define(SnowConfig.of(this, "content/craft_items.yml").load(), "items");
        Snow.get().content().define(SnowConfig.of(this, "content/pets.yml").load(), "pets");
        Snow.get().content().define(SnowConfig.of(this, "content/layouts.yml").load(), "layouts");
        Snow.get().content().define(SnowConfig.of(this, "content/ruins.yml").load(), "instances");
        code();
        energy();
        warps = DataMap.of(this, "warps", Warp.class);
        tools = new ExampleTools(this);
        smart = new ExampleSmart(this);
        growth = new ExampleGrowth(this);
        kotlin = new ExampleKotlin(this);
        network = new ExampleNetwork(this);
        events();
        ExampleCommands.register(this);
        getLogger().info("/example 로 시험 메뉴를, /example check 로 자동 점검을 실행하세요.");
    }

    DataMap<Warp> warps() { return warps; }

    ExampleTools tools() { return tools; }

    ExampleSmart smart() { return smart; }

    ExampleGrowth growth() { return growth; }

    ExampleKotlin kotlin() { return kotlin; }

    ExampleNetwork network() { return network; }

    /** yml에서 쓸 새로운 종류를 추가함 */
    private void extend() {
        SnowSystems systems = Snow.get().systems();
        // 수식 변수: has_attacker 대신 쓰는 예. guild_bonus는 길드 레벨마다 5
        systems.variable(this, "guild_bonus", (entity, name) -> {
            Group guild = entity instanceof Player player ? GroupType.fromId("guild").of(player) : null;
            return guild == null ? 0 : Double.parseDouble(guild.get("level", "0")) * 5;
        });
        // 수식 함수: soft(값, 기준) = 기준을 넘을수록 덜 오르는 값
        systems.function(this, "soft", args -> args[0] * args[1] / (args[0] + args[1]));
        // 효과: 시전자나 이전 대상에서 이어지는 전기 줄기
        systems.effectType(this, "chain_spark", settings -> {
            Formula count = settings.number("count", "12");
            return context -> {
                if (context.caster() == null || context.target() == null) return;
                var from = context.caster().getEyeLocation().subtract(0, 0.3, 0);
                var step = context.target().getEyeLocation().subtract(from).toVector();
                int points = (int) context.number(count);
                for (int i = 0; i <= points; i++) from.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, from.clone().add(step.clone().multiply((double) i / points)), 1, 0, 0, 0, 0);
            };
        });
        // 조건: if: weather rain
        systems.condition(this, "weather", (context, args) -> context.player() != null && context.player().getWorld().hasStorm() == args.getFirst().equals("rain"));
        // 피해 단계: 손에 든 무기로 때린 피해에 공격력을 더함. 기술의 피해는 수식에 이미 들어 있음
        systems.damageStage(this, "weapon_power", 100, damage -> {
            if (damage.attacker() instanceof Player player && !damage.has("effect") && damage.type() != null) damage.amount(damage.amount() + Stat.fromId("power").value(player));
        });
        // 능력치 제공: 길드 보너스
        systems.statProvider(this, "guild", (entity, output) -> {
            if (!(entity instanceof Player player)) return;
            Group guild = GroupType.fromId("guild").of(player);
            if (guild != null) output.stat("defense", StatModifier.Operation.ADD, Double.parseDouble(guild.get("level", "0")) * 5);
        });
    }

    /** yml 없이 Java만으로 정의함 */
    private void code() {
        Ability.builder(this, "shockwave")
                .name("<yellow>충격파")
                .icon("yellow_dye")
                .cost("mana", 20)
                .cooldown(Duration.ofSeconds(6))
                .target(Targets.radius(5))
                .onCast(Effects.sound("entity.warden.sonic_boom"), Effects.particle("cloud", "ring", 5, 60))
                .onHit(Effects.damage("physical", "stat.power * 1.2"), Effects.knockback("1.3"), Effects.status("stunned"),
                        context -> { // 직접 만든 효과
                            if (context.target() instanceof Player hit) SnowText.of("<yellow>충격파에 맞았습니다!").send(hit);
                        })
                .register();
        CustomItem.builder(this, "shock_hammer")
                .item(SnowItem.of(Material.MACE).itemName("<yellow>충격 망치"))
                .set("stats.power", 10)
                .set("upgrade.max", 3)
                .set("upgrade.stats.power", "level * 5")
                .on(ItemTrigger.RIGHT_CLICK, event -> {
                    Ability.Result result = Ability.fromId("shockwave").cast(event.getPlayer());
                    if (result != Ability.Result.SUCCESS) SnowText.of("<red>쓸 수 없습니다: " + result).actionBar(event.getPlayer());
                })
                .build();
        Snow.get().content().define(this, "recipes", "shock_hammer", Map.of("type", "shapeless", "ingredients", List.of("iron_block", "stick", "lightning_rod"),
                "result", "snowexample:shock_hammer"));
        SnowRegistry.actions().register(this, "example-hello", (context, args) -> SnowText.of("<aqua>Java로 추가한 액션입니다: <white>" + SnowText.escape(args)).send(context.player()));
    }

    /** 리소스팩 이미지로 그리는 HUD를 코드로 만드는 예. 핫바 왼쪽에 마나와 분노, 그 위에 걸린 상태를 표시함 */
    private void energy() {
        HudLayout.builder(this, "energy")
                .images(TextureSource.resource(this, "hud/energy"))
                .automatic(false)
                .element("mana", Map.of("type", "bar", "x", -186, "y", -20, "empty", "frame", "full", "mana", "value", "gauge mana"))
                .element("rage", Map.of("type", "bar", "x", -186, "y", -10, "empty", "frame", "full", "rage", "value", "gauge rage"))
                .element("mana-text", Map.of("type", "text", "x", -156, "y", -20, "align", "center", "text", "<gauge:mana>"))
                .element("statuses", Map.of("type", "effects", "x", -186, "y", -48, "source", "statuses", "size", 14, "spacing", 20, "columns", 4,
                        "images", Map.of("burning", "burning", "bleeding", "bleeding", "stunned", "stunned", "berserk", "berserk", "blessed", "blessed")))
                .register();
    }

    /** 이벤트로 끼어드는 예 */
    private void events() {
        SnowEvents.on(this, StatusApplyEvent.class).handle(event -> { // 불에 면역인 엔티티는 연소되지 않음
            if (event.getStatus().id().equals("snowexample:burning") && fireproof(event.getEntity())) event.setCancelled(true);
        });
        SnowEvents.on(this, GroupEvent.class).handle(event -> {
            if (event.getType() == GroupEvent.Type.JOIN) event.getGroup().broadcast("<green>새 사람이 들어왔습니다");
        });
    }

    private static boolean fireproof(LivingEntity entity) { return entity instanceof org.bukkit.entity.Blaze || entity.hasPotionEffect(org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE); }
}
