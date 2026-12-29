package io.github.lumpq.snowlib.test;

import io.github.lumpq.snowlib.SnowKit;
import io.github.lumpq.snowlib.content.Region;
import io.github.lumpq.snowlib.core.hook.BedrockForms;
import io.github.lumpq.snowlib.core.platform.FormBridge;
import io.github.lumpq.snowlib.hook.Bedrock;
import io.github.lumpq.snowlib.hook.Guard;
import io.github.lumpq.snowlib.hook.Protection;
import io.github.lumpq.snowlib.input.SnowForm;
import io.github.lumpq.snowlib.system.Ability;
import io.github.lumpq.snowlib.system.Effects;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.world.Box;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.cumulus.form.Form;
import org.geysermc.cumulus.form.impl.FormDefinition;
import org.geysermc.cumulus.form.impl.FormDefinitions;
import org.junit.jupiter.api.*;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(20)
class HookTest {
    private SnowTest test;
    private Plugin plugin;
    private PlayerMock kim;
    private PlayerMock lee;

    @BeforeEach
    void start() {
        test = SnowTest.start();
        plugin = MockBukkit.createMockPlugin("Mine");
        kim = test.player("Kim");
        lee = test.player("Lee");
    }

    @AfterEach
    void stop() { test.close(); }

    @Test
    void guards() {
        Set<Protection.Action> closed = new HashSet<>();
        Protection.register(plugin, new Guard() {
            @Override
            public boolean allows(Player player, Location at, Protection.Action action) { return at.getX() > 100 || !closed.contains(action); }

            @Override
            public List<String> regions(Location at) { return List.of("claim"); }
        });
        Ability fire = SnowKit.of(plugin).ability("fire").onCast(Effects.damage("magic", "3")).register();
        assertTrue(Protection.canBuild(kim, kim.getLocation()) && Protection.canAttack(kim, lee));
        assertEquals(Ability.Result.SUCCESS, fire.cast(kim));
        assertEquals(List.of("claim"), Protection.regions(kim.getLocation()));
        closed.addAll(List.of(Protection.Action.values()));
        assertFalse(Protection.canBuild(kim, kim.getLocation()));
        assertFalse(Protection.canAttack(kim, lee));
        assertEquals(Ability.Result.PREVENTED, fire.cast(kim));
        assertTrue(Protection.canBuild(kim, new Location(test.world(), 200, 5, 0)));
        test.assertNoWarnings();
    }

    @Test
    void ownRegions() {
        Region.builder(plugin, "safe", Box.of(new Location(test.world(), -5, 0, -5), new Location(test.world(), 5, 50, 5))).flag("abilities", false).flag("pvp", false).register();
        kim.setOp(false);
        assertFalse(Protection.allows(kim, kim.getLocation(), Protection.Action.ABILITY));
        assertFalse(Protection.canAttack(kim, lee));
        assertTrue(Protection.canBuild(kim, kim.getLocation()));
        assertEquals(List.of("mine:safe"), Protection.regions(kim.getLocation()));
    }

    /** 고장 난 연동은 한 번 알리고 뺌 */
    @Test
    void brokenGuard() {
        Protection.register(plugin, (player, at, action) -> { throw new IllegalStateException("고장"); });
        assertTrue(Protection.canBuild(kim, kim.getLocation()) && Protection.canBuild(kim, kim.getLocation()));
        assertEquals(1, test.warnings().size());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void answer(Form form, String json) throws Exception { ((FormDefinition) FormDefinitions.instance().definitionFor(form)).handleFormResponse(form, json); }

    @Test
    void bedrockForms() throws Exception {
        LinkedHashMap<String, String> options = new LinkedHashMap<>(Map.of("a", "가"));
        options.put("b", "나");
        List<SnowForm.Field> fields = List.of(new SnowForm.Text("name", "이름", "", 10), new SnowForm.Number("count", "수", 1, 10, 1, 5), new SnowForm.Number("price", "값", 0, 100000, 0.01, 3),
                new SnowForm.Toggle("open", "공개", true), new SnowForm.Choice("kind", "종류", options));
        Map<String, String> got = new HashMap<>();
        boolean[] closed = {false};
        FormBridge.Screen screen = new FormBridge.Screen("<gold>상점", List.of("<red>안내"), fields, Map.of("name", "이름", "count", "수", "price", "값", "open", "공개", "kind", "종류"),
                Map.of("kind", Map.of("a", "가", "b", "나")), Map.of("name", "", "count", "5", "price", "3", "open", "true", "kind", "a"), "확인", "취소", got::putAll, () -> closed[0] = true);
        Form form = BedrockForms.form(screen);
        String codec = FormDefinitions.instance().codecFor(form).jsonData(form);
        assertTrue(codec.contains("§6상점") && codec.contains("§c안내") && codec.contains("slider"), codec);
        answer(form, "[null,\"검\",7,\"250.5\",false,1]");
        assertEquals("검", got.get("name"));
        assertEquals(7, Double.parseDouble(got.get("count")));
        assertEquals(250.5, Double.parseDouble(got.get("price")));
        assertEquals("false", got.get("open"));
        assertEquals("b", got.get("kind"));
        answer(form, null);
        assertTrue(closed[0]);

        int[] picked = {-1};
        answer(BedrockForms.buttons("대화", List.of("무엇을 할까?"), List.of("하나", "둘"), index -> picked[0] = index), "1");
        assertEquals(1, picked[0]);
    }

    @Test
    void bedrockPlayers() {
        assertFalse(Bedrock.is(kim));
        PlayerMock mobile = new PlayerMock(test.server(), ".Mobile", new UUID(0, 1234));
        test.server().addPlayer(mobile);
        assertTrue(Bedrock.is(mobile));
        assertEquals("bedrock java", SnowText.of("<client>").plain(mobile) + " " + SnowText.of("<client>").plain(kim));
        assertEquals("local 3", SnowText.of("<server> <network_online>").plain(kim));
    }
}
