package io.github.lumpq.snowlib.pack.engine;

import java.util.List;

/** 바닐라 파티클의 프레임 목록. id의 path가 파티클 이름 */
public record ParticleAsset(AssetId id, List<byte[]> frames, String origin) {}
