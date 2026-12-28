package io.github.lumpq.snowlib.content;

import io.github.lumpq.snowlib.config.SnowConfig;
import io.github.lumpq.snowlib.cutscene.Cutscene;
import io.github.lumpq.snowlib.display.Hologram;
import io.github.lumpq.snowlib.display.Hud;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * 커스텀 아이템, 제작법, 가구, 홀로그램, HUD, 장면을 관리하는 서비스입니다. 보통 {@link CustomItem}, {@link CustomRecipe}, {@link Furniture},
 * {@link Hologram}, {@link Hud}, {@link Cutscene}을 사용하세요.
 *
 * <p>아이템 ID는 세 가지로 적습니다. {@code diamond}나 {@code minecraft:diamond}는 바닐라 재료이고, {@code snowlib:ruby}처럼 다른 namespace가 있으면
 * 커스텀 아이템, 새 블록, 가구 순서로 찾습니다.
 */
@SuppressWarnings("unused")
public interface SnowContent {
    /**
     * 설정 파일의 최상위 항목마다 커스텀 아이템을 하나씩 등록합니다. ID는 {@code 플러그인이름:항목이름}이며 설정을 다시 읽으면 함께 갱신됩니다.
     *
     * @param config 이미 읽은 설정
     */
    void defineItems(SnowConfig config);

    /**
     * 설정 파일의 최상위 항목마다 제작법을 하나씩 등록합니다. 규칙은 {@link #defineItems(SnowConfig)}와 같습니다.
     *
     * @param config 이미 읽은 설정
     */
    void defineRecipes(SnowConfig config);

    /**
     * 설정 파일의 최상위 항목마다 가구를 하나씩 등록합니다. 규칙은 {@link #defineItems(SnowConfig)}와 같습니다.
     *
     * @param config 이미 읽은 설정
     */
    void defineFurniture(SnowConfig config);

    /**
     * ID로 아이템을 만듭니다.
     *
     * @param id 바닐라 재료, 커스텀 아이템, 새 블록 또는 가구의 ID
     * @param amount 개수
     * @param viewer 이름과 설명의 치환자에 쓸 대상; {@code null} 가능
     * @return 새 아이템; 해당하는 것이 없으면 빈 값
     */
    Optional<ItemStack> item(String id, int amount, CommandSender viewer);

    /**
     * 커스텀 아이템, 새 블록, 가구 아이템의 ID를 확인합니다.
     *
     * @param item 확인할 아이템; {@code null} 가능
     * @return ID; 바닐라 아이템이거나 등록되지 않았으면 {@code null}
     */
    String idOf(ItemStack item);

    /**
     * 아이템으로 만들 수 있는 모든 ID를 반환합니다.
     *
     * @return 커스텀 아이템, 새 블록, 가구의 정렬된 ID
     */
    List<String> ids();

    /**
     * 커스텀 아이템을 등록합니다.
     *
     * @param plugin 소유 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param definition 정의
     * @return 등록된 아이템
     * @throws IllegalStateException 다른 플러그인이 이미 같은 ID를 등록한 경우
     */
    CustomItem registerItem(Plugin plugin, String name, CustomItem.Definition definition);

    /**
     * 스택이 어떤 커스텀 아이템인지 확인합니다.
     *
     * @param stack 확인할 아이템; {@code null} 가능
     * @return 커스텀 아이템; 아니면 {@code null}
     */
    CustomItem customItem(ItemStack stack);

    /** {@return 등록된 커스텀 아이템} */
    List<CustomItem> customItems();

    /**
     * 제작법을 등록합니다.
     *
     * @param plugin 소유 플러그인
     * @param recipe 제작법; ID에 namespace가 없으면 플러그인 이름이 붙음
     * @return 등록된 제작법
     * @throws IllegalStateException 다른 플러그인이 이미 같은 ID를 등록한 경우
     */
    CustomRecipe registerRecipe(Plugin plugin, CustomRecipe recipe);

    /** {@return 등록된 제작법} */
    List<CustomRecipe> recipes();

    /**
     * 가구를 등록합니다.
     *
     * @param plugin 소유 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param definition 정의
     * @return 등록된 가구
     * @throws IllegalStateException 다른 플러그인이 이미 같은 ID를 등록한 경우
     */
    Furniture registerFurniture(Plugin plugin, String name, Furniture.Definition definition);

    /** {@return 등록된 가구} */
    List<Furniture> furniture();

    /**
     * 가구를 설치합니다.
     *
     * @param furniture 설치할 가구
     * @param block 놓일 칸
     * @param yaw 앞면이 향할 방향
     * @return 클릭할 수 있는 엔티티; 설치하지 못했으면 {@code null}
     */
    Entity placeFurniture(Furniture furniture, Block block, float yaw);

    /**
     * 엔티티가 어떤 가구인지 확인합니다.
     *
     * @param entity 확인할 엔티티
     * @return 가구; 아니면 {@code null}
     */
    Furniture furnitureOf(Entity entity);

    /**
     * 설치된 가구를 드롭 없이 없앱니다.
     *
     * @param entity 가구에 속한 엔티티
     * @return 없앴으면 {@code true}
     */
    boolean removeFurniture(Entity entity);

    // ---- 홀로그램 ----
    /**
     * 설정 파일의 최상위 항목마다 홀로그램을 하나씩 등록합니다. 규칙은 {@link #defineItems(SnowConfig)}와 같습니다.
     *
     * @param config 이미 읽은 설정
     */
    void defineHolograms(SnowConfig config);

    /**
     * 홀로그램을 등록하고 표시합니다.
     *
     * @param plugin 소유 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param definition 정의
     * @return 등록된 홀로그램
     * @throws IllegalStateException 다른 플러그인이 이미 같은 ID를 등록한 경우
     */
    Hologram registerHologram(Plugin plugin, String name, Hologram.Definition definition);

    /**
     * 홀로그램의 글을 바꿉니다.
     *
     * @param hologram 대상
     * @param lines 새 글
     * @return 바꿨으면 {@code true}
     */
    boolean updateHologram(Hologram hologram, List<String> lines);

    /**
     * 홀로그램을 옮깁니다.
     *
     * @param hologram 대상
     * @param to 새 위치
     * @return 옮겼으면 {@code true}
     */
    boolean moveHologram(Hologram hologram, org.bukkit.Location to);

    /**
     * 홀로그램을 없앱니다.
     *
     * @param hologram 대상
     * @return 없앴으면 {@code true}
     */
    boolean removeHologram(Hologram hologram);

    /** {@return 등록된 홀로그램} */
    List<Hologram> holograms();

    // ---- HUD ----
    /**
     * 설정 파일의 최상위 항목마다 HUD를 하나씩 등록합니다. 규칙은 {@link #defineItems(SnowConfig)}와 같습니다.
     *
     * @param config 이미 읽은 설정
     */
    void defineHuds(SnowConfig config);

    /**
     * HUD를 등록합니다.
     *
     * @param plugin 소유 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param definition 정의
     * @return 등록된 HUD
     * @throws IllegalStateException 다른 플러그인이 이미 같은 ID를 등록한 경우
     */
    Hud registerHud(Plugin plugin, String name, Hud.Definition definition);

    /**
     * 플레이어에게 HUD를 표시하거나 숨깁니다.
     *
     * @param hud 대상 HUD
     * @param player 플레이어
     * @param visible 표시할지 여부
     */
    void showHud(Hud hud, Player player, boolean visible);

    /** {@return 등록된 HUD} */
    List<Hud> huds();

    // ---- 장면 ----
    /**
     * 설정 파일의 최상위 항목마다 장면을 하나씩 등록합니다. 규칙은 {@link #defineItems(SnowConfig)}와 같습니다.
     *
     * @param config 이미 읽은 설정
     */
    void defineCutscenes(SnowConfig config);

    /**
     * 장면을 등록합니다.
     *
     * @param plugin 소유 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param definition 정의
     * @return 등록된 장면
     * @throws IllegalStateException 다른 플러그인이 이미 같은 ID를 등록한 경우
     */
    Cutscene registerCutscene(Plugin plugin, String name, Cutscene.Definition definition);

    /**
     * 장면을 재생합니다.
     *
     * @param cutscene 재생할 장면
     * @param player 볼 플레이어
     * @return 끝까지 봤으면 {@code true}, 도중에 멈췄으면 {@code false}
     */
    CompletableFuture<Boolean> playCutscene(Cutscene cutscene, Player player);

    /**
     * 재생 중인 장면을 멈춥니다.
     *
     * @param player 대상
     * @return 멈췄으면 {@code true}
     */
    boolean stopCutscene(Player player);

    /** {@return 등록된 장면} */
    List<Cutscene> cutscenes();

    // ---- yml로 정의하는 나머지 콘텐츠 ----
    /**
     * 설정 파일의 최상위 항목을 지정한 종류로 등록합니다. ID는 {@code 플러그인이름:항목이름}이며 설정을 다시 읽으면 함께 갱신됩니다.
     *
     * @param config 이미 읽은 설정
     * @param kind {@code items}, {@code furniture}, {@code recipes}, {@code holograms}, {@code huds}, {@code cutscenes}, {@code loot},
     *             {@code mobs}, {@code ores}, {@code regions}, {@code dialogues}, {@code npcs}, {@code guis}와
     *             {@code stats}, {@code abilities}처럼 content 폴더에 있는 모든 종류
     * @throws IllegalArgumentException 없는 종류인 경우
     */
    void define(SnowConfig config, String kind);

    /**
     * yml 파일 없이 코드로 항목 하나를 등록합니다. 플러그인이 비활성화되면 사라집니다.
     *
     * @param plugin 소유 플러그인
     * @param kind 종류; {@link #define(SnowConfig, String)}과 같음
     * @param name 이름; ID는 {@code 플러그인이름:이름}
     * @param values yml과 같은 이름의 설정; 하위 설정은 맵이나 {@code cost.mana}처럼 점으로 이은 이름으로 적음
     * @throws IllegalArgumentException 없는 종류이거나 설정이 잘못된 경우
     * @throws IllegalStateException 다른 플러그인이 같은 ID를 등록한 경우
     */
    void define(Plugin plugin, String kind, String name, Map<String, ?> values);

    /**
     * {@link #define(Plugin, String, String, Map)}으로 등록한 항목을 지웁니다.
     *
     * @param plugin 소유 플러그인
     * @param kind 종류
     * @param name 이름
     * @return 등록되어 있었으면 {@code true}
     */
    boolean undefine(Plugin plugin, String kind, String name);

    /**
     * 레벨을 정해 몹을 소환합니다. 레벨은 몹의 {@code attributes}와 {@code stats} 수식에서 {@code level}로 쓰입니다.
     *
     * @param mob 몹
     * @param location 위치
     * @param level 레벨; 0이면 yml의 {@code level} 범위에서 고름
     * @return 소환한 몹
     */
    LivingEntity spawnMob(CustomMob mob, Location location, int level);

    /**
     * 커스텀 몹의 레벨을 구합니다.
     *
     * @param entity 엔티티
     * @return 레벨; 커스텀 몹이 아니면 0
     */
    int mobLevel(Entity entity);

    /**
     * 아이템마다 다른 값이나 능력치가 있는 커스텀 아이템을 등록합니다.
     *
     * @param plugin 소유 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param definition 정의
     * @param traits {@code stats}, {@code affixes}, {@code upgrade}처럼 yml과 같은 이름의 설정
     * @return 등록된 아이템
     */
    CustomItem registerItem(Plugin plugin, String name, CustomItem.Definition definition, Map<String, ?> traits);

    /** {@return 등록된 드롭 테이블} */
    List<LootTable> lootTables();

    /**
     * 드롭 테이블에서 아이템을 뽑습니다.
     *
     * @param table 드롭 테이블
     * @param player 조건에 쓸 플레이어; {@code null} 가능
     * @param tool 사용한 도구; {@code null} 가능
     * @return 뽑힌 아이템
     */
    List<ItemStack> loot(LootTable table, Player player, ItemStack tool);

    /** {@return 등록된 커스텀 몹} */
    List<CustomMob> mobs();

    /**
     * 커스텀 몹을 소환합니다.
     *
     * @param mob 소환할 몹
     * @param location 위치
     * @return 소환한 몹
     * @throws IllegalArgumentException 등록되지 않은 몹인 경우
     */
    LivingEntity spawnMob(CustomMob mob, Location location);

    /**
     * 엔티티가 어떤 커스텀 몹인지 확인합니다.
     *
     * @param entity 확인할 엔티티
     * @return 커스텀 몹; 아니면 {@code null}
     */
    CustomMob mobOf(Entity entity);

    /** {@return 등록된 구역} */
    List<Region> regions();

    /**
     * 위치를 포함하는 구역을 찾습니다.
     *
     * @param location 확인할 위치
     * @return 우선순위가 높은 순서로 정렬된 구역
     */
    List<Region> regionsAt(Location location);

    /** {@return 등록된 NPC} */
    List<Npc> npcs();

    /**
     * 엔티티가 어떤 NPC인지 확인합니다.
     *
     * @param entity 확인할 엔티티
     * @return NPC; 아니면 {@code null}
     */
    Npc npcOf(Entity entity);

    /**
     * 월드에 나타나 있는 NPC 엔티티를 찾습니다.
     *
     * @param npc 찾을 NPC
     * @return 엔티티; 없으면 {@code null}
     */
    Entity npcEntity(Npc npc);

    /** {@return 등록된 대화} */
    List<Dialogue> dialogues();

    /**
     * 대화를 시작합니다.
     *
     * @param dialogue 시작할 대화
     * @param player 대화할 플레이어
     * @param speaker 말하는 엔티티; 없으면 {@code null}
     * @return 시작했으면 {@code true}
     */
    boolean startDialogue(Dialogue dialogue, Player player, Entity speaker);

    /**
     * yml에 정의한 방 배치를 가져옵니다. {@link io.github.lumpq.snowlib.world.RoomLayout#fromId(String)}를 쓰세요.
     *
     * @param id ID 또는 짧은 이름
     * @return 배치의 복사본
     */
    io.github.lumpq.snowlib.world.RoomLayout layout(String id);

    /** {@return 정의된 방 배치의 ID} */
    List<String> layouts();

    /**
     * 이름으로 저장하는 구조물의 파일을 구합니다.
     *
     * @param name 이름
     * @return {@code plugins/SnowLibrary/structures}의 파일; 없을 수도 있음
     * @throws IllegalArgumentException 쓸 수 없는 이름인 경우
     */
    java.io.File structureFile(String name);

    /**
     * 짧은 이름을 ID로 바꿉니다. SnowLibrary 폴더에서 먼저 찾고, 없으면 다른 플러그인이 정의한 하나뿐인 같은 이름을 씁니다.
     *
     * @param kind {@code items}, {@code mobs}처럼 {@code content} 폴더의 종류
     * @param id ID 또는 짧은 이름
     * @return ID; 찾지 못하면 SnowLibrary의 ID로 봄
     */
    String resolve(String kind, String id);

    /**
     * 정의된 항목인지 확인합니다.
     *
     * @param kind {@code content} 폴더의 종류
     * @param id 전체 ID
     * @return 정의되어 있으면 {@code true}
     */
    boolean exists(String kind, String id);

    /**
     * 한 종류에 정의된 모든 ID를 구합니다.
     *
     * @param kind {@code content} 폴더의 종류
     * @return 순서대로 정렬된 ID
     */
    List<String> ids(String kind);
}
