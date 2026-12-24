package io.github.lumpq.snowlib.pack.engine;

/** TTF 글꼴 파일 */
public record FontAsset(AssetId id, byte[] data, double size, double oversample, double shiftX, double shiftY, String origin) {}
