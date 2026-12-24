package io.github.lumpq.snowlib.pack.engine;

/** 착용한 갑옷의 텍스처. 없는 부분은 null */
public record ArmorAsset(AssetId id, byte[] body, byte[] leggings, byte[] wings, String origin) {}
