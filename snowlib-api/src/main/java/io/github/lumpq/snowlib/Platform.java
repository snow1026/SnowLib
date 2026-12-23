package io.github.lumpq.snowlib;

/** SnowLibrary가 시작 시 감지한 서버 플랫폼입니다. */
@SuppressWarnings("unused")
public enum Platform {
    /** Spigot 호환 Bukkit scheduler와 텍스트 구현을 사용하는 플랫폼 */
    SPIGOT,
    /** Paper scheduler 및 Paper 텍스트 구현을 사용하는 플랫폼 */
    PAPER,
    /** Paper 텍스트 구현과 Folia region/entity scheduler를 사용하는 플랫폼 */
    FOLIA;

    /**
     * 현재 플랫폼이 Paper 기반인지 확인합니다.
     *
     * @return Spigot이 아니면 {@code true}; Folia도 Paper 기반으로 간주합니다
     */
    public boolean isPaper() { return this != SPIGOT; }

    /**
     * 현재 플랫폼이 Folia인지 확인합니다.
     *
     * @return Folia이면 {@code true}
     */
    public boolean isFolia() { return this == FOLIA; }
}
