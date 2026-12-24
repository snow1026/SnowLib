package io.github.lumpq.snowlib.pack.engine;

import java.util.List;

/**
 * 소리 파일 하나.
 *
 * @param id 재생할 때 쓰는 이름 (boss/roar.ogg → boss.roar)
 * @param file sounds/ 아래 경로 (확장자 제외)
 */
public record SoundAsset(AssetId id, String file, byte[] ogg, Settings settings, String origin) {
    /**
     * @param subtitle 자막; 없으면 null
     * @param stream 긴 음악처럼 재생하면서 읽을지 여부
     * @param alternatives 재생할 때마다 무작위로 섞을 다른 소리
     * @param replaces 이 소리로 바꿀 바닐라 소리
     */
    public record Settings(String subtitle, double volume, double pitch, boolean stream, List<AssetId> alternatives, List<String> replaces) {
        public static final Settings DEFAULT = new Settings(null, 1, 1, false, List.of(), List.of());

        /** 파일을 읽기 전에 알 수 있는 잘못된 값을 거부함 */
        public Settings {
            if (volume <= 0 || pitch <= 0) throw new IllegalArgumentException("volume과 pitch는 0보다 커야 합니다.");
        }
    }
}
