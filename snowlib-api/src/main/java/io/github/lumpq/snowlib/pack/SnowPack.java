package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.display.Hud;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * 폴더의 파일과 플러그인이 등록한 텍스처로 서버 리소스팩을 만드는 서비스입니다.
 * {@link io.github.lumpq.snowlib.Snow#pack()}으로 얻습니다.
 *
 * <p>텍스처는 보통 {@link ItemTexture}, {@link GuiTexture} 같은 {@link Texture} 하위 타입의 정적 메서드로 등록하세요. 등록한 텍스처는 소유 플러그인이
 * 비활성화되면 해제되며, 이미 만든 팩에서는 다음 빌드 때 빠집니다.
 */
public interface SnowPack {
    /**
     * 설정에서 리소스팩 기능을 켰는지 확인합니다.
     *
     * @return 켜져 있으면 {@code true}
     */
    boolean enabled();

    /**
     * 비동기로 팩을 다시 만듭니다. 실패하면 기존 파일과 {@link #last()} 결과를 그대로 유지합니다.
     *
     * <p>문제가 있는 파일은 건너뛰고 {@link PackResult#warnings()}에 기록합니다. future의 callback은 비동기 스레드에서
     * 실행될 수 있습니다.
     *
     * @return 빌드 결과; 기능이 꺼져 있거나 빌드하지 못하면 예외로 완료
     */
    CompletableFuture<PackResult> build();

    /**
     * 서버가 시작된 뒤 마지막으로 성공한 빌드 결과를 반환합니다.
     *
     * @return 마지막 결과; 아직 빌드하지 않았으면 빈 Optional
     */
    Optional<PackResult> last();

    /**
     * 플레이어에게 서버 팩을 적용하도록 요청합니다. 자동 배포가 켜져 있으면 접속할 때와 팩이 바뀔 때 자동으로 호출됩니다.
     *
     * <p>배포 방식은 {@code config.yml}의 {@code pack.delivery}를 따릅니다. {@code external} 방식에서는 지정한 주소에
     * 마지막으로 빌드한 파일을 올려 두어야 하며, 내용이 다르면 클라이언트가 적용을 거부합니다.
     *
     * @param player 팩을 받을 플레이어
     * @return 요청을 보냈으면 {@code true}; 빌드 결과가 없거나 배포 설정이 올바르지 않으면 {@code false}
     */
    boolean send(Player player);

    /**
     * 텍스처 ID를 소문자로 정리하고, namespace가 없으면 기본 namespace를 붙입니다.
     *
     * @param id 정리할 ID
     * @return {@code namespace:path} 형식의 ID
     * @throws IllegalArgumentException 사용할 수 없는 문자가 있는 경우
     */
    String resolveId(String id);

    /**
     * 아이템 텍스처를 등록합니다. 보통 {@link ItemTexture#builder(Plugin, String)}를 사용하세요.
     *
     * @param plugin 소유 플러그인; 이름이 namespace가 됨
     * @param name 플러그인 안에서 고유한 이름
     * @param source 이미지 또는 모델을 읽을 곳
     * @param handheld 손에 쥔 모습 사용 여부; {@code null}이면 같은 이름의 yml을 따름
     * @param materials 1.21.3 미만에서 사용할 재료; {@code null}이면 같은 이름의 yml 또는 종이
     * @return 등록된 ID
     * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있는 경우
     */
    String registerItem(Plugin plugin, String name, TextureSource source, Boolean handheld, List<Material> materials);

    /**
     * GUI 이미지를 등록합니다. 보통 {@link GuiTexture#builder(Plugin, String)}를 사용하세요.
     *
     * @param plugin 소유 플러그인; 이름이 namespace가 됨
     * @param name 플러그인 안에서 고유한 이름
     * @param source PNG를 읽을 곳
     * @param x 창 왼쪽 위 기준 가로 위치; {@code null}이면 같은 이름의 yml 또는 0
     * @param y 창 왼쪽 위 기준 세로 위치; {@code null}이면 같은 이름의 yml 또는 0
     * @return 등록된 ID
     * @throws IllegalArgumentException PNG가 아니거나 이름에 사용할 수 없는 문자가 있는 경우
     */
    String registerGui(Plugin plugin, String name, TextureSource source, Integer x, Integer y);

    /**
     * 블록 모양을 등록합니다. 보통 {@link BlockTexture#builder(Plugin, String)}를 사용하세요.
     *
     * @param plugin 소유 플러그인; 이름이 namespace가 됨
     * @param name 플러그인 안에서 고유한 이름
     * @param source PNG 또는 모델을 읽을 곳
     * @param options 적용할 블록과 변형
     * @return 등록된 ID
     * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있는 경우
     */
    String registerBlock(Plugin plugin, String name, TextureSource source, BlockTexture.Options options);

    /**
     * 갑옷 텍스처를 등록합니다. 보통 {@link ArmorTexture}를 사용하세요. 실제로 없는 파일은 건너뜁니다.
     *
     * @param plugin 소유 플러그인; 이름이 namespace가 됨
     * @param name 플러그인 안에서 고유한 이름
     * @param body 투구·흉갑·신발 이미지; 없으면 {@code null}
     * @param leggings 레깅스 이미지; 없으면 {@code null}
     * @param wings 겉날개 이미지; 없으면 {@code null}
     * @return 등록된 ID
     * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있거나 모든 이미지가 {@code null}인 경우
     */
    String registerArmor(Plugin plugin, String name, TextureSource body, TextureSource leggings, TextureSource wings);

    /**
     * 몹 모델을 등록합니다. 보통 {@link MobTexture}를 사용하세요.
     *
     * @param plugin 소유 플러그인; 이름이 namespace가 됨
     * @param name 플러그인 안에서 고유한 이름
     * @param source bbmodel 또는 JSON 모델을 읽을 곳
     * @return 등록된 ID
     * @throws IllegalArgumentException 모델 파일이 아니거나 이름에 사용할 수 없는 문자가 있는 경우
     */
    String registerMob(Plugin plugin, String name, TextureSource source);

    /**
     * 엔티티에 몹 모델을 적용하거나 제거합니다. 보통 {@link MobTexture#apply(Entity)}를 사용하세요.
     *
     * @param entity 대상 엔티티
     * @param texture 적용할 모델; {@code null}이면 제거
     * @throws IllegalArgumentException 플레이어에게 적용하려는 경우
     */
    void applyMob(Entity entity, MobTexture texture);

    /**
     * 몹 모델의 애니메이션을 재생하거나 멈춥니다. 보통 {@link MobTexture#play(Entity, String)}를 사용하세요.
     *
     * @param entity 모델이 적용된 엔티티
     * @param animation 재생할 이름; {@code null}이면 요청한 재생을 멈춤
     * @return 처리했으면 {@code true}
     */
    boolean playMob(Entity entity, String animation);

    /**
     * 새 블록을 등록합니다. 보통 {@link CustomBlock}을 사용하세요.
     *
     * @param plugin 소유 플러그인; 이름이 namespace가 됨
     * @param name 플러그인 안에서 고유한 이름
     * @param source PNG 또는 모델을 읽을 곳
     * @param options 이름과 드롭; {@code null}이면 같은 이름의 yml을 따름
     * @return 등록된 ID
     * @throws IllegalArgumentException 지원하지 않는 파일이거나 이름에 사용할 수 없는 문자가 있는 경우
     */
    String registerCustomBlock(Plugin plugin, String name, TextureSource source, CustomBlock.Options options);

    /**
     * 팩에 들어 있는 새 블록을 반환합니다.
     *
     * @return 이름순 목록
     */
    List<CustomBlock> customBlocks();

    /**
     * 새 블록을 설치하는 아이템을 만듭니다. 보통 {@link CustomBlock#item(int)}을 사용하세요.
     *
     * @param block 만들 블록
     * @param amount 개수
     * @return 설치용 아이템
     */
    ItemStack customBlockItem(CustomBlock block, int amount);

    /**
     * 그 자리의 새 블록을 확인합니다. 보통 {@link CustomBlock#at(Block)}을 사용하세요.
     *
     * @param block 확인할 블록
     * @return 새 블록; 아니면 {@code null}
     */
    CustomBlock customBlockAt(Block block);

    /**
     * 새 블록을 설치하거나 드롭 없이 제거합니다.
     *
     * @param block 바꿀 위치
     * @param value 설치할 블록; {@code null}이면 그 자리의 새 블록을 제거
     * @return 바꾸었으면 {@code true}
     */
    boolean placeCustomBlock(Block block, CustomBlock value);

    /**
     * 소리를 등록합니다. 보통 {@link PackSound}를 사용하세요.
     *
     * @param plugin 소유 플러그인; 이름이 namespace가 됨
     * @param name 플러그인 안에서 고유한 이름
     * @param source OGG 파일을 읽을 곳
     * @param options 재생 설정; {@code null}이면 같은 이름의 yml을 따름
     * @return 재생할 때 쓰는 ID
     * @throws IllegalArgumentException OGG가 아니거나 설정 또는 이름이 잘못된 경우
     */
    String registerSound(Plugin plugin, String name, TextureSource source, PackSound.Options options);

    /**
     * 글자처럼 쓰는 이미지를 등록합니다. 보통 {@link FontTexture}를 사용하세요.
     *
     * @param plugin 소유 플러그인; 이름이 namespace가 됨
     * @param name 플러그인 안에서 고유한 이름
     * @param source PNG를 읽을 곳
     * @param height 그릴 높이; {@code null}이면 같은 이름의 yml 또는 기본값
     * @param ascent 기준선 위 높이; {@code null}이면 같은 이름의 yml 또는 기본값
     * @return 등록된 ID
     * @throws IllegalArgumentException PNG가 아니거나 크기 또는 이름이 잘못된 경우
     */
    String registerIcon(Plugin plugin, String name, TextureSource source, Integer height, Integer ascent);

    /**
     * 이미지를 표시하는 MiniMessage를 반환합니다. 보통 {@link FontTexture#text()}를 사용하세요.
     *
     * @param texture 표시할 이미지
     * @return MiniMessage 조각; 아직 팩에 없으면 빈 문자열
     */
    String icon(FontTexture texture);

    /**
     * 글꼴을 등록합니다. 보통 {@link PackFont}를 사용하세요.
     *
     * @param plugin 소유 플러그인; 이름이 namespace가 됨
     * @param name 플러그인 안에서 고유한 이름
     * @param source TTF를 읽을 곳
     * @return 등록된 ID
     * @throws IllegalArgumentException 글꼴 파일이 아니거나 이름에 사용할 수 없는 문자가 있는 경우
     */
    String registerFont(Plugin plugin, String name, TextureSource source);

    /**
     * 바닐라 파티클의 이미지를 바꿉니다. 보통 {@link ParticleTexture}를 사용하세요.
     *
     * @param plugin 소유 플러그인
     * @param particle 모습을 바꿀 파티클
     * @param frames 순서대로 사용할 PNG
     * @return {@code minecraft:파티클이름}
     * @throws IllegalArgumentException 이미지가 없거나 PNG가 아닌 경우
     * @throws IllegalStateException 다른 플러그인이 이미 같은 파티클을 바꾼 경우
     */
    String registerParticle(Plugin plugin, Particle particle, List<TextureSource> frames);

    /**
     * 바닐라 텍스처를 교체합니다. 보통 {@link VanillaTexture}를 사용하세요.
     *
     * @param plugin 소유 플러그인
     * @param path {@code textures/} 아래 경로; 확장자는 생략
     * @param source PNG를 읽을 곳
     * @return {@code minecraft:경로}
     * @throws IllegalArgumentException PNG가 아니거나 경로에 사용할 수 없는 문자가 있는 경우
     * @throws IllegalStateException 다른 플러그인이 이미 같은 텍스처를 바꾼 경우
     */
    String registerVanilla(Plugin plugin, String path, TextureSource source);

    /**
     * 언어 문장을 등록합니다. 보통 {@link PackLanguage}를 사용하세요.
     *
     * @param plugin 소유 플러그인
     * @param locale {@code ko_kr} 형식의 언어 코드
     * @param texts key와 문장
     * @throws IllegalArgumentException 언어 코드의 형식이 잘못된 경우
     */
    void registerLanguage(Plugin plugin, String locale, Map<String, String> texts);

    /**
     * 화면에 그릴 HUD를 등록합니다. 보통 {@link HudLayout}을 사용하세요.
     *
     * @param plugin 소유 플러그인
     * @param name 플러그인 안에서 고유한 이름
     * @param source HUD의 yml이나 이미지가 든 폴더
     * @param settings yml과 같은 이름의 설정; {@code null}이면 {@code source}의 yml을 읽음
     * @return 등록된 HUD; 다음 빌드부터 표시됨
     * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있거나 yml이 아닌 경우
     */
    Hud registerHud(Plugin plugin, String name, TextureSource source, Map<String, ?> settings);

    /**
     * 셰이더 묶음을 등록합니다. 보통 {@link ShaderPack#builder(Plugin, String)}를 사용하세요.
     *
     * @param pack 등록할 셰이더; 같은 플러그인이 같은 이름으로 등록한 것은 대체됨
     * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있는 경우
     */
    void register(ShaderPack pack);

    /**
     * 플러그인이 관리하는 팩을 등록합니다. 보통 {@link PluginPack#builder(Plugin)}를 사용하세요.
     *
     * @param pack 등록할 팩; 같은 플러그인의 이전 팩은 대체됨
     */
    void register(PluginPack pack);
}
