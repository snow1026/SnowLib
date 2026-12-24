package io.github.lumpq.snowlib.pack;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.Particle;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 바닐라 파티클의 모습을 바꾸는 이미지 목록입니다. 새 파티클 종류를 추가할 수는 없습니다.
 *
 * <p>이미지를 여러 장 주면 파티클에 따라 수명 동안 순서대로 바뀌거나 무작위로 하나가 선택됩니다. 블록·아이템 조각처럼
 * 자체 이미지가 없는 파티클에는 효과가 없습니다.
 *
 * @param id {@code minecraft:파티클이름} 형식의 ID
 */
@SuppressWarnings("unused")
public record ParticleTexture(String id) implements Texture {
    /**
     * 파티클의 이미지를 바꿉니다. 서버 전체에 적용됩니다.
     *
     * @param plugin 이미지를 소유할 플러그인
     * @param particle 모습을 바꿀 파티클
     * @param frames 순서대로 사용할 PNG
     * @return 등록된 파티클 이미지
     * @throws IllegalArgumentException 이미지가 없거나 PNG가 아닌 경우
     * @throws IllegalStateException 다른 플러그인이 이미 같은 파티클을 바꾼 경우
     */
    public static ParticleTexture replace(Plugin plugin, Particle particle, TextureSource... frames) {
        return new ParticleTexture(SnowProvider.get().pack().registerParticle(plugin, particle, List.of(frames)));
    }
}
