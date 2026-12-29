package io.github.lumpq.snowlib.bootstrap;

import io.github.lumpq.snowlib.fx.Brush;
import io.github.lumpq.snowlib.fx.Shape;
import io.github.lumpq.snowlib.math.Growth;
import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.action.ActionContext;
import io.github.lumpq.snowlib.content.CustomRecipe;
import io.github.lumpq.snowlib.core.action.ActionScript;
import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.data.SqlDatabase;
import io.github.lumpq.snowlib.core.pack.MobModels;
import io.github.lumpq.snowlib.core.version.inventory.NoopInventoryBridge;
import io.github.lumpq.snowlib.gui.SnowGui;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.PackResult;
import io.github.lumpq.snowlib.pack.engine.HudView;
import io.github.lumpq.snowlib.pack.engine.NoteState;
import io.github.lumpq.snowlib.registry.SnowRegistry;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.text.SnowLang;
import io.github.lumpq.snowlib.text.SnowText;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** 이 서버에서 각 기능이 실제로 동작하는지 짧게 실행해 봄. 월드와 플레이어에는 영향을 주지 않음 */
final class Diagnostics {
    enum Status { OK, SKIP, FAIL }

    /** @param error 실패 원인; 없으면 null */
    record Result(String name, Status status, String detail, Throwable error) {}

    /** 이 환경에서 쓰지 않는 기능 */
    private static final class Skip extends Exception {
        Skip(String message) { super(message, null, false, false); }
    }

    private final Plugin plugin;
    private final UpdateChecker updates;
    private final List<Result> results = new ArrayList<>();

    private Diagnostics(Plugin plugin, UpdateChecker updates) {
        this.plugin = plugin;
        this.updates = updates;
    }

    /** 전역 스레드에서 점검하고, 네트워크 점검은 비동기로 한 뒤 결과를 넘김 */
    static void run(Plugin plugin, UpdateChecker updates, Consumer<List<Result>> done) {
        SnowScheduler scheduler = SnowScheduler.of(plugin);
        scheduler.global().run(() -> {
            Diagnostics diagnostics = new Diagnostics(plugin, updates);
            diagnostics.features();
            scheduler.async().run(() -> {
                diagnostics.network();
                done.accept(List.copyOf(diagnostics.results));
            });
        });
    }

    static String summary(List<Result> results) {
        return "기능 점검: 정상 " + count(results, Status.OK) + ", 해당 없음 " + count(results, Status.SKIP) + ", 실패 " + count(results, Status.FAIL);
    }

    private static long count(List<Result> results, Status status) {
        return results.stream().filter(result -> result.status() == status).count();
    }

    // ---- 점검 항목 ----
    private void features() {
        SnowImpl snow = SnowImpl.get();
        MinecraftVersion version = snow.version();
        check("버전 모듈", () -> {
            require(!snow.bridge().id().equals("baseline"), "Minecraft " + version + "에 맞는 모듈을 불러오지 못했습니다");
            return snow.bridge().id() + " (" + snow.platform() + ", Minecraft " + version + ", Java " + Runtime.version().feature() + ")";
        });
        check("설정과 저장", () -> {
            Path file = Files.createTempFile(plugin.getDataFolder().toPath(), "check", ".tmp");
            Files.delete(file);
            return "data folder에 쓸 수 있음";
        });
        check("명령어", () -> {
            require(snow.adapter().commandMap().getCommand("snowlib") != null, "/snowlib이 서버에 등록되지 않았습니다");
            return "등록된 명령어 " + SnowRegistry.commands().values().size() + "개";
        });
        check("텍스트", () -> {
            SnowText text = SnowText.of("<red><value>").with("value", "a<b");
            require(text.plain().equals("a<b"), "변환 결과가 다릅니다: " + text.plain());
            require(!snow.textAdapter().json(text.build()).isEmpty(), "JSON으로 바꿀 수 없습니다");
            return "MiniMessage 변환";
        });
        check("번역", () -> {
            String locale = SnowLang.localeOf(null);
            require(locale.matches("[a-z0-9_]+"), "언어를 알 수 없습니다: " + locale);
            return "기본 " + locale + ", 번역을 읽은 플러그인 " + snow.languages().bundles().stream().filter(bundle -> !bundle.locales().isEmpty()).count() + "개";
        });
        check("소리와 속성 조회", () -> {
            require(snow.lookup().sound("ui.button.click").isPresent(), "ui.button.click을 찾을 수 없습니다");
            require(snow.lookup().attribute("attack_damage").isPresent(), "attack_damage를 찾을 수 없습니다");
            return "소리 " + snow.lookup().soundKeys().size() + "개, 속성 " + snow.lookup().attributeKeys().size() + "개";
        });
        check("아이템", () -> {
            ItemStack item = SnowItem.of(Material.DIAMOND_SWORD).name("<red>a").lore("b").enchant(Enchantment.UNBREAKING, 1).glow()
                    .attribute(snow.lookup().attribute("attack_damage").orElseThrow(), 1).id(plugin, "check").build();
            require(SnowItem.hasId(item, plugin, "check"), "아이템 데이터가 저장되지 않았습니다");
            return "이름, 인챈트, 속성, 데이터";
        });
        check("아이템 모델", () -> {
            snow.bridge().items().model(meta(Material.PAPER), key(), () -> 1);
            return version.isAtLeast("1.21.3") ? "item_model" : "custom model data";
        });
        check("갑옷 모양", () -> {
            if (!version.isAtLeast("1.21.3")) throw new Skip("1.21.3부터 지원");
            snow.bridge().items().armor(meta(Material.DIAMOND_CHESTPLATE), EquipmentSlot.CHEST, key());
            return "equippable";
        });
        check("GUI", () -> {
            Inventory inventory = SnowGui.of(plugin, "check").rows(1).set(0, SnowItem.of(Material.STONE)).build();
            require(inventory.getSize() == 9 && inventory.getItem(0) != null, "창을 만들 수 없습니다");
            return "창 생성과 배치";
        });
        check("열린 창 제목 변경", () -> {
            if (snow.bridge().inventory() instanceof NoopInventoryBridge) throw new Skip("Paper 또는 26.1 이상에서 지원");
            return "사용 가능";
        });
        check("새 블록", () -> {
            for (int index : new int[] {0, NoteState.COUNT - 1}) Bukkit.createBlockData(NoteState.of(index).blockData());
            return "설치 가능한 종류 " + NoteState.COUNT + "개";
        });
        check("커스텀 아이템", () -> {
            ItemStack item = SnowItem.of(Material.PAPER).data(SnowItem.ID_KEY, PersistentDataType.STRING, "snowlib:check").build();
            require("snowlib:check".equals(SnowItem.idOf(item)), "아이템의 ID를 읽을 수 없습니다");
            return "아이템 " + snow.content().customItems().size() + "개, 가구 " + snow.content().furniture().size() + "개";
        });
        check("제작법", () -> {
            for (CustomRecipe.Type type : CustomRecipe.Type.values()) {
                List<String> items = type == CustomRecipe.Type.SHAPED ? List.of() : type == CustomRecipe.Type.SMITHING
                        ? List.of("stone", "diamond_sword", "paper") : List.of("paper");
                snow.content().checkRecipe(new CustomRecipe("snowlib:check", type, "stone", 1,
                        type == CustomRecipe.Type.SHAPED ? List.of("P") : List.of(), Map.of('P', "paper"), items, 0, Math.max(1, type.defaultTicks())));
            }
            return "제작 방식 " + CustomRecipe.Type.values().length + "종, 등록 " + snow.content().recipes().size() + "개";
        });
        check("몹, 구역, NPC", () -> {
            var content = snow.content();
            String npc = Registry.ENTITY_TYPE.get(NamespacedKey.minecraft("mannequin")) == null ? "NPC 플레이어 모습은 1.21.9부터" : "NPC 플레이어 모습 사용 가능";
            return "몹 " + content.mobs().size() + "개, 구역 " + content.regions().size() + "개, NPC " + content.npcs().size() + "개, " + npc;
        });
        check("구성 요소", () -> {
            if (!snow.systems().enabled()) throw new Skip("systems.enabled가 꺼져 있음");
            snow.systems().selfTest();
            return snow.systems().summary();
        });
        check("전투와 연출", () -> {
            require(Math.abs(Growth.power(100, 1.5).at(4) - 800) < 1e-6, "성장 계산이 다릅니다");
            Brush.dust("#ff0000", 1).to(List.of()).draw(Shape.star(5, 2, 1, 4), new org.bukkit.Location(Bukkit.getWorlds().getFirst(), 0, 0, 0));
            require(snow.combat() != null && Bukkit.createWorldBorder() != null, "전투 서비스를 사용할 수 없습니다");
            return "피해 보정, 투사체, 예고 공격, 화면 연출";
        });
        check("액션 조건", () -> {
            List<String> done = new ArrayList<>();
            ActionScript.run(List.of("if 2 > 1 && !false", "a", "else", "b", "end", "require 1 == 2", "c"), new ActionContext(null, plugin, null), (line, context) -> done.add(line));
            require(done.equals(List.of("a")), "실행 순서가 다릅니다: " + done);
            return "if, else, require";
        });
        check("블록 캐는 속도", () -> {
            require(snow.lookup().attribute("block_break_speed").isPresent(), "block_break_speed 속성을 찾을 수 없습니다");
            return "사용 가능";
        });
        check("몹 모델", () -> {
            MobModels.selfTest();
            return "위치와 움직임 계산";
        });
        check("보스바와 사이드바", () -> {
            if (snow.textAdapter().sidebar("check") == null) return "보스바만 지원 (이 서버는 스코어보드를 지원하지 않음)";
            return "HUD " + snow.content().huds().size() + "개";
        });
        check("이미지 HUD", () -> {
            HudView.Line line = new HudView.Line(true);
            line.center("check", 30);
            require(snow.textAdapter().plain(line.finish()).contains("check"), "글을 만들 수 없습니다");
            if (snow.pack().huds().isEmpty()) throw new Skip("pack/hud에 만든 HUD가 없음");
            return snow.pack().huds().size() + "개, 보스바 색 " + snow.pack().bossbarColor().name().toLowerCase(java.util.Locale.ROOT);
        });
        check("입력 창", () -> snow.adapter().forms() == null ? "모루, 표지판, 채팅 (Dialog는 Paper 1.21.7부터)" : "Dialog, 모루, 표지판, 채팅");
        check("PlaceholderAPI", () -> {
            if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) throw new Skip("설치되지 않음");
            Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            return "연결됨";
        });
        check("다른 플러그인 연동", () -> {
            String linked = snow.hooks().summary();
            snow.hooks().regions(Bukkit.getWorlds().getFirst().getSpawnLocation());
            if (linked.isEmpty()) throw new Skip("WorldGuard, Floodgate, 등록한 땅 플러그인이 없음");
            return linked;
        });
        check("성능 측정", () -> {
            try (var ignored = snow.perf().open("check", "check")) {
                return "TPS " + Math.round(snow.perf().tps() * 10) / 10.0 + (snow.perf().mspt() < 0 ? "" : ", MSPT " + Math.round(snow.perf().mspt() * 10) / 10.0);
            }
        });
        check("리소스팩", () -> {
            if (!snow.pack().enabled()) throw new Skip("pack.enabled가 꺼져 있음");
            PackResult result = Snow.get().pack().last().orElseThrow(() -> new Skip("아직 빌드하지 않음"));
            if (result.files().isEmpty()) throw new Skip("넣은 파일이 없음");
            return result.files().size() + "개 버전, 경고 " + result.warnings().size() + "개, 겹침 " + result.conflicts().size() + "개";
        });
    }

    private void network() {
        check("리소스팩 배포", () -> {
            String url = SnowImpl.get().pack().checkDelivery();
            if (url == null) throw new Skip("HTTP 배포를 사용하지 않음");
            return "이 서버에서 내려받기 확인: " + url;
        });
        check("데이터 저장소", () -> {
            Path file = Files.createTempFile(plugin.getDataFolder().toPath(), "check", ".db");
            try (SqlDatabase database = SqlDatabase.sqlite(plugin, file.toString())) {
                database.update("CREATE TABLE test (value TEXT)");
                database.update("INSERT INTO test VALUES (?)", "눈");
                require(database.query("SELECT value FROM test", row -> row.getString(1)).get(10, TimeUnit.SECONDS).equals(List.of("눈")), "저장한 값을 읽을 수 없습니다");
            } finally {
                for (String suffix : List.of("", "-wal", "-shm")) Files.deleteIfExists(Path.of(file + suffix));
            }
            return "SQLite 쓰기와 읽기";
        });
        check("거래 기록", () -> {
            if (!SnowImpl.get().ledger().enabled()) throw new Skip("ledger.enabled가 꺼져 있음");
            return "기록 " + SnowImpl.get().ledger().count().get(15, TimeUnit.SECONDS) + "개";
        });
        check("여러 서버 연동", () -> {
            if (!SnowImpl.get().network().enabled()) throw new Skip("network.enabled가 꺼져 있음");
            require(SnowImpl.get().network().connected(), "Redis에 연결되어 있지 않습니다. network.redis와 콘솔의 경고를 확인하세요");
            return "Redis " + Math.round(SnowImpl.get().network().ping() * 10) / 10.0 + "ms, 다른 서버 " + SnowImpl.get().network().names();
        });
        check("새 버전 확인", () -> {
            UpdateChecker.Release release = updates.available();
            return release == null ? "새 버전 없음 또는 아직 확인 전" : release.version() + " 사용 가능: " + release.url();
        });
    }

    // ---- 도우미 ----
    /** 없는 메서드를 호출하는 문제처럼 Error로 나타나는 것도 잡아야 함 */
    private void check(String name, Callable<String> action) {
        try {
            results.add(new Result(name, Status.OK, action.call(), null));
        } catch (Skip e) {
            results.add(new Result(name, Status.SKIP, e.getMessage(), null));
        } catch (Exception | LinkageError e) {
            results.add(new Result(name, Status.FAIL, e.getMessage() == null ? e.toString() : e.getMessage(), e));
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private static ItemMeta meta(Material material) { return Objects.requireNonNull(new ItemStack(material).getItemMeta()); }

    private static NamespacedKey key() { return Objects.requireNonNull(NamespacedKey.fromString("snowlib:check")); }
}
